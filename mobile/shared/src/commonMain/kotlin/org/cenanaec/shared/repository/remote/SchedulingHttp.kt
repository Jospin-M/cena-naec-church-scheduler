package org.cenanaec.shared.repository.remote

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.io.IOException
import kotlinx.serialization.json.*
import org.cenanaec.shared.repository.RepositoryError
import org.cenanaec.shared.repository.RepositoryResult

/** Process-scoped HTTP connection and repository refresh signals for one API origin. */
internal class SchedulingHttp(baseUrl: String) {
    private val origin = Url(baseUrl.trimEnd('/')).also {
        require(it.protocol == URLProtocol.HTTP || it.protocol == URLProtocol.HTTPS)
        require(it.host.isNotBlank() && it.user == null && it.password == null)
    }
    private val client = HttpClient {
        followRedirects = false
        install(HttpTimeout) { requestTimeoutMillis = 10_000 }
    }
    private val revision = MutableStateFlow(0L)

    /**
     * Reads a fresh snapshot on collection and after completed writes in this session.
     * @param read Suspending snapshot operation whose cancellation propagates.
     * @return A flow of distinct successful or failed snapshots.
     */
    fun <T> observe(read: suspend () -> RepositoryResult<T>) =
        revision.map { read() }.distinctUntilChanged()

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
        val response = try {
            val result = client.request {
                this.method = method
                url {
                    takeFrom(origin)
                    appendPathSegments(path, encodeSlash = true)
                }
                accept(ContentType.Application.Json)
                if (body != null) {
                    contentType(ContentType.Application.Json)
                    setBody(body.toString())
                }
            }
            result.status.value to result.bodyAsText()
        } catch (_: HttpRequestTimeoutException) {
            return failure(RepositoryError.UNAVAILABLE)
        } catch (_: IOException) {
            return failure(RepositoryError.UNAVAILABLE)
        }

        val (status, payload) = response
        if (status !in 200..299) return failure(when (status) {
            400, 422 -> RepositoryError.INVALID_INPUT
            403 -> RepositoryError.FORBIDDEN
            404 -> RepositoryError.NOT_FOUND
            409, 412 -> RepositoryError.CONFLICT
            else -> RepositoryError.UNAVAILABLE
        })
        if (method != HttpMethod.Get && refreshOnSuccess) revision.update { it + 1 }
        return try {
            RepositoryResult.Success(decode(payload.takeIf(String::isNotBlank)?.let(Json::parseToJsonElement)))
        } catch (_: IllegalArgumentException) {
            failure(RepositoryError.UNAVAILABLE)
        } catch (_: IllegalStateException) {
            failure(RepositoryError.UNAVAILABLE)
        } catch (_: NoSuchElementException) {
            failure(RepositoryError.UNAVAILABLE)
        }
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
