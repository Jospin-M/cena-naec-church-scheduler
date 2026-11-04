package org.cenanaec.shared.state

import kotlin.test.*
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.AssignmentResponse
import org.cenanaec.shared.model.AvailabilityStatus
import org.cenanaec.shared.model.EventStatus
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.platform.FixedClientEnvironment

/** Checks live details, explicit availability and publication boundaries. */
@OptIn(ExperimentalCoroutinesApi::class)
class MemberEventStateHolderTest {
    /** An event-specific choice overrides general availability without changing assignment response. */
    @Test
    fun detailsUseLiveAvailabilityAndClearWhenUnpublished() = runTest {
        val graph = ClientDependencies.appDemo(FixedClientEnvironment(
            Instant.parse("2026-11-04T16:00:00Z"), TimeZone.UTC,
        ))
        val session = FakeNavigationSession("member-1", "worship")
        val details = MemberEventStateHolder(graph, session, "service-1", backgroundScope)
        val schedule = ScheduleStateHolder(graph, session, backgroundScope)
        runCurrent()
        val snapshot = requireNotNull(details.state.value.data)
        assertEquals(4, snapshot.assignments.size)
        val ownRow = snapshot.assignments.first()
        assertEquals("Daniel Agyemang", ownRow.member?.displayName)
        assertEquals(AvailabilityStatus.AVAILABLE, ownRow.availability)
        assertEquals(AssignmentResponse.ACCEPTED, ownRow.assignment.response)
        schedule.setAvailability("service-1", AvailabilityStatus.UNAVAILABLE)
        runCurrent()
        val changed = requireNotNull(details.state.value.data).assignments.first()
        assertEquals(AvailabilityStatus.UNAVAILABLE, changed.availability)
        assertEquals(AssignmentResponse.ACCEPTED, changed.assignment.response)
        graph.events.saveEvent(requireNotNull(snapshot.event).copy(status = EventStatus.DRAFT))
        runCurrent()
        assertEquals(MemberEventSnapshot(null), details.state.value.data)
        details.close()
        schedule.close()
    }
}
