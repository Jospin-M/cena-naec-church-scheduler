package org.cenanaec.shared.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.*
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.shared.repository.map
import org.cenanaec.shared.repository.remote.RemoteAvailability

/** Assignment details and a resolved, read-only availability indicator. */
data class MemberEventAssignment(
    val assignment: Assignment,
    val position: Position,
    val member: User?,
    val availability: AvailabilityStatus?,
)

/** A null event means the selected occurrence is no longer visible to the current viewer. */
data class MemberEventSnapshot(
    val event: Event?,
    val assignments: List<MemberEventAssignment> = emptyList(),
    val teamAvailability: List<Pair<String, AvailabilityStatus?>> = emptyList(),
    val ownAvailability: AvailabilityStatus? = null,
)

/**
 * Observes the selected event and its assignment details while visible to the session.
 * Removal or loss of visibility replaces the snapshot. Closing cancels all nested observations.
 * @param dependencies Local graph.
 * @param session Current viewer, role and team.
 * @param eventId Stable occurrence ID from the guarded route.
 * @param scope Screen scope with a Job.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MemberEventStateHolder(
    private val dependencies: ClientDependencies, private val session: FakeNavigationSession, eventId: String, scope: CoroutineScope,
) : RepositoryStateHolder<MemberEventSnapshot>(scope, {
    dependencies.events.observeEvents(session.teamId).flatMapLatest { result ->
        when (result) {
            is RepositoryResult.Failure -> flowOf(result)
            is RepositoryResult.Success -> {
                val event = result.value.firstOrNull {
                    it.id == eventId && session.canView(it)
                }
                if (event == null) flowOf(RepositoryResult.Success(MemberEventSnapshot(null)))
                else if (dependencies.securedTeam != null && !session.canManage()) {
                    observeOwnEventAssignments(dependencies, session, event)
                } else {
                    val details = observeMemberEventAssignments(dependencies, event)
                    val availability = dependencies.availability as? RemoteAvailability
                    if (dependencies.securedTeam?.canManage == true && availability != null) {
                        combine(details, availability.observeTeamEventAvailability(event)) { result, declarations ->
                            when {
                                result is RepositoryResult.Failure -> result
                                declarations is RepositoryResult.Failure -> declarations
                                else -> RepositoryResult.Success(
                                    (result as RepositoryResult.Success).value.copy(
                                        teamAvailability = (declarations as RepositoryResult.Success).value,
                                    ),
                                )
                            }
                        }
                    } else details
                }
            }
        }
    }
}) {
    /**
     * Sends a response for the current member's pending slot on the visible event.
     * @param assignmentId Slot selected on this screen.
     * @param response Confirm or decline.
     * @return The child job, or null if the slot is unavailable or another write is running.
     */
    fun respond(assignmentId: String, response: AssignmentResponse): kotlinx.coroutines.Job? {
        val snapshot = state.value.data ?: return null
        if (snapshot.event?.status != EventStatus.PUBLISHED ||
            snapshot.assignments.none { it.assignment.id == assignmentId &&
                it.assignment.userId == session.userId && it.assignment.response == AssignmentResponse.PENDING }
        ) return null
        return mutate { dependencies.assignments.respond(assignmentId, session.userId, response) }
    }
}

/**
 * Loads only the signed-in member's slots and declaration from authorized repositories.
 * @param dependencies Active authenticated repository graph.
 * @param session Active member and team.
 * @param event Visible occurrence.
 * @return Event details without other members' assignments or declarations.
 */
private fun observeOwnEventAssignments(
    dependencies: ClientDependencies, session: FakeNavigationSession, event: Event,
): Flow<RepositoryResult<MemberEventSnapshot>> = combine(
    dependencies.assignments.observeAssignmentsForUser(session.userId),
    dependencies.positions.observePositions(event.teamId),
    dependencies.availability.observeEventAvailability(event, session.userId),
) { slots, positions, availability ->
    val failure = listOf(slots, positions, availability).filterIsInstance<RepositoryResult.Failure>().firstOrNull()
    failure ?: run {
        val positionIndex = (positions as RepositoryResult.Success).value.associateBy(Position::id)
        val choice = (availability as RepositoryResult.Success).value
        val rows = (slots as RepositoryResult.Success).value
            .filter { it.eventId == event.id && it.userId == session.userId }
            .mapNotNull { slot ->
                positionIndex[slot.positionId]?.let { MemberEventAssignment(slot, it, null, choice) }
            }
        RepositoryResult.Success(MemberEventSnapshot(event, rows, ownAvailability = choice))
    }
}

/**
 * Joins event slots with positions, profiles and event-specific declarations. Changing assignees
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
 * Observes the assignee and resolves their explicit choice for this occurrence.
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
    val declaration = if (dependencies.securedTeam != null) {
        dependencies.availability.observeEventAvailability(event, userId)
    } else dependencies.availability.observeAvailability(event.teamId, userId).map { result ->
        result.map { declarations ->
            declarations.firstOrNull {
                it.id == scheduleId && it.startsAt == event.startsAt && it.endsAt == event.endsAt
            }?.status
        }
    }
    return combine(dependencies.users.observeUser(userId), declaration) { user, availability ->
        when {
            user is RepositoryResult.Failure -> user
            availability is RepositoryResult.Failure -> availability
            else -> {
                RepositoryResult.Success(row.copy(member = (user as RepositoryResult.Success).value,
                    availability = (availability as RepositoryResult.Success).value))
            }
        }
    }
}
