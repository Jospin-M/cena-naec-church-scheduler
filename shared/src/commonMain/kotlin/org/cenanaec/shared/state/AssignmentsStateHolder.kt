package org.cenanaec.shared.state

import kotlinx.coroutines.CoroutineScope
import org.cenanaec.shared.model.Assignment
import org.cenanaec.shared.model.AssignmentId
import org.cenanaec.shared.model.AssignmentResponse
import org.cenanaec.shared.model.EventId
import org.cenanaec.shared.model.UserId
import org.cenanaec.shared.repository.AssignmentRepository

class AssignmentsStateHolder(
    private val eventId: EventId,
    private val repository: AssignmentRepository,
    scope: CoroutineScope,
) : RepositoryStateHolder<List<Assignment>>(scope, { repository.observeAssignments(eventId) }) {
    fun save(assignment: Assignment) = guardedMutation(assignment.eventId == eventId) {
        repository.saveAssignment(assignment)
    }

    fun remove(id: AssignmentId) = guardedMutation(state.value.data?.any { it.id == id } == true) {
        repository.removeAssignment(id)
    }
}

/** Raw member assignments; joining event details and filtering published events belongs to the screen. */
class MyAssignmentsStateHolder(
    private val userId: UserId,
    private val repository: AssignmentRepository,
    scope: CoroutineScope,
) : RepositoryStateHolder<List<Assignment>>(scope, { repository.observeAssignmentsForUser(userId) }) {
    fun respond(id: AssignmentId, response: AssignmentResponse) = guardedMutation(
        state.value.data?.any { it.id == id && it.userId == userId } == true,
    ) { repository.respond(id, userId, response) }
}
