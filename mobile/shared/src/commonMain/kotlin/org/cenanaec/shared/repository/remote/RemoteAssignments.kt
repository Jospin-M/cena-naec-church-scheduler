package org.cenanaec.shared.repository.remote

import io.ktor.http.HttpMethod
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.json.*
import org.cenanaec.shared.model.Assignment
import org.cenanaec.shared.model.AssignmentResponse
import org.cenanaec.shared.repository.*

/** Reads event slots and member schedules and persists assignment writes through the API. */
internal class RemoteAssignments(private val http: SchedulingHttp, private val events: RemoteEvents) : AssignmentRepository {
    private val locations = MutableStateFlow<Map<String, List<String>>>(emptyMap())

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
        val path = if (http.secured) listOf("me", "schedule") else listOf("members", userId, "schedule")
        http.request(HttpMethod.Get, path) { json ->
            json.rows().map { entry ->
                val event = entry.getValue("event").jsonObject
                val slot = entry.getValue("assignment").jsonObject.assignment(event.text("id"))
                val path = eventPath(event.text("teamId")) + listOf(event.text("id"), "assignments", slot.id)
                locations.update { it + (slot.id to path) }
                slot
            }.sortedBy(Assignment::id)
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
        return http.request(HttpMethod.Put, path + "response", buildJsonObject {
            put("memberId", userId)
            put("response", if (response == AssignmentResponse.ACCEPTED) "CONFIRMED" else "DECLINED")
        }) { Unit }.andThen { readSlot(path.dropLast(1), id) }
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
    val response = text("response")
    return Assignment(text("id"), eventId, text("positionId"), optional("memberId"),
        if (response == "CONFIRMED") AssignmentResponse.ACCEPTED else AssignmentResponse.valueOf(response))
}
