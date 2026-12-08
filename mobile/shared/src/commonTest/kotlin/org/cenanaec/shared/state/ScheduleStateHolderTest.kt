package org.cenanaec.shared.state

import kotlin.test.*
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.first
import org.cenanaec.shared.repository.RepositoryResult
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.Availability
import org.cenanaec.shared.model.AvailabilityStatus
import org.cenanaec.shared.model.EventStatus
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.platform.FixedClientEnvironment
import org.cenanaec.shared.repository.local.DemoRepositoryData

/** Verifies Schedule's observed rows and event-scoped declaration changes. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalUuidApi::class)
class ScheduleStateHolderTest {
    private val session = FakeNavigationSession("member-1", "worship")

    /** A write is restored by a new holder, clearing affects only that event, and drafts disappear. */
    @Test
    fun storesAndClearsAvailabilityPerEvent() = runTest {
        val environment = FixedClientEnvironment(Instant.parse("2026-11-04T16:00:00Z"), TimeZone.UTC)
        val graph = ClientDependencies.appDemo(environment)
        val holder = ScheduleStateHolder(graph, session, backgroundScope)
        runCurrent()
        val rows = requireNotNull(holder.state.value.data).upcoming
        assertEquals(3, rows.size)
        val first = rows.first().event
        holder.setAvailability(first.id, AvailabilityStatus.UNAVAILABLE)
        runCurrent()
        val declarations = assertIs<RepositoryResult.Success<List<Availability>>>(
            graph.availability.observeAvailability(session.teamId, session.userId).first(),
        )
        val saved = declarations.value.single { it.eventId == first.id }
        assertEquals(saved.id, Uuid.parse(saved.id).toString())
        holder.close()
        val reopened = ScheduleStateHolder(graph, session, backgroundScope)
        runCurrent()
        assertEquals(listOf(AvailabilityStatus.UNAVAILABLE, null, null), reopened.state.value.data?.upcoming?.map { it.availability })
        reopened.setAvailability(first.id, null)
        runCurrent()
        assertNull(reopened.state.value.data?.upcoming?.first()?.availability)
        graph.events.saveEvent(first.copy(status = EventStatus.DRAFT))
        runCurrent()
        assertEquals(2, reopened.state.value.data?.upcoming?.size)
        assertNull(reopened.setAvailability(first.id, AvailabilityStatus.AVAILABLE))
        reopened.close()
    }

    /** Past assignments stay visible but reject writes from stale or direct UI requests. */
    @Test
    fun pastAssignmentsAreReadOnly() = runTest {
        val seed = DemoRepositoryData.create()
        val event = seed.events.first()
        val graph = ClientDependencies.local(seed, FixedClientEnvironment(event.startsAt + 1.days, event.timeZone))
        val holder = ScheduleStateHolder(graph, session, backgroundScope)
        runCurrent()
        assertEquals(listOf(event.id), holder.state.value.data?.past?.map { it.event.id })
        assertEquals(emptyList(), holder.state.value.data?.upcoming)
        assertNull(holder.setAvailability(event.id, AvailabilityStatus.AVAILABLE))
        holder.close()
    }
}
