package org.cenanaec.shared.repository.remote

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import kotlinx.serialization.json.*
import org.cenanaec.shared.repository.RepositoryError
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.shared.repository.cache.SchedulingCacheDao
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.coroutineContext
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Session HTTP connection with a short-lived cache for screen observations.
 * @param baseUrl Scheduling API origin.
 * @param clock Monotonic clock used to expire cached responses.
 */
internal class SchedulingHttp(
    baseUrl: String,
    private val clock: TimeSource = TimeSource.Monotonic,
    private val accessToken: String? = null,
    engine: HttpClientEngine? = null,
) {
    val secured = accessToken != null
    private val origin = Url(baseUrl.trimEnd('/')).also {
        require(it.protocol == URLProtocol.HTTP || it.protocol == URLProtocol.HTTPS)
        require(!secured || it.protocol == URLProtocol.HTTPS)
        require(it.host.isNotBlank() && it.user == null && it.password == null)
    }
    private val configure: HttpClientConfig<*>.() -> Unit = {
        followRedirects = false
        install(HttpTimeout) { requestTimeoutMillis = 10_000 }
    }
    private val client = if (engine == null) HttpClient(configure) else HttpClient(engine, configure)
    private val rejected = MutableStateFlow(false)
    val reauthentication = rejected.asStateFlow()
    internal var persisted: PersistentSchedulingReads? = null
        private set

    /**
     * Binds persistent reads to the server-authorized scope before creating screen repositories.
     * @param dao Platform cache used by this session.
     * @param accountId Application account returned by the API.
     * @param team Selected team returned by the API.
     * @param nowMillis Wall clock for persistent expiry across app launches.
     */
    fun attachCache(dao: SchedulingCacheDao, accountId: String, team: SchedulingTeam, nowMillis: () -> Long) {
        persisted = PersistentSchedulingReads(dao, origin.toString(), accountId, team, nowMillis)
    }
    private data class CachedResponse(val payload: JsonElement?, val expires: TimeMark)
    private data class ReadCache(
        val revision: Long = 0,
        val responses: Map<List<String>, CachedResponse> = emptyMap(),
    )

    private class Observation(val owner: SchedulingHttp, val revision: Long) : AbstractCoroutineContextElement(Key) {
        companion object Key : CoroutineContext.Key<Observation>
    }

    private val cache = MutableStateFlow(ReadCache())
    private val readLocks = List(16) { Mutex() }

    /** Releases this session's HTTP connections. */
    fun close() = client.close()

    /** Invalidates in-flight observations and forces subscribed screens to revalidate. */
    fun invalidate() {
        cache.update { ReadCache(revision = it.revision + 1) }
    }

    /**
     * Reuses recent successful GETs on collection and reads afresh after writes in this session.
     * @param read Suspending snapshot operation whose cancellation propagates.
     * @return A flow of distinct successful or failed snapshots.
     */
    fun <T> observe(read: suspend () -> RepositoryResult<T>) =
        cache.map { it.revision }.distinctUntilChanged().map { revision ->
            withContext(Observation(this@SchedulingHttp, revision)) { read() }
        }.distinctUntilChanged()

    /**
     * Calls an API route with encoded path segments and translates expected failures.
     * @param method HTTP verb.
     * @param path Route segments relative to the configured origin.
     * @param body Optional JSON request object.
     * @param refreshOnSuccess Whether a successful non-GET request invalidates scheduling snapshots.
     * @param decode Maps successful JSON to a domain value. Empty responses are represented by null.
     * @return The decoded response or an application error. Coroutine cancellation propagates.
     */
    suspend fun <T> request(
        method: HttpMethod,
        path: List<String>,
        body: JsonObject? = null,
        refreshOnSuccess: Boolean = true,
        decode: (JsonElement?) -> T,
    ): RepositoryResult<T> {
        if (path.any { it.isBlank() }) return failure(RepositoryError.INVALID_INPUT)
        val observation = coroutineContext[Observation]
        return if (method == HttpMethod.Get && body == null && observation?.owner === this) {
            readCached(path, observation.revision, decode)
        } else {
            exchange(method, path, body, refreshOnSuccess, decode)
        }
    }

    /**
     * Reuses a valid response or shares the result of a concurrent read of the route.
     * Failed reads and reads invalidated during a write are not cached. Cancellation propagates.
     * @param path Encoded-at-transport API route segments.
     * @param revision Write revision captured by the observing flow.
     * @param decode Maps response JSON to the caller's result.
     * @return A decoded cache hit or the network outcome.
     */
    private suspend fun <T> readCached(
        path: List<String>, revision: Long, decode: (JsonElement?) -> T,
    ): RepositoryResult<T> = readLocks[path.hashCode().mod(readLocks.size)].withLock {
        val snapshot = cache.value
        val cached = snapshot.responses[path]
        if (snapshot.revision == revision && cached != null && cached.expires.hasNotPassedNow()) {
            return@withLock decodeResult { decode(cached.payload) }
        }

        var confirmedPayload: JsonElement? = null
        val result = exchange(HttpMethod.Get, path, null, false) { payload ->
            val value = decode(payload)
            confirmedPayload = payload
            val response = CachedResponse(payload, clock.markNow() + 30.seconds)
            cache.update { current ->
                if (current.revision != revision) current else {
                    val responses = current.responses + (path to response)
                    val bounded = if (responses.size <= 128) responses else {
                        val oldest = responses.keys.first()
                        responses.filterKeys { it != oldest }
                    }
                    current.copy(responses = bounded)
                }
            }
            value
        }
        val persistent = persisted ?: return@withLock result
        when (result) {
            is RepositoryResult.Success -> {
                persistent.save(path, confirmedPayload) { cache.value.revision == revision }
                result
            }
            is RepositoryResult.Failure -> {
                val payload = persistent.fallback(path, result.error)
                if (payload == null || cache.value.revision != revision || rejected.value) result
                else decodeResult { decode(payload.takeUnless { it is JsonNull }) }
            }
        }
    }

    /**
     * Sends a request and invalidates cache state when the server accepts a scheduling mutation.
     * @param method HTTP verb.
     * @param path Route segments.
     * @param body Optional JSON payload.
     * @param refreshOnSuccess Whether a successful write invalidates scheduling observations.
     * @param decode Maps successful JSON responses.
     * @return The decoded server result or a typed failure. Cancellation propagates.
     */
    private suspend fun <T> exchange(
        method: HttpMethod, path: List<String>, body: JsonObject?, refreshOnSuccess: Boolean,
        decode: (JsonElement?) -> T,
    ): RepositoryResult<T> {
        val response = try {
            val result = client.request {
                this.method = method
                url {
                    takeFrom(origin)
                    appendPathSegments(path, encodeSlash = true)
                }
                accept(ContentType.Application.Json)
                accessToken?.let { bearerAuth(it) }
                if (body != null) {
                    contentType(ContentType.Application.Json)
                    setBody(body.toString())
                }
            }
            result.status.value to result.bodyAsText()
        } catch (_: HttpRequestTimeoutException) {
            return failure(RepositoryError.TIMEOUT)
        } catch (_: IOException) {
            return failure(RepositoryError.OFFLINE)
        }

        val (status, payload) = response
        if (status == 401 && secured) {
            rejected.value = true
            persisted?.clear(endSession = true)
        }
        if (status == 403 && method == HttpMethod.Get && persisted?.route(path) != null) {
            persisted?.clear(endSession = true)
        }
        if (status !in 200..299) return failure(when (status) {
            400, 422 -> RepositoryError.INVALID_INPUT
            401 -> RepositoryError.SIGN_IN_REQUIRED
            403 -> RepositoryError.FORBIDDEN
            404 -> RepositoryError.NOT_FOUND
            409, 412 -> RepositoryError.CONFLICT
            in 500..599 -> RepositoryError.SERVER_ERROR
            else -> RepositoryError.UNAVAILABLE
        })
        if (method != HttpMethod.Get && refreshOnSuccess) {
            persisted?.clear(endSession = false)
            invalidate()
        }
        return decodeResult { decode(payload.takeIf(String::isNotBlank)?.let(Json::parseToJsonElement)) }
    }

    /**
     * Maps malformed payloads to repository failures.
     * @param decode Parses or decodes the response.
     * @return The decoded value or an unavailable failure.
     */
    private inline fun <T> decodeResult(decode: () -> T): RepositoryResult<T> =
        try {
            RepositoryResult.Success(decode())
        } catch (_: IllegalArgumentException) {
            failure(RepositoryError.INVALID_RESPONSE)
        } catch (_: IllegalStateException) {
            failure(RepositoryError.INVALID_RESPONSE)
        } catch (_: NoSuchElementException) {
            failure(RepositoryError.INVALID_RESPONSE)
        }
}

/**
 * Builds a failed repository outcome without exposing transport details.
 * @param error Expected failure category.
 * @return The typed failure value.
 */
internal fun failure(error: RepositoryError) = RepositoryResult.Failure(error)

/**
 * Parses a JSON array of objects returned by a collection route.
 * @return The ordered DTO objects, or throws if the response has a different shape.
 */
internal fun JsonElement?.rows(): List<JsonObject> = requireNotNull(this).jsonArray.map { it.jsonObject }

/**
 * Parses one server object from a nonempty response.
 * @return The DTO object.
 */
internal fun JsonElement?.row(): JsonObject = requireNotNull(this).jsonObject

/**
 * Reads a required DTO string.
 * @param key Field name.
 * @return The field value, or throws if the field is missing.
 */
internal fun JsonObject.text(key: String): String = getValue(key).jsonPrimitive.content

/**
 * Reads a nullable string from a DTO.
 * @param key Field name.
 * @return The field value, or null for a missing or explicitly null field.
 */
internal fun JsonObject.optional(key: String): String? = get(key)?.jsonPrimitive?.contentOrNull
