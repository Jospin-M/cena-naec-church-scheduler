package org.cenanaec.shared.state

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.datetime.TimeZone
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.*
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.platform.FixedClientEnvironment
import org.cenanaec.shared.repository.local.DemoRepositoryData

/** Tests assignment ordering, filtering and live app graph observation. */
class HomeStateHolderTest {
    private val seed = DemoRepositoryData.create()
    private val session = FakeNavigationSession("member-1", "worship")
    private val member = seed.users.first { it.id == session.userId }
    private val event = seed.events.first()
    private val slot = seed.assignments.first()
    private val now = event.startsAt

    /** Filters past, draft, foreign, declined and other-user slots, then orders and caps distinct events. */
    @Test
    fun previewSelectsOnlyUpcomingAssignmentsForTheActiveMember() {
        val future = (0..4).map { index ->
            event.copy(id = "e$index", startsAt = now + index.days, endsAt = event.endsAt + index.days)
        }
        val excluded = listOf(
            event.copy(id = "past", startsAt = now - 1.days, endsAt = event.endsAt - 1.days),
            event.copy(id = "draft", status = EventStatus.DRAFT),
            event.copy(id = "foreign", teamId = "another"),
            event.copy(id = "declined"),
            event.copy(id = "unassigned"),
        )
        val assignments = future.map { slot.copy(id = it.id, eventId = it.id) }.reversed() +
            excluded.map { slot.copy(id = it.id, eventId = it.id) }.map {
                when (it.id) {
                    "declined" -> it.copy(response = AssignmentResponse.DECLINED)
                    "unassigned" -> it.copy(userId = "leader-1")
                    else -> it
                }
            } + slot.copy(id = "accepted", eventId = "e0", response = AssignmentResponse.ACCEPTED)
        val result = selectHomeAssignments(member, session, future + excluded, seed.positions, assignments, now)
        assertEquals("e0", result.next?.event?.id)
        assertEquals(AssignmentResponse.ACCEPTED, result.next?.response)
        assertEquals(listOf("e1", "e2"), result.upcoming.map { it.event.id })
    }

    /** Empty or incomplete relations do not fabricate a next assignment. */
    @Test
    fun missingPositionProducesAnEmptyPreview() {
        val result = selectHomeAssignments(member, session, listOf(event), emptyList(), listOf(slot), now)
        assertNull(result.next)
        assertEquals(emptyList(), result.upcoming)
    }

    /** The app seed loads three future assignments and the holder observes event publication changes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun appGraphHomeUpdatesWhenAnEventIsUnpublished() = runTest {
        val environment = FixedClientEnvironment(Instant.parse("2026-11-03T16:00:00Z"), TimeZone.of("America/Edmonton"))
        val graph = ClientDependencies.appDemo(environment)
        val holder = HomeStateHolder(graph, session, backgroundScope)
        runCurrent()
        val initial = requireNotNull(holder.state.value.data)
        assertEquals("Daniel Agyemang", initial.user.displayName)
        assertEquals(2, initial.upcoming.size)
        val first = requireNotNull(initial.next).event
        graph.events.saveEvent(first.copy(status = EventStatus.DRAFT))
        runCurrent()
        val updated = requireNotNull(holder.state.value.data)
        assertEquals(initial.upcoming.first().event.id, updated.next?.event?.id)
        assertEquals(1, updated.upcoming.size)
        holder.close()
    }
}
