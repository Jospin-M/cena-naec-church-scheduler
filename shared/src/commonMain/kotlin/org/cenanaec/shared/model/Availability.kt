package org.cenanaec.shared.model

import kotlin.time.Instant

enum class AvailabilityStatus {
    AVAILABLE,
    UNAVAILABLE,
}

/**
 * An explicit availability declaration for one user and team in [startsAt, endsAt).
 * Missing records imply no declaration, rather than availability or unavailability.
 * Instants use the same time basis as [Event]; forms resolve local times before construction.
 */
data class Availability(
    val id: AvailabilityId,
    val userId: UserId,
    val teamId: TeamId,
    val startsAt: Instant,
    val endsAt: Instant,
    val status: AvailabilityStatus,
    val note: String? = null,
) {
    init {
        require(endsAt > startsAt) { "Availability end must be after its start" }
    }

    /** Tests temporal overlap in the same team, without interpreting [status]. */
    fun overlaps(event: Event): Boolean =
        teamId == event.teamId && startsAt < event.endsAt && event.startsAt < endsAt
}
