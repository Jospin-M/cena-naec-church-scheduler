package org.cenanaec.shared.model

import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

enum class EventStatus {
    DRAFT,
    PUBLISHED,
}

/**
 * A scheduled occurrence owned by one team. Instants disambiguate daylight-saving
 * transitions; [timeZone] retains the zone used when presenting or editing it.
 * Recurrence, assignments, and member responses are separate concerns.
 */
data class Event(
    val id: EventId,
    val teamId: TeamId,
    val title: String,
    val startsAt: Instant,
    val endsAt: Instant,
    val timeZone: TimeZone,
    val status: EventStatus = EventStatus.DRAFT,
    val description: String? = null,
    val location: String? = null,
) {
    init {
        require(title.isNotBlank()) { "Event title must not be blank" }
        require(endsAt > startsAt) { "Event end must be after its start" }
    }

    val duration: Duration
        get() = endsAt - startsAt
}
