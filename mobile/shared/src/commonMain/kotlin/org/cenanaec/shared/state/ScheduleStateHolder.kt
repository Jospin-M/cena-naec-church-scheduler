package org.cenanaec.shared.state

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.*
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.shared.repository.RepositoryError

/** A scheduled event and the member's event-specific declaration. Null means Pending. */
data class ScheduleEntry(val event: Event, val availability: AvailabilityStatus?)

/** Separate ordered lists for the Schedule tabs. */
data class ScheduleSnapshot(val upcoming: List<ScheduleEntry>, val past: List<ScheduleEntry>)

/**
 * Observes assigned published events and the member's declarations. Closing cancels observations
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
            val assignedIds = (assignments as RepositoryResult.Success).value.asSequence()
                .filter { it.userId == session.userId && it.response != AssignmentResponse.DECLINED }
                .map(Assignment::eventId).toSet()
            val choices = (declarations as RepositoryResult.Success).value
            val now = dependencies.environment.now()
            val rows = (events as RepositoryResult.Success).value.asSequence()
                .filter { it.id in assignedIds && it.teamId == session.teamId && it.status == EventStatus.PUBLISHED }
                .sortedWith(compareBy(Event::startsAt, Event::id))
                .map { event ->
                    val declaration = choices.findScheduleDeclaration(session, event.id)
                    ScheduleEntry(event, declaration?.takeIf {
                        it.startsAt == event.startsAt && it.endsAt == event.endsAt
                    }?.status)
                }.toList()
            val (upcoming, past) = rows.partition { it.event.startsAt >= now }
            RepositoryResult.Success(ScheduleSnapshot(upcoming, past.asReversed()))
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
    @OptIn(ExperimentalUuidApi::class)
    fun setAvailability(eventId: String, status: AvailabilityStatus?): kotlinx.coroutines.Job? {
        val event = state.value.data?.upcoming?.firstOrNull { it.event.id == eventId }?.event ?: return null
        if (event.startsAt < dependencies.environment.now()) return null
        return mutate {
            val declarations = dependencies.availability.observeAvailability(session.teamId, session.userId).first()
            if (declarations is RepositoryResult.Failure) return@mutate declarations
            val existing = (declarations as RepositoryResult.Success).value.findScheduleDeclaration(session, event.id)
            if (status != null) {
                val id = existing?.id ?: Uuid.random().toString()
                dependencies.availability.saveAvailability(
                    Availability(id, session.userId, session.teamId, event.startsAt, event.endsAt, status, eventId = event.id),
                )
            } else {
                val id = existing?.id ?: return@mutate RepositoryResult.Success(Unit)
                val result = dependencies.availability.removeAvailability(id)
                if (result == RepositoryResult.Failure(RepositoryError.NOT_FOUND)) {
                    RepositoryResult.Success(Unit)
                } else result
            }
        }
    }
}

/**
 * Finds the declaration for an event, including legacy records keyed by the old schedule ID.
 * @param session Declaration owner and team.
 * @param eventId Stable occurrence identity.
 * @return The saved declaration, if one exists.
 */
internal fun List<Availability>.findScheduleDeclaration(session: FakeNavigationSession, eventId: String): Availability? {
    val legacyId = "schedule:${session.teamId.length}:${session.teamId}:${session.userId.length}:${session.userId}:$eventId"
    return firstOrNull {
        it.teamId == session.teamId && it.userId == session.userId &&
            (it.eventId == eventId || (it.eventId == null && it.id == legacyId))
    }
}
