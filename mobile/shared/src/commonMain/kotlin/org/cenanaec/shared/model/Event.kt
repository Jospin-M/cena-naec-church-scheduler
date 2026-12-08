package org.cenanaec.shared.model

import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

/**
 * Publication state of event data.
 * Changing this value does not itself notify members or authorize access.
 */
enum class EventStatus {
    /**
     * An occurrence still being prepared; member-facing visibility is a separate caller policy.
     */
    DRAFT,
    /**
     * An occurrence marked ready for publication; this flag alone triggers no notifications.
     */
    PUBLISHED,
    /** A terminal event retained in the team history. */
    CANCELLED,
}

/**
 * One scheduled occurrence owned by a team, with unambiguous start and end instants.
 * The display zone is retained for editing and presentation; it does not change the instants.
 * Recurrence, assignments, permissions, and notification delivery are separate concerns.
 *
 * Construction and copy validate the title and interval.
 * All non-null ID fields use shared non-blank String validation, including through copy.
 *
 * @throws IllegalArgumentException for a blank ID/title or a non-positive interval.
 *
 * @property id Stable event identity. Uses a non-blank String key.
 * @property teamId Owning team; existence and ownership changes are repository concerns. Uses a non-blank String key.
 * @property title Non-blank event label.
 * @property startsAt Inclusive beginning of the scheduled occurrence.
 * @property endsAt End instant, strictly later than startsAt.
 * @property timeZone Explicit display/editing time zone, independent of the device zone.
 * @property status Draft or published data state; defaults to DRAFT.
 * @property description Optional event details.
 * @property location Optional location text; no address validation is performed.
 */
data class Event(
    val id: String,
    val teamId: String,
    val title: String,
    val startsAt: Instant,
    val endsAt: Instant,
    val timeZone: TimeZone,
    val status: EventStatus = EventStatus.DRAFT,
    val description: String? = null,
    val location: String? = null,
) {
    init {
        requireNonBlankIdentifier(id, "Event")
        requireNonBlankIdentifier(teamId, "Team")
        require(title.isNotBlank()) { "Event title must not be blank" }
        require(endsAt > startsAt) { "Event end must be after its start" }
    }

    /**
     * Elapsed time between the stored instants, computed without consulting the device clock.
     * This may differ from wall-clock duration across a daylight-saving transition.
     * No event fields or repository records are changed by reading this property.
     */
    val duration: Duration
        get() = endsAt - startsAt
}
