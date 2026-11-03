package org.cenanaec.shared.repository

import kotlinx.coroutines.flow.Flow
import org.cenanaec.shared.model.Assignment
import org.cenanaec.shared.model.AssignmentId
import org.cenanaec.shared.model.AssignmentResponse
import org.cenanaec.shared.model.EventId
import org.cenanaec.shared.model.UserId

/** Assignment slots and member responses. See docs/repository-contracts.md. */
interface AssignmentRepository {
    fun observeAssignments(eventId: EventId): Flow<RepositoryResult<List<Assignment>>>

    /** Assignments across the user's teams, including pending and declined responses. */
    fun observeAssignmentsForUser(userId: UserId): Flow<RepositoryResult<List<Assignment>>>

    /**
     * Creates a pending slot. Existing slots keep their event and position IDs.
     * An assignee change resets the response to PENDING. Use respond for member responses.
     */
    suspend fun saveAssignment(assignment: Assignment): RepositoryResult<Assignment>

    /**
     * Records ACCEPTED or DECLINED atomically for the current assignee.
     * PENDING is INVALID_INPUT; a different or absent assignee is CONFLICT.
     * This identifies the responding member, not an authentication credential.
     */
    suspend fun respond(
        id: AssignmentId,
        userId: UserId,
        response: AssignmentResponse,
    ): RepositoryResult<Assignment>

    suspend fun removeAssignment(id: AssignmentId): RepositoryResult<Unit>
}
