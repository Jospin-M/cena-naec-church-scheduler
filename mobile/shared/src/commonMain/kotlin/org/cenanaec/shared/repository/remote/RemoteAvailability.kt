package org.cenanaec.shared.repository.remote

import io.ktor.http.HttpMethod
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.serialization.json.*
import org.cenanaec.shared.model.*
import org.cenanaec.shared.repository.*

/** Adapts event-specific availability to the client's schedule declarations. */
@OptIn(ExperimentalUuidApi::class)
internal class RemoteAvailability(private val http: SchedulingHttp, private val events: RemoteEvents) : AvailabilityRepository {
    private val declarationIds = MutableStateFlow<Map<List<String>, String>>(emptyMap())

    /**
     * @param teamId Team context.
     * @param userId Declaring member.
     * @return The member's event declarations.
     */
    override fun observeAvailability(teamId: String, userId: String) = http.observe {
        events.list(teamId).andThen { occurrences ->
            val declarations = mutableListOf<Availability>()
            for (event in occurrences) {
                val path = eventPath(teamId) + listOf(event.id, "availability")
                when (val result = http.request(HttpMethod.Get, path) { it.rows() }) {
                    is RepositoryResult.Failure -> return@observe result
                    is RepositoryResult.Success -> result.value.firstOrNull { it.text("memberId") == userId }?.let {
                        val id = declarationId(path + userId)
                        declarations.add(Availability(id, userId, teamId, event.startsAt, event.endsAt,
                            AvailabilityStatus.valueOf(it.text("status")), eventId = event.id))
                    }
                }
            }
            RepositoryResult.Success(declarations.sortedBy(Availability::id))
        }
    }

    /**
     * @param availability Event declaration.
     * @return The saved choice or a failure if no event ID was supplied.
     */
    override suspend fun saveAvailability(availability: Availability): RepositoryResult<Availability> {
        val eventId = availability.eventId ?: return failure(RepositoryError.INVALID_INPUT)
        val path = eventPath(availability.teamId) + listOf(eventId, "availability", availability.userId)
        return http.request(HttpMethod.Put, path, buildJsonObject { put("status", availability.status.name) }) {
            availability.copy(id = declarationId(path, availability.id))
        }
    }

    /**
     * @param id Local declaration ID.
     * @return Whether the existing declaration was cleared.
     */
    override suspend fun removeAvailability(id: String): RepositoryResult<Unit> {
        val path = declarationIds.value.entries.firstOrNull { it.value == id }?.key
            ?: return failure(RepositoryError.NOT_FOUND)
        return http.request(HttpMethod.Delete, path) { Unit }
    }

    /**
     * Retains a local UUID for the API's composite availability key across refreshes.
     * @param path Event and member route identifying the declaration.
     * @param newId UUID proposed by a new save or generated when first reading a declaration.
     * @return The stable UUID for this repository instance.
     */
    private fun declarationId(path: List<String>, newId: String = Uuid.random().toString()): String =
        declarationIds.updateAndGet { ids ->
            if (path in ids) ids else ids + (path to newId)
        }.getValue(path)
}
