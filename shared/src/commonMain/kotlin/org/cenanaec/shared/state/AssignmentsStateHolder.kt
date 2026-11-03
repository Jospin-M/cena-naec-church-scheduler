package org.cenanaec.shared.state

import kotlinx.coroutines.CoroutineScope
import org.cenanaec.shared.model.Assignment
import org.cenanaec.shared.model.AssignmentId
import org.cenanaec.shared.model.AssignmentResponse
import org.cenanaec.shared.model.EventId
import org.cenanaec.shared.model.UserId
import org.cenanaec.shared.repository.AssignmentRepository

/**
 * Observed assignment slots and allocation actions scoped to one event.
 *
 * Observation starts during construction. Close the holder when its owning screen is
 * disposed, or let cancellation of the supplied parent scope stop all child work.
 * A new bound identity requires a new holder. Scope guards are not authorization.
 *
 * @param eventId Parent event bound for observation and slot mutations.
 * @param repository Assignment observation and write boundary.
 * @param scope Lifecycle-bound parent scope with a Job and the intended UI dispatcher.
 */
class AssignmentsStateHolder(
    private val eventId: EventId,
    private val repository: AssignmentRepository,
    scope: CoroutineScope,
) : RepositoryStateHolder<List<Assignment>>(scope, { repository.observeAssignments(eventId) }) {
    /**
     * Requests storage of an assignment snapshot after checking that the slot belongs to the bound event.
     * New IDs are allowed. A scope mismatch becomes INVALID_INPUT without a repository
     * call; repository validation still determines reference and conflict failures. Successful
     * writes reach read state through observation rather than optimistic snapshot editing.
     *
     * @param assignment Validated domain snapshot to create or update.
     * @return The mutation Job, or null when another write is active or this holder is closed.
     */
    fun save(assignment: Assignment) = guardedMutation(assignment.eventId == eventId) {
        repository.saveAssignment(assignment)
    }

    /**
     * Requests removal of an item present in the latest retained scoped list.
     * Missing local content or an unknown ID produces INVALID_INPUT without a repository
     * call. The repository still checks current references and deletion conflicts; no dependent
     * records are removed implicitly. Observation supplies the resulting list.
     *
     * @param id Identity of the currently displayed item or membership to remove.
     * @return The accepted mutation Job, or null when busy or closed.
     */
    fun remove(id: AssignmentId) = guardedMutation(state.value.data?.any { it.id == id } == true) {
        repository.removeAssignment(id)
    }
}

/**
 * Observed assignments across one member's teams, with member-response actions.
 * Raw assignments retain all response states. Event-detail joins, published-event
 * filtering, and localized presentation remain screen responsibilities.
 *
 * Observation starts during construction. Close the holder when its owning screen is
 * disposed, or let cancellation of the supplied parent scope stop all child work.
 * A new bound identity requires a new holder. Scope guards are not authorization.
 *
 * @param userId Member whose assignments are observed and whose responses are submitted.
 * @param repository Assignment observation and response boundary.
 * @param scope Lifecycle-bound parent scope with a Job and the intended UI dispatcher.
 */
class MyAssignmentsStateHolder(
    private val userId: UserId,
    private val repository: AssignmentRepository,
    scope: CoroutineScope,
) : RepositoryStateHolder<List<Assignment>>(scope, { repository.observeAssignmentsForUser(userId) }) {
    /**
     * Submits a member response using this holder's bound user identity.
     * The assignment must still be present in retained data and allocated to that user, or
     * the action produces INVALID_INPUT locally. The repository atomically checks the current
     * assignee again, rejects PENDING, and reports conflicts. This is not an authorization check.
     *
     * @param id Displayed assignment receiving the response.
     * @param response ACCEPTED or DECLINED choice; PENDING is rejected by the repository.
     * @return The accepted mutation Job, or null when busy or closed.
     */
    fun respond(id: AssignmentId, response: AssignmentResponse) = guardedMutation(
        state.value.data?.any { it.id == id && it.userId == userId } == true,
    ) { repository.respond(id, userId, response) }
}
