package org.cenanaec.shared.repository.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.*
import org.cenanaec.shared.repository.RepositoryError
import org.cenanaec.shared.repository.cache.CachedSchedulingRead
import org.cenanaec.shared.repository.cache.SchedulingCacheDao
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** Stores only member-visible scheduling reads for the authorized account and selected team. */
internal class PersistentSchedulingReads(
    private val dao: SchedulingCacheDao,
    private val origin: String,
    private val accountId: String,
    private val team: SchedulingTeam,
    private val nowMillis: () -> Long,
) {
    private val access = Mutex()
    private val maxAgeMillis = 24.hours.inWholeMilliseconds
    private var blocked = false
    private val fallback = MutableStateFlow<Map<String, Long>>(emptyMap())
    val staleSince = fallback.map { reads -> reads.values.minOrNull()?.let(Instant::fromEpochMilliseconds) }

    /**
     * Updates the durable copy after the endpoint responded and its payload decoded successfully.
     * @param path Request route.
     * @param payload Validated response.
     * @param isCurrent Whether the observation still represents the current session revision.
     */
    suspend fun save(path: List<String>, payload: JsonElement?, isCurrent: () -> Boolean) {
        val key = route(path) ?: return
        val now = nowMillis()
        access.withLock {
            if (!blocked && isCurrent()) storage {
                val snapshot = when (path) {
                    listOf("me", "schedule") -> JsonArray(payload.rows().filter { row ->
                        val event = row.getValue("event").jsonObject
                        event.text("teamId") == team.id &&
                            row.getValue("assignment").jsonObject.optional("memberId") == team.memberId &&
                            isUpcoming(event, now)
                    })
                    listOf("teams", team.id, "events") -> JsonArray(payload.rows().filter { isUpcoming(it, now) })
                    else -> payload ?: JsonNull
                }
                dao.removeExpired(now - maxAgeMillis)
                dao.save(CachedSchedulingRead(origin, accountId, team.id, key, snapshot.toString(), now))
                if (path == listOf("teams", team.id, "events")) {
                    val visibleAvailability = payload.rows().mapNotNull { event ->
                        route(path + listOf(event.text("id"), "availability", "me"))
                    }.toSet()
                    val positionKey = route(listOf("teams", team.id, "positions"))
                    val scheduleKey = route(listOf("me", "schedule"))
                    fallback.value = fallback.value.filterKeys { it == positionKey || it == scheduleKey || it in visibleAvailability }
                } else {
                    fallback.value -= key
                }
            }
        }
    }

    /**
     * Returns a confirmed, unexpired read after a retryable server or network failure.
     * @param path Request route.
     * @param error Current network or service result.
     * @return Cached JSON, or null if fallback is unavailable.
     */
    suspend fun fallback(path: List<String>, error: RepositoryError): JsonElement? {
        val key = route(path) ?: return null
        return access.withLock {
            if (blocked) return@withLock null
            storage {
                when (error) {
                    RepositoryError.OFFLINE, RepositoryError.TIMEOUT, RepositoryError.SERVER_ERROR -> {
                        val now = nowMillis()
                        val read = dao.read(origin, accountId, team.id, key)
                            ?.takeIf { it.fetchedAtMillis in (now - maxAgeMillis)..now }
                        if (read == null) {
                            fallback.value -= key
                            null
                        } else {
                            val payload = Json.parseToJsonElement(read.payload)
                            fallback.value += key to read.fetchedAtMillis
                            payload
                        }
                    }
                    RepositoryError.NOT_FOUND -> {
                        dao.remove(origin, accountId, team.id, key)
                        fallback.value -= key
                        null
                    }
                    else -> null
                }
            }
        }
    }

    /**
     * Discards snapshots after a confirmed write or ends the scope after revocation or sign-out.
     * @param endSession Whether to prevent later reads and writes from repopulating storage.
     */
    suspend fun clear(endSession: Boolean) = access.withLock {
        if (endSession) blocked = true
        fallback.value = emptyMap()
        storage { dao.clearAccount(origin, accountId) }
        Unit
    }

    /**
     * Selects routes eligible for persistence under the current membership.
     * @param path Request route segments.
     * @return The unambiguous cache key, or null for sensitive or unrelated routes.
     */
    internal fun route(path: List<String>): String? {
        if (team.canManage || team.memberId == null) return null
        val teamRoute = path.take(2) == listOf("teams", team.id)
        val availability = path.size == 6 && path[2] == "events" && path.takeLast(2) == listOf("availability", "me")
        if (path == listOf("me", "schedule") || teamRoute &&
            (path.drop(2) in listOf(listOf("events"), listOf("positions")) || availability)
        ) return JsonArray(path.map(::JsonPrimitive)).toString()
        return null
    }

    /**
     * Checks the event's visibility and time for an offline upcoming snapshot.
     * @param row Event projection accepted by the network decoder.
     * @param now Current epoch milliseconds.
     * @return True for a published event that has yet to start.
     */
    private fun isUpcoming(row: JsonObject, now: Long): Boolean =
        row.text("status") == "PUBLISHED" && Instant.parse(row.text("startsAt")).toEpochMilliseconds() >= now

    /**
     * Keeps an unavailable local cache from turning a valid online result into a failed request.
     * @param action Local storage operation.
     * @return Its result, or null if storage is unavailable. Coroutine cancellation propagates.
     */
    private suspend fun <T> storage(action: suspend () -> T): T? = try {
        action()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
}
