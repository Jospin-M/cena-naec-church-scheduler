package org.cenanaec.shared.model

/** The event type reserved for members who lead Worship. */
object PracticeEventType {
    const val TITLE = "Practice"

    /**
     * Identifies the reserved type even when a title was entered with different case or spacing.
     * @param value Event title to check.
     * @return Whether the title represents Practice.
     */
    fun matches(value: String): Boolean = value.trim().equals(TITLE, ignoreCase = true)

    /**
     * Checks eligibility against the member's stored role in the event's team.
     * @param teamId Stable ID of the event's team.
     * @param role Observed team role, or null when there is no membership.
     * @return Whether the role can save an event as Practice.
     */
    fun isAllowed(teamId: String, role: TeamRole?): Boolean = teamId == "worship" && role == TeamRole.LEADER
}
