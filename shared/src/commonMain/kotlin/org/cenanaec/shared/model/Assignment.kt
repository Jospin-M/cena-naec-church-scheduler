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
 * @throws IllegalArgumentException if userId is null and response is not PENDING.
 *
 * @property id Stable slot identity.
 * @property eventId Event containing the slot.
 * @property positionId Scheduling responsibility for the slot.
 * @property userId Current assignee, or null for an unfilled slot.
 * @property response Current member response; defaults to PENDING.
 */
data class Assignment(
    val id: AssignmentId,
    val eventId: EventId,
    val positionId: PositionId,
    val userId: UserId? = null,
    val response: AssignmentResponse = AssignmentResponse.PENDING,
) {
    init {
        require(userId != null || response == AssignmentResponse.PENDING) {
            "An unfilled assignment cannot have a member response"
        }
    }

    /**
     * Creates a new assignment request without mutating or saving this value.
     * Any previous acceptance/decline is discarded, even when requesting the same user again.
     *
     * @param userId New assignee, or null to clear the slot.
     * @return A copy with the supplied assignee and PENDING response.
     */
    fun assignTo(userId: UserId?): Assignment = copy(userId = userId, response = AssignmentResponse.PENDING)
}
