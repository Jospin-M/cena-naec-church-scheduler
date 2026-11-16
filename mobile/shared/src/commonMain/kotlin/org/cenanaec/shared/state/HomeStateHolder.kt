package org.cenanaec.shared.state

import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.*
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.RepositoryResult

/** One of the active user's upcoming assignments, joined with its event and position. */
data class HomeAssignment(
    val event: Event,
    val position: Position,
    val response: AssignmentResponse,
    val availability: AvailabilityStatus? = null,
    val selfConfirmed: Boolean = false,
)

/** Home's last successful profile and ordered assignment preview. */
data class HomeSnapshot(val user: User, val next: HomeAssignment?, val upcoming: List<HomeAssignment>)

/**
 * Observes the profile, events, positions, assignments and Schedule choices for one session.
 * Refresh preserves the previous snapshot; closing or parent cancellation stops the reads.
 * @param dependencies Existing session graph and injected clock.
 * @param session Explicit fake user/team context; only the active user's published assignments are shown.
 * @param scope Screen-owned UI coroutine scope, which must have a Job.
 */
class HomeStateHolder(dependencies: ClientDependencies, session: FakeNavigationSession, scope: CoroutineScope) :
    RepositoryStateHolder<HomeSnapshot>(scope, {
        combine(
            dependencies.users.observeUser(session.userId),
            dependencies.events.observeEvents(session.teamId),
            dependencies.positions.observePositions(session.teamId),
            dependencies.assignments.observeAssignmentsForUser(session.userId),
            dependencies.availability.observeAvailability(session.teamId, session.userId),
        ) { user, events, positions, assignments, availability ->
            val failure = listOf(user, events, positions, assignments, availability)
                .filterIsInstance<RepositoryResult.Failure>().firstOrNull()
            failure ?: RepositoryResult.Success(
                selectHomeAssignments(
                    (user as RepositoryResult.Success).value,
                    session,
                    (events as RepositoryResult.Success).value,
                    (positions as RepositoryResult.Success).value,
                    (assignments as RepositoryResult.Success).value,
                    dependencies.environment.now(),
                    (availability as RepositoryResult.Success).value,
                ),
            )
        }
    })

/**
 * Selects the earliest upcoming assigned event and the following two distinct assigned events.
 * Declined, past, draft, foreign-team and unassigned slots cannot enter the preview. For tied
 * slots, prefer accepted responses and then stable IDs. No repository changes are made.
 * @param user Active profile.
 * @param session Active fake user/team context.
 * @param events Candidate event snapshots.
 * @param positions Candidate position snapshots.
 * @param assignments Candidate slots, possibly unsorted or missing related records.
 * @param now Injected cutoff; events starting exactly now are included.
 * @param availability The current user's declarations for matching event intervals.
 * @return A profile with the next assignment and up to two additional upcoming rows.
 */
internal fun selectHomeAssignments(
    user: User,
    session: FakeNavigationSession,
    events: List<Event>,
    positions: List<Position>,
    assignments: List<Assignment>,
    now: Instant,
    availability: List<Availability> = emptyList(),
): HomeSnapshot {
    val declarations = availability.associateBy(Availability::id)
    val eventIndex = events.filter {
        it.teamId == session.teamId && it.status == EventStatus.PUBLISHED && it.startsAt >= now
    }.associateBy(Event::id)
    val positionIndex = positions.filter { it.teamId == session.teamId }.associateBy(Position::id)
    val preview = assignments.asSequence()
        .filter { it.userId == session.userId && it.response != AssignmentResponse.DECLINED }
        .mapNotNull { slot ->
            val event = eventIndex[slot.eventId] ?: return@mapNotNull null
            val position = positionIndex[slot.positionId] ?: return@mapNotNull null
            val choice = declarations[scheduleAvailabilityId(session, event.id)]?.takeIf {
                it.startsAt == event.startsAt && it.endsAt == event.endsAt
            }
            slot.id to HomeAssignment(event, position, slot.response, choice?.status, slot.selfConfirmed)
        }
        .sortedWith(compareBy({ it.second.event.startsAt }, { it.second.event.id },
            { it.second.response != AssignmentResponse.ACCEPTED }, { it.first }))
        .distinctBy { it.second.event.id }
        .take(3)
        .map { it.second }
        .toList()
    return HomeSnapshot(user, preview.firstOrNull(), preview.drop(1))
}
