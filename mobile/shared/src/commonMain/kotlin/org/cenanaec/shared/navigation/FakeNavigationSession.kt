package org.cenanaec.shared.navigation

import org.cenanaec.shared.model.Event
import org.cenanaec.shared.model.EventStatus
import org.cenanaec.shared.model.TeamRole

/**
 * Explicit fake user/team context for local navigation, separate from authentication and storage.
 * Leadership applies only to [teamId]; callers replace this snapshot when switching user or team.
 * This client policy does not grant server authorization or modify repository memberships.
 *
 * @property userId Nonblank fictional profile identity.
 * @property teamId Nonblank active team identity.
 * @property role Role within the active team; defaults to the least privileged member role.
 * @throws IllegalArgumentException When either identity is blank.
 */
data class FakeNavigationSession(val userId: String, val teamId: String, val role: TeamRole = TeamRole.MEMBER) {
    init {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        require(teamId.isNotBlank()) { "Team ID must not be blank" }
    }

    /**
     * Checks event visibility against the current team and publication state without changing data.
     * @param event Candidate event from the caller's repository snapshot.
     * @return True for published events in this team, or any event in this team when the role is leader.
     */
    fun canView(event: Event): Boolean = event.teamId == teamId &&
        (event.status == EventStatus.PUBLISHED || role == TeamRole.LEADER)

    /**
     * Checks team-scoped management capability without trusting tab visibility as permission.
     * @param targetTeamId Team owning the requested action; defaults to the active team.
     * @return True only for a leader acting within the active team.
     */
    fun canManage(targetTeamId: String = teamId): Boolean = role == TeamRole.LEADER && targetTeamId == teamId

    /**
     * Checks whether the event's lifecycle and team allow the editor to open.
     * @param event Current event snapshot from the details screen.
     * @return True for leaders of the owning team when the event is a draft or published.
     */
    fun canEdit(event: Event): Boolean = event.status != EventStatus.CANCELLED && canManage(event.teamId)
}
