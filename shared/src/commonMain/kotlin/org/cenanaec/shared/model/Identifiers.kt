package org.cenanaec.shared.model

import kotlin.jvm.JvmInline

/**
 * Type-safe identity for a user profile, distinct from the other entity ID types.
 * Values are opaque: readable fake IDs and backend UUID strings are both supported.
 * Construction preserves spelling and whitespace; it does not normalize or generate IDs.
 *
 * @throws IllegalArgumentException if value is empty or contains only whitespace.
 *
 * @property value The non-blank raw identifier used for equality and repository lookup.
 */
@JvmInline
value class UserId(val value: String) {
    init {
        require(value.isNotBlank()) { "User ID must not be blank" }
    }
}

/**
 * Type-safe identity for a team, distinct from the other entity ID types.
 * Values are opaque: readable fake IDs and backend UUID strings are both supported.
 * Construction preserves spelling and whitespace; it does not normalize or generate IDs.
 *
 * @throws IllegalArgumentException if value is empty or contains only whitespace.
 *
 * @property value The non-blank raw identifier used for equality and repository lookup.
 */
@JvmInline
value class TeamId(val value: String) {
    init {
        require(value.isNotBlank()) { "Team ID must not be blank" }
    }
}

/**
 * Type-safe identity for a event, distinct from the other entity ID types.
 * Values are opaque: readable fake IDs and backend UUID strings are both supported.
 * Construction preserves spelling and whitespace; it does not normalize or generate IDs.
 *
 * @throws IllegalArgumentException if value is empty or contains only whitespace.
 *
 * @property value The non-blank raw identifier used for equality and repository lookup.
 */
@JvmInline
value class EventId(val value: String) {
    init {
        require(value.isNotBlank()) { "Event ID must not be blank" }
    }
}

/**
 * Type-safe identity for a availability declaration, distinct from the other entity ID types.
 * Values are opaque: readable fake IDs and backend UUID strings are both supported.
 * Construction preserves spelling and whitespace; it does not normalize or generate IDs.
 *
 * @throws IllegalArgumentException if value is empty or contains only whitespace.
 *
 * @property value The non-blank raw identifier used for equality and repository lookup.
 */
@JvmInline
value class AvailabilityId(val value: String) {
    init {
        require(value.isNotBlank()) { "Availability ID must not be blank" }
    }
}

/**
 * Type-safe identity for a scheduling position, distinct from the other entity ID types.
 * Values are opaque: readable fake IDs and backend UUID strings are both supported.
 * Construction preserves spelling and whitespace; it does not normalize or generate IDs.
 *
 * @throws IllegalArgumentException if value is empty or contains only whitespace.
 *
 * @property value The non-blank raw identifier used for equality and repository lookup.
 */
@JvmInline
value class PositionId(val value: String) {
    init {
        require(value.isNotBlank()) { "Position ID must not be blank" }
    }
}

/**
 * Type-safe identity for a assignment slot, distinct from the other entity ID types.
 * Values are opaque: readable fake IDs and backend UUID strings are both supported.
 * Construction preserves spelling and whitespace; it does not normalize or generate IDs.
 *
 * @throws IllegalArgumentException if value is empty or contains only whitespace.
 *
 * @property value The non-blank raw identifier used for equality and repository lookup.
 */
@JvmInline
value class AssignmentId(val value: String) {
    init {
        require(value.isNotBlank()) { "Assignment ID must not be blank" }
    }
}
