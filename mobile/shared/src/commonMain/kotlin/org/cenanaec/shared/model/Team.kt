package org.cenanaec.shared.model

/**
 * A group that owns events, positions, and membership records.
 * Memberships are separate records; changing a team value does not grant roles or update storage.
 *
 * All non-null ID fields use shared non-blank String validation, including through copy.
 *
 * @throws IllegalArgumentException if an ID or name is blank, including through copy.
 *
 * @property id Stable team identity. Uses a non-blank String key.
 * @property name Non-blank display name, not required to be globally unique.
 * @property description Optional descriptive text, preserved as supplied.
 */
data class Team(
    val id: String,
    val name: String,
    val description: String? = null,
) {
    init {
        requireNonBlankIdentifier(id, "Team")
        require(name.isNotBlank()) { "Team name must not be blank" }
    }
}

/**
 * Team-scoped participation role used by membership records.
 * These values describe intended UI capabilities, not server-enforced authorization.
 */
enum class TeamRole {
    /**
     * Participation without the team-specific leadership role.
     */
    MEMBER,
    /**
     * Leadership within this membership team, without elevating roles in other teams.
     */
    LEADER,
}

/**
 * A user-to-team relationship with a role scoped to this team.
 * One user may lead one team and be a member in another. Repositories validate references
 * and uniqueness of the team/user pair; this value does not perform authorization.
 *
 * @property userId Profile participating in the team. Uses a non-blank String key.
 * @property teamId Team in which the role applies. Uses a non-blank String key.
 * @property role Membership role; defaults to MEMBER.
 * @throws IllegalArgumentException if userId or teamId is blank.
 */
data class TeamMembership(
    val userId: String,
    val teamId: String,
    val role: TeamRole = TeamRole.MEMBER,
) {
    init {
        requireNonBlankIdentifier(userId, "User")
        requireNonBlankIdentifier(teamId, "Team")
    }
}
