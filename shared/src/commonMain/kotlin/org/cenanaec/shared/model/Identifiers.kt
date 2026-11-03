package org.cenanaec.shared.model

import kotlin.jvm.JvmInline

/** Opaque identifiers work with both deterministic fake data and future backend IDs. */
@JvmInline
value class UserId(val value: String) {
    init {
        require(value.isNotBlank()) { "User ID must not be blank" }
    }
}

@JvmInline
value class TeamId(val value: String) {
    init {
        require(value.isNotBlank()) { "Team ID must not be blank" }
    }
}

@JvmInline
value class EventId(val value: String) {
    init {
        require(value.isNotBlank()) { "Event ID must not be blank" }
    }
}

@JvmInline
value class AvailabilityId(val value: String) {
    init {
        require(value.isNotBlank()) { "Availability ID must not be blank" }
    }
}

@JvmInline
value class PositionId(val value: String) {
    init {
        require(value.isNotBlank()) { "Position ID must not be blank" }
    }
}

@JvmInline
value class AssignmentId(val value: String) {
    init {
        require(value.isNotBlank()) { "Assignment ID must not be blank" }
    }
}
