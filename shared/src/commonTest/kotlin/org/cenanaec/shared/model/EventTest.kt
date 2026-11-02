package org.cenanaec.shared.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant
import kotlin.time.Duration.Companion.hours
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

class EventTest {
    private fun event(
        startsAt: Instant = Instant.parse("2026-11-01T07:30:00Z"),
        endsAt: Instant = Instant.parse("2026-11-01T08:30:00Z"),
    ) = Event(
        id = EventId("service-1"),
        teamId = TeamId("worship"),
        title = "Sunday service",
        startsAt = startsAt,
        endsAt = endsAt,
        timeZone = TimeZone.of("America/Edmonton"),
    )

    @Test
    fun equalOrReversedEventBoundariesAreRejected() {
        val start = Instant.parse("2026-11-01T07:30:00Z")
        assertFailsWith<IllegalArgumentException> { event(start, start) }
        assertFailsWith<IllegalArgumentException> { event(start, start - 1.hours) }
    }

    @Test
    fun copiedEventsMustStillHaveAValidTitleAndTimeRange() {
        val original = event()
        assertFailsWith<IllegalArgumentException> { original.copy(title = " ") }
        assertFailsWith<IllegalArgumentException> { original.copy(endsAt = original.startsAt) }
        assertEquals(1.hours, original.duration)
    }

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

    @Test
    fun eventsCanCrossMidnightWithoutChangingTheOwningTeamOrDisplayZone() {
        val overnight = event(
            startsAt = Instant.parse("2026-11-03T06:30:00Z"),
            endsAt = Instant.parse("2026-11-03T08:30:00Z"),
        )
        assertEquals("2026-11-02", overnight.startsAt.toLocalDateTime(overnight.timeZone).date.toString())
        assertEquals("2026-11-03", overnight.endsAt.toLocalDateTime(overnight.timeZone).date.toString())
        assertEquals(2.hours, overnight.duration)
    }

    @Test
    fun publishingADraftPreservesItsScheduleAndLeavesTheDraftUnchanged() {
        val draft = event()
        val published = draft.copy(status = EventStatus.PUBLISHED)
        assertEquals(EventStatus.DRAFT, draft.status)
        assertEquals(draft, published.copy(status = EventStatus.DRAFT))
    }
}
