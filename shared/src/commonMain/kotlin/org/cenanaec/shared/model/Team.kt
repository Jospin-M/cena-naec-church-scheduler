package org.cenanaec.shared.model

data class Team(
    val id: TeamId,
    val name: String,
    val description: String? = null,
) {
    init {
        require(name.isNotBlank()) { "Team name must not be blank" }
    }
}

enum class TeamRole {
    MEMBER,
    LEADER,
}

/** A user can lead one team and participate as a member in another. */
data class TeamMembership(
    val userId: UserId,
    val teamId: TeamId,
    val role: TeamRole = TeamRole.MEMBER,
)
