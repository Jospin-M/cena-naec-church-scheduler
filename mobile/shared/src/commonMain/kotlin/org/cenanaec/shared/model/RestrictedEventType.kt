package org.cenanaec.shared.model

/** Event types reserved for leaders of specific teams. */
enum class RestrictedEventType(val title: String, private val teamId: String) {
    PRACTICE("Practice", "worship"),
    THURSDAY_OF_TRANSFORMATION("Thursday of Transformation", "pastoral"),
    ;

    /**
     * Checks the member's stored role in the event's team.
     * @param eventTeamId Stable ID of the event's team.
     * @param role Observed team role, or null when there is no membership.
     * @return Whether the member can assign this event type.
     */
    fun isAllowed(eventTeamId: String, role: TeamRole?): Boolean =
        eventTeamId == teamId && role == TeamRole.LEADER

    companion object {
        /**
         * Resolves a reserved event title regardless of case or surrounding whitespace.
         * @param title Event title to check.
         * @return The matching restricted type, or null for an ordinary event.
         */
        fun forTitle(title: String): RestrictedEventType? {
            val trimmed = title.trim()
            return entries.firstOrNull { it.title.equals(trimmed, ignoreCase = true) }
        }
    }
}
