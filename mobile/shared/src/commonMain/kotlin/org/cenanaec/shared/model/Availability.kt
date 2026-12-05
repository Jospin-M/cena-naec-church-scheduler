package org.cenanaec.shared.model

import kotlin.time.Instant

/**
 * Explicit availability choice for a declared interval.
 * Neither value represents the absence of a declaration or resolves conflicting declarations.
 */
enum class AvailabilityStatus {
    /**
     * The user explicitly declares availability over this interval; conflicts are resolved elsewhere.
     */
    AVAILABLE,
    /**
     * The user explicitly declares unavailability over this interval.
     */
    UNAVAILABLE,
}

/**
 * An explicit declaration for one user and team over the half-open interval `[startsAt, endsAt)`.
 * Missing records mean unknown availability. Instants avoid ambiguous local times; forms
 * must resolve local input before construction. Overlapping declarations remain separate records.
 *
 * All non-null ID fields use shared non-blank String validation, including through copy.
 *
 * @throws IllegalArgumentException for a blank ID or an empty/reversed interval, including through copy.
 *
 * @property id Stable declaration identity. Uses a non-blank String key.
 * @property userId User making the declaration. Uses a non-blank String key.
 * @property teamId Team to which the declaration applies. Uses a non-blank String key.
 * @property startsAt Inclusive beginning of the declaration.
 * @property endsAt Exclusive end, strictly after startsAt.
 * @property status Explicit available/unavailable choice; no optimistic default is assumed.
 * @property note Optional context supplied by the user.
 */
data class Availability(
    val id: String,
    val userId: String,
    val teamId: String,
    val startsAt: Instant,
    val endsAt: Instant,
    val status: AvailabilityStatus,
    val note: String? = null,
    val eventId: String? = null,
) {
    init {
        requireNonBlankIdentifier(id, "Availability")
        requireNonBlankIdentifier(userId, "User")
        requireNonBlankIdentifier(teamId, "Team")
        require(endsAt > startsAt) { "Availability end must be after its start" }
    }

    /**
     * Matches an explicit event ID, or checks temporal intersection for a general declaration.
     * Touching endpoints are not overlap. The declaration status and user are not interpreted,
     * so true does not mean full coverage, availability, or eligibility for assignment.
     *
     * @param event Occurrence whose team and interval are compared.
     * @return True for the declared event in the same team, or a general declaration with a positive intersection.
     */
    fun overlaps(event: Event): Boolean =
        teamId == event.teamId && if (eventId != null) eventId == event.id
        else startsAt < event.endsAt && event.startsAt < endsAt
}
