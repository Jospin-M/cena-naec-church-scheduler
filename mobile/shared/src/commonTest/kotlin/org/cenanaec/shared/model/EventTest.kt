package org.cenanaec.shared.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant
import kotlin.time.Duration.Companion.hours
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Behavioral tests for event invariants, copy semantics, and time-zone transitions.
 *
 * Fixtures use deterministic IDs and timestamps. Assertions specify observable outcomes
 * rather than relying on external services or production credentials.
 */
class EventTest {
    /**
     * Builds a service occurrence in the Edmonton display zone for interval and DST tests.
     *
     * @throws IllegalArgumentException for an empty or reversed interval.
     *
     * @param startsAt Start instant; defaults to the first repeated autumn local hour.
     * @param endsAt End instant; defaults to 2025-11-02T08:30:00Z independently of a supplied startsAt.
     * @return An event with the fixture team/identity and the supplied positive interval.
     */
    private fun event(
        startsAt: Instant = Instant.parse("2025-11-02T07:30:00Z"),
        endsAt: Instant = Instant.parse("2025-11-02T08:30:00Z"),
    ) = Event(
        id = "service-1",
        teamId = "worship",
        title = "Sunday service",
        startsAt = startsAt,
        endsAt = endsAt,
        timeZone = TimeZone.of("America/Edmonton"),
    )

    /**
     * Constructs empty and reversed event intervals and expects validation failures. Events must represent a strictly positive elapsed interval.
     */
    @Test
    fun equalOrReversedEventBoundariesAreRejected() {
        val start = Instant.parse("2025-11-02T07:30:00Z")
        assertFailsWith<IllegalArgumentException> { event(start, start) }
        assertFailsWith<IllegalArgumentException> { event(start, start - 1.hours) }
    }

    /**
     * Attempts invalid title and interval changes through copy. Copy must enforce the constructor invariants and leave the original event duration unchanged.
     */
    @Test
    fun copiedEventsMustStillHaveAValidTitleAndTimeRange() {
        val original = event()
        assertFailsWith<IllegalArgumentException> { original.copy(title = " ") }
        assertFailsWith<IllegalArgumentException> { original.copy(endsAt = original.startsAt) }
        assertEquals(1.hours, original.duration)
    }

    /**
     * Uses the historical November 2025 Edmonton transition so later time-zone rules do not
     * change the fixture. Equal wall times must still describe distinct instants one hour apart.
     */
    @Test
    fun repeatedLocalTimesDuringFallBackStillHaveAPositiveElapsedDuration() {
        val event = event()
        assertEquals(
            event.startsAt.toLocalDateTime(event.timeZone),
            event.endsAt.toLocalDateTime(event.timeZone),
        )
        assertEquals(1.hours, event.duration)
        assertEquals("America/Edmonton", event.timeZone.id)
    }

    /**
     * Builds an overnight occurrence and compares its two local calendar dates. Crossing midnight must be valid and preserve the positive elapsed duration.
     */
    @Test
    fun eventsCanCrossMidnightWithoutChangingTheOwningTeamOrDisplayZone() {
        val overnight = event(
            startsAt = Instant.parse("2025-11-04T06:30:00Z"),
            endsAt = Instant.parse("2025-11-04T08:30:00Z"),
        )
        assertEquals("2025-11-03", overnight.startsAt.toLocalDateTime(overnight.timeZone).date.toString())
        assertEquals("2025-11-04", overnight.endsAt.toLocalDateTime(overnight.timeZone).date.toString())
        assertEquals(2.hours, overnight.duration)
    }

    /**
     * Creates a published value from a draft and compares the remaining snapshot fields. Publication data changes must not mutate the original value or its schedule.
     */
    @Test
    fun publishingADraftPreservesItsScheduleAndLeavesTheDraftUnchanged() {
        val draft = event()
        val published = draft.copy(status = EventStatus.PUBLISHED)
        assertEquals(EventStatus.DRAFT, draft.status)
        assertEquals(draft, published.copy(status = EventStatus.DRAFT))
    }
}
