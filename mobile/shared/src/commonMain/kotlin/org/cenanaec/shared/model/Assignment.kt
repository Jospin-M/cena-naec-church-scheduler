package org.cenanaec.shared.model

/**
 * Response to the current assignment request.
 * A response belongs to the current assignee and must be reset when a new request is made.
 */
enum class AssignmentResponse {
    /**
     * No acceptance or decline is recorded for the current request; also used by unfilled slots.
     */
    PENDING,
    /**
     * The current assignee has accepted this request.
     */
    ACCEPTED,
    /**
     * The current assignee has declined this request.
     */
    DECLINED,
}

/**
 * One position slot within an event, optionally allocated to a member.
 * An unfilled slot cannot carry a member response. Repositories check event/position team
 * consistency and membership; they also store updates and enforce current-assignee checks.
 *
 * All non-null ID fields use shared non-blank String validation, including through copy.
 *
 * @throws IllegalArgumentException for a blank ID or a response on an unfilled slot.
 *
 * @property id Stable slot identity. Uses a non-blank String key.
 * @property eventId Event containing the slot. Non-null values are non-blank Strings.
 * @property positionId Scheduling responsibility for the slot. Non-null values are non-blank Strings.
 * @property userId Current assignee, or null for an unfilled slot. Non-null values are non-blank Strings.
 * @property response Current member response; defaults to PENDING.
 * @property selfConfirmed Whether a leader accepted this slot by assigning it to themselves.
 */
data class Assignment(
    val id: String,
    val eventId: String,
    val positionId: String,
    val userId: String? = null,
    val response: AssignmentResponse = AssignmentResponse.PENDING,
    val selfConfirmed: Boolean = false,
) {
    init {
        requireNonBlankIdentifier(id, "Assignment")
        requireNonBlankIdentifier(eventId, "Event")
        requireNonBlankIdentifier(positionId, "Position")
        userId?.let { requireNonBlankIdentifier(it, "User") }
        require(userId != null || response == AssignmentResponse.PENDING) {
            "An unfilled assignment cannot have a member response"
        }
        require(!selfConfirmed || response == AssignmentResponse.ACCEPTED) {
            "A self-confirmed assignment must be accepted"
        }
    }

    /**
     * Creates a new assignment request without mutating or saving this value.
     * Any previous acceptance/decline is discarded, even when requesting the same user again.
     *
     * @param userId New assignee, or null to clear the slot.
     * @return A copy with the supplied assignee and PENDING response.
     * @throws IllegalArgumentException if userId is non-null but blank.
     */
    fun assignTo(userId: String?): Assignment =
        copy(userId = userId, response = AssignmentResponse.PENDING, selfConfirmed = false)
}
