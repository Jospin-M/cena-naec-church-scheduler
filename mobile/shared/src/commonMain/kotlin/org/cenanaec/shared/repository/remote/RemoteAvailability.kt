package org.cenanaec.shared.repository.remote

import io.ktor.http.HttpMethod
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.*
import org.cenanaec.shared.model.*
import org.cenanaec.shared.repository.*

/** Adapts event-specific availability to the client's schedule declarations. */
internal class RemoteAvailability(
    private val http: SchedulingHttp,
    private val events: RemoteEvents,
    private val directory: RemoteDirectory,
    private val activeTeam: SchedulingTeam? = null,
) : AvailabilityRepository {
    private val locations = MutableStateFlow<Map<String, List<String>>>(emptyMap())

    /**
     * Loads the roster with explicit choices for one event for a scheduling manager.
     * @param event Visible event in the managed team.
     * @return Roster names paired with a choice or null for a member who has not declared.
     */
    fun observeTeamEventAvailability(event: Event) = http.observe {
        directory.roster(event.teamId).andThen { roster ->
            http.request(HttpMethod.Get, eventPath(event.teamId) + listOf(event.id, "availability")) { json ->
                val choices = json.rows().map(JsonObject::availabilityDto).associateBy(AvailabilityDto::memberId)
                roster.sortedBy { it.user.displayName }.map { it.user.displayName to choices[it.user.id]?.status }
            }
        }
    }

    /**
     * Reads one occurrence without scanning the team schedule. A manager may see another member's choice.
     * @param event Visible occurrence in the active team.
     * @param userId The member whose declaration is requested.
     * @return The saved choice, a successful null, or an expected failure.
     */
    override fun observeEventAvailability(event: Event, userId: String) = http.observe {
        if (activeTeam?.id != event.teamId || activeTeam.memberId != userId && !activeTeam.canManage) {
            return@observe failure(RepositoryError.FORBIDDEN)
        }
        val collection = eventPath(event.teamId) + listOf(event.id, "availability")
        val path = if (activeTeam.memberId == userId) collection + "me" else collection
        http.request(HttpMethod.Get, path) { json ->
            json.rows().map(JsonObject::availabilityDto).firstOrNull { it.memberId == userId }?.status
        }
    }

    /**
     * @param teamId Team context.
     * @param userId Declaring member.
     * @return The member's event declarations.
     */
    override fun observeAvailability(teamId: String, userId: String) = http.observe {
        val own = activeTeam?.id == teamId && activeTeam.memberId == userId
        if (http.secured && !own && (activeTeam?.id != teamId || activeTeam.canManage != true)) {
            return@observe RepositoryResult.Success(emptyList())
        }
        events.list(teamId).andThen { occurrences ->
            val declarations = mutableListOf<Availability>()
            for (event in occurrences) {
                val path = eventPath(teamId) + listOf(event.id, "availability")
                val readPath = if (own) path + "me" else path
                when (val result = http.request(HttpMethod.Get, readPath) { it.rows() }) {
                    is RepositoryResult.Failure -> return@observe result
                    is RepositoryResult.Success -> result.value.firstOrNull { it.text("memberId") == userId }?.let {
                        val id = "schedule:${teamId.length}:$teamId:${userId.length}:$userId:${event.id}"
                        if (!http.secured || own) {
                            locations.update { entries -> entries + (id to (path + if (own) "me" else userId)) }
                        }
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
        if (http.secured && (activeTeam?.id != availability.teamId || activeTeam.memberId != availability.userId)) {
            return failure(RepositoryError.FORBIDDEN)
        }
        val member = if (http.secured) "me" else availability.userId
        val path = eventPath(availability.teamId) + listOf(eventId, "availability", member)
        return http.request(HttpMethod.Put, path, buildJsonObject { put("status", availability.status.name) }) {
            locations.update { entries -> entries + (availability.id to path) }
            availability
        }
    }

    /**
     * @param id Local declaration ID.
     * @return Whether the existing declaration was cleared.
     */
    override suspend fun removeAvailability(id: String): RepositoryResult<Unit> {
        val path = locations.value[id] ?: return failure(RepositoryError.NOT_FOUND)
        return http.request(HttpMethod.Delete, path) { Unit }
    }
}

/** Availability projection returned by the scheduling API. */
private data class AvailabilityDto(val memberId: String, val status: AvailabilityStatus)

/**
 * Maps one availability row into the client projection.
 * @return The declared status and its owner.
 */
private fun JsonObject.availabilityDto() = AvailabilityDto(text("memberId"), AvailabilityStatus.valueOf(text("status")))
