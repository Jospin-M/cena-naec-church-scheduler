package org.cenanaec.shared.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.*
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.RepositoryResult

/** Assignment details and a resolved, read-only availability indicator. */
data class MemberEventAssignment(
    val assignment: Assignment,
    val position: Position,
    val member: User?,
    val availability: AvailabilityStatus?,
)

/** A null event means the selected occurrence is no longer visible to this member. */
data class MemberEventSnapshot(val event: Event?, val assignments: List<MemberEventAssignment> = emptyList())

/**
 * Observes the selected published event and its assignment details. Removal or unpublishing
 * replaces the snapshot, and closing the holder cancels all nested observations.
 * @param dependencies Local graph.
 * @param session Current member and team.
 * @param eventId Stable occurrence ID from the guarded route.
 * @param scope Screen scope with a Job.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MemberEventStateHolder(
    dependencies: ClientDependencies, session: FakeNavigationSession, eventId: String, scope: CoroutineScope,
) : RepositoryStateHolder<MemberEventSnapshot>(scope, {
    dependencies.events.observeEvents(session.teamId).flatMapLatest { result ->
        when (result) {
            is RepositoryResult.Failure -> flowOf(result)
            is RepositoryResult.Success -> {
                val event = result.value.firstOrNull {
                    it.id == eventId && it.teamId == session.teamId && it.status == EventStatus.PUBLISHED
                }
                if (event == null) flowOf(RepositoryResult.Success(MemberEventSnapshot(null)))
                else observeMemberEventAssignments(dependencies, event)
            }
        }
    }
})

/**
 * Joins event slots with positions, profiles and scoped declarations. Changing assignees
 * cancels the previous profile/declaration observations.
 * @param dependencies Local repository graph.
 * @param event Visible occurrence whose slots are read.
 * @return Live detail snapshots or typed read failures.
 */
@OptIn(ExperimentalCoroutinesApi::class)
private fun observeMemberEventAssignments(
    dependencies: ClientDependencies, event: Event,
): Flow<RepositoryResult<MemberEventSnapshot>> =
    combine(dependencies.assignments.observeAssignments(event.id), dependencies.positions.observePositions(event.teamId)) { slots, positions ->
        slots to positions
    }.flatMapLatest { (slots, positions) ->
        when {
            slots is RepositoryResult.Failure -> flowOf(slots)
            positions is RepositoryResult.Failure -> flowOf(positions)
            else -> {
                val positionIndex = (positions as RepositoryResult.Success).value.associateBy(Position::id)
                val rows = (slots as RepositoryResult.Success).value.mapNotNull { slot ->
                    positionIndex[slot.positionId]?.let { position -> MemberEventAssignment(slot, position, null, null) }
                }
                if (rows.isEmpty()) flowOf(RepositoryResult.Success(MemberEventSnapshot(event)))
                else combine(rows.map { observeAssignmentMember(dependencies, event, it) }) { results ->
                    val failure = results.filterIsInstance<RepositoryResult.Failure>().firstOrNull()
                    failure ?: RepositoryResult.Success(MemberEventSnapshot(event,
                        results.map { (it as RepositoryResult.Success).value }))
                }
            }
        }
    }

/**
 * Observes the assignee and derives availability separately from the recorded response.
 * @param dependencies Local profile and declaration repositories.
 * @param event Occurrence providing the interval and team.
 * @param row Slot with its position and no joined profile yet.
 * @return Updated row or the typed failure from either read.
 */
private fun observeAssignmentMember(
    dependencies: ClientDependencies, event: Event, row: MemberEventAssignment,
): Flow<RepositoryResult<MemberEventAssignment>> {
    val userId = row.assignment.userId ?: return flowOf(RepositoryResult.Success(row))
    val scheduleId = scheduleAvailabilityId(FakeNavigationSession(userId, event.teamId), event.id)
    return combine(dependencies.users.observeUser(userId), dependencies.availability.observeAvailability(event.teamId, userId)) { user, availability ->
        when {
            user is RepositoryResult.Failure -> user
            availability is RepositoryResult.Failure -> availability
            else -> {
                val declarations = (availability as RepositoryResult.Success).value
                val eventChoice = declarations.firstOrNull {
                    it.id == scheduleId && it.startsAt == event.startsAt && it.endsAt == event.endsAt
                }
                val overlaps = declarations.filter { it.overlaps(event) && !it.id.startsWith("schedule:") }
                val covered = overlaps.firstOrNull { it.startsAt <= event.startsAt && it.endsAt >= event.endsAt }
                val status = eventChoice?.status ?: covered?.status?.takeIf { status -> overlaps.all { it.status == status } }
                RepositoryResult.Success(row.copy(member = (user as RepositoryResult.Success).value, availability = status))
            }
        }
    }
}
