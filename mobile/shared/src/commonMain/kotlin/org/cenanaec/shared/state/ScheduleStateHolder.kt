package org.cenanaec.shared.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.*
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.shared.repository.RepositoryError

/** A scheduled event and the member's event-specific declaration. Null means Pending. */
data class ScheduleEntry(val event: Event, val availability: AvailabilityStatus?)

/** Assigned events by time period and upcoming published events open for availability. */
data class ScheduleSnapshot(
    val upcoming: List<ScheduleEntry>,
    val past: List<ScheduleEntry>,
    val unassigned: List<ScheduleEntry> = emptyList(),
)

/**
 * Observes published events, personal assignments, and the member's declarations. Closing cancels observations
 * and pending writes in the child scope.
 * @param dependencies Existing graph and clock.
 * @param session Active user and team.
 * @param scope UI-owned parent scope with a Job.
 */
class ScheduleStateHolder(
    private val dependencies: ClientDependencies,
    private val session: FakeNavigationSession,
    scope: CoroutineScope,
) : RepositoryStateHolder<ScheduleSnapshot>(scope, {
    combine(
        dependencies.events.observeEvents(session.teamId),
        dependencies.assignments.observeAssignmentsForUser(session.userId),
        dependencies.availability.observeAvailability(session.teamId, session.userId),
    ) { events, assignments, declarations ->
        val failure = listOf(events, assignments, declarations).filterIsInstance<RepositoryResult.Failure>().firstOrNull()
        if (failure != null) {
            failure
        } else {
            val personalAssignments = (assignments as RepositoryResult.Success).value.filter { it.userId == session.userId }
            val assignedIds = personalAssignments.asSequence()
                .filter { it.response != AssignmentResponse.DECLINED }
                .map(Assignment::eventId).toSet()
            val respondedOrAssignedIds = personalAssignments.map(Assignment::eventId).toSet()
            val byId = (declarations as RepositoryResult.Success).value.associateBy(Availability::id)
            val now = dependencies.environment.now()
            val rows = (events as RepositoryResult.Success).value.asSequence()
                .filter { it.teamId == session.teamId && it.status == EventStatus.PUBLISHED }
                .sortedWith(compareBy(Event::startsAt, Event::id))
                .map { event ->
                    val declaration = byId[scheduleAvailabilityId(session, event.id)]
                    ScheduleEntry(event, declaration?.takeIf {
                        it.startsAt == event.startsAt && it.endsAt == event.endsAt
                    }?.status)
                }.toList()
            val (upcoming, past) = rows.filter { it.event.id in assignedIds }.partition { it.event.startsAt >= now }
            val unassigned = rows.filter { it.event.startsAt >= now && it.event.id !in respondedOrAssignedIds }
            RepositoryResult.Success(ScheduleSnapshot(upcoming, past.asReversed(), unassigned))
        }
    }
}) {
    /**
     * Saves an event-scoped choice or clears it to Pending. Other declarations and assignment
     * responses are untouched. Current observation supplies the resulting status.
     * @param eventId Event displayed in the latest upcoming snapshot.
     * @param status Available or Unavailable, or null to clear this Schedule declaration.
     * @return Accepted child job, or null for an expired/missing event, busy holder or closed scope.
     */
    fun setAvailability(eventId: String, status: AvailabilityStatus?): kotlinx.coroutines.Job? {
        val schedule = state.value.data ?: return null
        val event = (schedule.upcoming + schedule.unassigned).firstOrNull { it.event.id == eventId }?.event ?: return null
        if (event.startsAt < dependencies.environment.now()) return null
        val id = scheduleAvailabilityId(session, event.id)
        return mutate {
            if (status != null) {
                dependencies.availability.saveAvailability(
                    Availability(id, session.userId, session.teamId, event.startsAt, event.endsAt, status, eventId = event.id),
                )
            } else {
                val result = dependencies.availability.removeAvailability(id)
                if (result == RepositoryResult.Failure(RepositoryError.NOT_FOUND)) {
                    RepositoryResult.Success(Unit)
                } else result
            }
        }
    }
}

/**
 * Creates an unambiguous ID for an event-specific Schedule declaration.
 * @param session Declaration owner and team.
 * @param eventId Stable occurrence identity.
 * @return Deterministic ID, independent of the event's current time range.
 */
internal fun scheduleAvailabilityId(session: FakeNavigationSession, eventId: String): String =
    "schedule:${session.teamId.length}:${session.teamId}:${session.userId.length}:${session.userId}:$eventId"
