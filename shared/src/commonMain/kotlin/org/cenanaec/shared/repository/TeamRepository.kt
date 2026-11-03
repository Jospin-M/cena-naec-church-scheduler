package org.cenanaec.shared.repository

import kotlinx.coroutines.flow.Flow
import org.cenanaec.shared.model.Team
import org.cenanaec.shared.model.TeamId
import org.cenanaec.shared.model.TeamMembership
import org.cenanaec.shared.model.UserId

/** Team and roster contracts. See docs/repository-contracts.md for observation and failure semantics. */
interface TeamRepository {
    /** Teams in which the user has a membership. */
    fun observeTeams(userId: UserId): Flow<RepositoryResult<List<Team>>>

    fun observeMembers(teamId: TeamId): Flow<RepositoryResult<List<TeamMembership>>>

    suspend fun getTeam(id: TeamId): RepositoryResult<Team>

    suspend fun saveTeam(team: Team): RepositoryResult<Team>

    /** Creates or replaces the membership identified by (teamId, userId), including its role. */
    suspend fun saveMembership(membership: TeamMembership): RepositoryResult<TeamMembership>

    /** Returns CONFLICT when assignments or availability still reference this membership. */
    suspend fun removeMembership(teamId: TeamId, userId: UserId): RepositoryResult<Unit>
}
