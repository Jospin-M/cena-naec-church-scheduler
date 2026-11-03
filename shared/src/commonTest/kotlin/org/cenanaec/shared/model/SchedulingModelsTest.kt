package org.cenanaec.shared.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

class SchedulingModelsTest {
    private val start = Instant.parse("2026-11-01T07:30:00Z")
    private val end = start + 1.hours
    private val teamId = TeamId("worship")
    private val userId = UserId("member-1")

    private fun event() = Event(
        id = EventId("service-1"),
        teamId = teamId,
        title = "Sunday service",
        startsAt = start,
        endsAt = end,
        timeZone = TimeZone.of("America/Edmonton"),
    )

    private fun availability() = Availability(
        id = AvailabilityId("availability-1"),
        userId = userId,
        teamId = teamId,
        startsAt = start,
        endsAt = end,
        status = AvailabilityStatus.UNAVAILABLE,
    )

    private fun assignment() = Assignment(
        id = AssignmentId("assignment-1"),
        eventId = EventId("service-1"),
        positionId = PositionId("vocalist"),
        userId = userId,
    )

    @Test
    fun schedulingIdentifiersRejectBlankValues() {
        for (blank in listOf("", " ", "\n\t")) {
            assertFailsWith<IllegalArgumentException> { AvailabilityId(blank) }
            assertFailsWith<IllegalArgumentException> { PositionId(blank) }
            assertFailsWith<IllegalArgumentException> { AssignmentId(blank) }
        }
    }

    @Test
    fun availabilityRejectsEmptyAndReversedIntervalsIncludingCopies() {
        assertFailsWith<IllegalArgumentException> { availability().copy(endsAt = start) }
        assertFailsWith<IllegalArgumentException> { availability().copy(endsAt = start - 1.hours) }
    }

    @Test
    fun availabilityOverlapsForEqualContainedAndPartiallyIntersectingIntervals() {
        val event = event()
        val declaration = availability()
        assertTrue(declaration.overlaps(event))
        assertTrue(declaration.copy(startsAt = start - 1.hours, endsAt = end + 1.hours).overlaps(event))
        assertTrue(declaration.copy(startsAt = start + 15.minutes, endsAt = end - 15.minutes).overlaps(event))
        assertTrue(declaration.copy(startsAt = end - 15.minutes, endsAt = end + 1.hours).overlaps(event))
        assertTrue(declaration.copy(startsAt = start - 1.hours, endsAt = start + 15.minutes).overlaps(event))
        assertTrue(declaration.copy(status = AvailabilityStatus.AVAILABLE).overlaps(event))
    }

    @Test
    fun touchingAndSeparatedAvailabilityIntervalsDoNotOverlap() {
        val event = event()
        val declaration = availability()
        assertFalse(declaration.copy(startsAt = end, endsAt = end + 1.hours).overlaps(event))
        assertFalse(declaration.copy(startsAt = start - 1.hours, endsAt = start).overlaps(event))
        assertFalse(declaration.copy(startsAt = end + 1.hours, endsAt = end + 2.hours).overlaps(event))
    }

    @Test
    fun availabilityInAnotherTeamDoesNotAffectAnEvent() {
        assertFalse(availability().copy(teamId = TeamId("welcome")).overlaps(event()))
    }

    @Test
    fun positionUpdatesValidateTheNameAndPreserveOwnership() {
        val position = Position(PositionId("vocalist"), teamId, "Vocalist")
        assertFailsWith<IllegalArgumentException> { position.copy(name = " \n") }
        val renamed = position.copy(name = "Lead vocalist")
        assertEquals(position.id, renamed.id)
        assertEquals(position.teamId, renamed.teamId)
        assertEquals("Vocalist", position.name)
    }

    @Test
    fun unfilledAssignmentsCannotBeAcceptedOrDeclined() {
        for (response in listOf(AssignmentResponse.ACCEPTED, AssignmentResponse.DECLINED)) {
            assertFailsWith<IllegalArgumentException> {
                assignment().copy(userId = null, response = response)
            }
        }
    }

    @Test
    fun reassignmentClearsAnyPreviousMembersResponseAndPreservesTheSlot() {
        for (response in AssignmentResponse.entries) {
            val original = assignment().copy(response = response)
            val reassigned = original.assignTo(UserId("member-2"))
            assertEquals(UserId("member-2"), reassigned.userId)
            assertEquals(AssignmentResponse.PENDING, reassigned.response)
            assertEquals(original.id, reassigned.id)
            assertEquals(original.eventId, reassigned.eventId)
            assertEquals(original.positionId, reassigned.positionId)
            assertEquals(userId, original.userId)
            assertEquals(response, original.response)
        }
    }

    @Test
    fun clearingOrRenewingAnAssignmentResetsItsResponse() {
        val accepted = assignment().copy(response = AssignmentResponse.ACCEPTED)
        val cleared = accepted.assignTo(null)
        assertNull(cleared.userId)
        assertEquals(AssignmentResponse.PENDING, cleared.response)
        assertEquals(AssignmentResponse.PENDING, accepted.assignTo(userId).response)
    }
}
