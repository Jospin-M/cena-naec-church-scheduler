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

/**
 * Behavioral tests for availability boundaries and assignment request invariants.
 *
 * Fixtures use deterministic IDs and timestamps. Assertions specify observable outcomes
 * rather than relying on external services or production credentials.
 */
class SchedulingModelsTest {
    private val start = Instant.parse("2026-11-01T07:30:00Z")
    private val end = start + 1.hours
    private val teamId = TeamId("worship")
    private val userId = UserId("member-1")

    /**
     * Builds a fixed event spanning Edmonton's repeated autumn local hour.
     * Its stable team and IDs let tests vary scope or boundaries with copy.
     *
     * @return A fresh, valid one-hour event fixture.
     */
    private fun event() = Event(
        id = EventId("service-1"),
        teamId = teamId,
        title = "Sunday service",
        startsAt = start,
        endsAt = end,
        timeZone = TimeZone.of("America/Edmonton"),
    )

    /**
     * Builds an explicit unavailable declaration matching the fixture event interval.
     * Tests alter its scope, status, and endpoints without consulting the device clock.
     *
     * @return A fresh declaration for the fixture member and team.
     */
    private fun availability() = Availability(
        id = AvailabilityId("availability-1"),
        userId = userId,
        teamId = teamId,
        startsAt = start,
        endsAt = end,
        status = AvailabilityStatus.UNAVAILABLE,
    )

    /**
     * Builds a pending assignment for the fixture member, event, and position.
     * The IDs are deterministic and no repository write is performed.
     *
     * @return A fresh allocated slot whose response can be varied by the scenario.
     */
    private fun assignment() = Assignment(
        id = AssignmentId("assignment-1"),
        eventId = EventId("service-1"),
        positionId = PositionId("vocalist"),
        userId = userId,
    )

    /**
     * Checks all scheduling-specific ID wrappers with empty and whitespace-only inputs. Each wrapper must reject unusable lookup keys.
     */
    @Test
    fun schedulingIdentifiersRejectBlankValues() {
        for (blank in listOf("", " ", "\n\t")) {
            assertFailsWith<IllegalArgumentException> { AvailabilityId(blank) }
            assertFailsWith<IllegalArgumentException> { PositionId(blank) }
            assertFailsWith<IllegalArgumentException> { AssignmentId(blank) }
        }
    }

    /**
     * Copies a declaration with equal or reversed endpoints and expects validation failures. Snapshot updates must retain the positive-interval invariant.
     */
    @Test
    fun availabilityRejectsEmptyAndReversedIntervalsIncludingCopies() {
        assertFailsWith<IllegalArgumentException> { availability().copy(endsAt = start) }
        assertFailsWith<IllegalArgumentException> { availability().copy(endsAt = start - 1.hours) }
    }

    /**
     * Checks equal, containing, contained, and partial interval intersections in the same team. Both declaration statuses must use identical temporal-overlap semantics.
     */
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

    /**
     * Compares declarations before, after, and exactly touching event boundaries. Half-open intervals must not overlap solely because endpoints are equal.
     */
    @Test
    fun touchingAndSeparatedAvailabilityIntervalsDoNotOverlap() {
        val event = event()
        val declaration = availability()
        assertFalse(declaration.copy(startsAt = end, endsAt = end + 1.hours).overlaps(event))
        assertFalse(declaration.copy(startsAt = start - 1.hours, endsAt = start).overlaps(event))
        assertFalse(declaration.copy(startsAt = end + 1.hours, endsAt = end + 2.hours).overlaps(event))
    }

    /**
     * Reuses a matching interval under another team ID. Temporal coincidence must not bypass team scoping in overlap checks.
     */
    @Test
    fun availabilityInAnotherTeamDoesNotAffectAnEvent() {
        assertFalse(availability().copy(teamId = TeamId("welcome")).overlaps(event()))
    }

    /**
     * Checks blank-name rejection and a valid rename through copy. Renaming must retain position identity/team and leave the original label unchanged.
     */
    @Test
    fun positionUpdatesValidateTheNameAndPreserveOwnership() {
        val position = Position(PositionId("vocalist"), teamId, "Vocalist")
        assertFailsWith<IllegalArgumentException> { position.copy(name = " \n") }
        val renamed = position.copy(name = "Lead vocalist")
        assertEquals(position.id, renamed.id)
        assertEquals(position.teamId, renamed.teamId)
        assertEquals("Vocalist", position.name)
    }

    /**
     * Attempts to store accepted and declined responses on slots without an assignee. Both states must violate the model invariant.
     */
    @Test
    fun unfilledAssignmentsCannotBeAcceptedOrDeclined() {
        for (response in listOf(AssignmentResponse.ACCEPTED, AssignmentResponse.DECLINED)) {
            assertFailsWith<IllegalArgumentException> {
                assignment().copy(userId = null, response = response)
            }
        }
    }

    /**
     * Reassigns snapshots from every response state and verifies pending output. Slot identity, event, position, and the original snapshot must remain intact.
     */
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

    /**
     * Clears an accepted slot and re-requests the same member. Both operations must remove prior acceptance and produce pending requests.
     */
    @Test
    fun clearingOrRenewingAnAssignmentResetsItsResponse() {
        val accepted = assignment().copy(response = AssignmentResponse.ACCEPTED)
        val cleared = accepted.assignTo(null)
        assertNull(cleared.userId)
        assertEquals(AssignmentResponse.PENDING, cleared.response)
        assertEquals(AssignmentResponse.PENDING, accepted.assignTo(userId).response)
    }
}
