package org.cenanaec.shared.repository.remote

import io.ktor.http.HttpMethod
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.*
import org.cenanaec.shared.model.Assignment
import org.cenanaec.shared.model.AssignmentResponse
import org.cenanaec.shared.repository.*

/** Reads event slots and member schedules and persists assignment writes through the API. */
internal class RemoteAssignments(
    private val http: SchedulingHttp,
    private val events: RemoteEvents,
    private val activeTeam: SchedulingTeam? = null,
) : AssignmentRepository {
    private val locations = MutableStateFlow<Map<String, List<String>>>(emptyMap())
    private val ownSlots = MutableStateFlow<Map<String, Assignment>>(emptyMap())

    /**
     * @param path Event assignment collection.
     * @return Ordered slots and remembered response routes.
     */
    private suspend fun list(path: List<String>): RepositoryResult<List<Assignment>> =
        http.request(HttpMethod.Get, path) { json ->
            json.rows().map { row -> row.assignment(path[3]).also { slot ->
                locations.update { it + (slot.id to (path + slot.id)) }
            } }.sortedBy(Assignment::id)
        }

    /**
     * @param eventId Event identifier.
     * @return Server slot snapshots for the event.
     */
    override fun observeAssignments(eventId: String) = http.observe {
        events.getEvent(eventId).andThen { list(eventPath(it.teamId) + listOf(it.id, "assignments")) }
    }

    /**
     * @param userId Assignee identifier.
     * @return Assignment snapshots from the published member schedule.
     */
    override fun observeAssignmentsForUser(userId: String) = http.observe {
        if (activeTeam != null && activeTeam.memberId != userId) {
            return@observe RepositoryResult.Success(emptyList())
        }
        val path = if (http.secured) listOf("me", "schedule") else listOf("members", userId, "schedule")
        http.request(HttpMethod.Get, path) { json ->
            val slots = json.rows().mapNotNull { entry ->
                val event = entry.getValue("event").jsonObject
                if (activeTeam != null && event.text("teamId") != activeTeam.id) return@mapNotNull null
                val slot = entry.getValue("assignment").jsonObject.assignment(event.text("id"))
                if (slot.userId != userId) return@mapNotNull null
                val path = eventPath(event.text("teamId")) + listOf(event.text("id"), "assignments", slot.id)
                locations.update { it + (slot.id to path) }
                slot
            }.sortedBy(Assignment::id)
            if (http.secured) ownSlots.value = slots.associateBy(Assignment::id)
            slots
        }
    }

    /**
     * @param assignment Requested slot or reassignment.
     * @return The server's current assignment.
     */
    override suspend fun saveAssignment(assignment: Assignment): RepositoryResult<Assignment> =
        events.getEvent(assignment.eventId).andThen { event ->
            val path = eventPath(event.teamId) + listOf(event.id, "assignments")
            list(path).andThen { slots ->
                val current = slots.firstOrNull { it.id == assignment.id }
                if (current == null) {
                    http.request(HttpMethod.Post, path, buildJsonObject {
                        put("positionId", assignment.positionId)
                        put("memberId", assignment.userId)
                    }) { it.row().assignment(event.id) }
                } else if (assignment.positionId != current.positionId) {
                    failure(RepositoryError.INVALID_INPUT)
                } else {
                    http.request(HttpMethod.Put, path + listOf(assignment.id, "assignee"), buildJsonObject {
                        put("memberId", assignment.userId)
                    }) { Unit }.andThen { readSlot(path, assignment.id) }
                }
            }
        }

    /**
     * Sends a confirmation or decline for a slot previously loaded from the API.
     * @param id Assignment ID.
     * @param userId Current assignee.
     * @param response Member response. Pending is rejected before the write.
     * @return The updated assignment or the API's failure.
     */
    override suspend fun respond(id: String, userId: String, response: AssignmentResponse): RepositoryResult<Assignment> {
        if (response == AssignmentResponse.PENDING || id.isBlank() || userId.isBlank()) {
            return failure(RepositoryError.INVALID_INPUT)
        }
        val path = locations.value[id] ?: return failure(RepositoryError.NOT_FOUND)
        val own = ownSlots.value[id]
        if (http.secured && own?.userId != userId) return failure(RepositoryError.FORBIDDEN)
        return http.request(HttpMethod.Put, path + "response", buildJsonObject {
            if (!http.secured) put("memberId", userId)
            put("response", if (response == AssignmentResponse.ACCEPTED) "CONFIRMED" else "DECLINED")
        }) { Unit }.andThen {
            if (own != null) RepositoryResult.Success(own.copy(response = response))
            else readSlot(path.dropLast(1), id)
        }
    }

    /**
     * @param id Slot identifier.
     * @return Unsupported operation for Phase 4.
     */
    override suspend fun removeAssignment(id: String): RepositoryResult<Unit> = failure(RepositoryError.INVALID_INPUT)

    /**
     * @param path Assignment collection.
     * @param id Slot to find.
     * @return Its persisted state.
     */
    private suspend fun readSlot(path: List<String>, id: String): RepositoryResult<Assignment> =
        list(path).andThen { slots ->
            slots.firstOrNull { it.id == id }?.let { RepositoryResult.Success(it) } ?: failure(RepositoryError.NOT_FOUND)
        }
}

/**
 * @param eventId Parent event.
 * @return A slot with the server's confirmation mapped to the UI response.
 */
private fun JsonObject.assignment(eventId: String): Assignment {
    val dto = AssignmentDto(text("id"), text("positionId"), optional("memberId"), text("response"),
        this["selfConfirmed"]?.jsonPrimitive?.booleanOrNull == true)
    val response = if (dto.response == "CONFIRMED") AssignmentResponse.ACCEPTED else AssignmentResponse.valueOf(dto.response)
    return Assignment(dto.id, eventId, dto.positionId, dto.memberId, response, dto.selfConfirmed)
}

/** Slot fields returned by the event collection and member schedule endpoints. */
private data class AssignmentDto(
    val id: String,
    val positionId: String,
    val memberId: String?,
    val response: String,
    val selfConfirmed: Boolean,
)
