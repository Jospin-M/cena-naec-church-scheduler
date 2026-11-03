package org.cenanaec.shared.model

enum class AssignmentResponse {
    PENDING,
    ACCEPTED,
    DECLINED,
}

/**
 * One position slot within an event. A null [userId] denotes an unfilled slot.
 * Repositories validate that the event and position belong to the same team and
 * that an assigned user is a member of that team.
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

    /** Starts a new request, clearing the previous assignee's response, even when assigning the same user. */
    fun assignTo(userId: UserId?): Assignment = copy(userId = userId, response = AssignmentResponse.PENDING)
}
