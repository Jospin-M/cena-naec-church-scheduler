package org.cenanaec.shared.repository.remote

import io.ktor.http.HttpMethod
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.*
import org.cenanaec.shared.model.*
import org.cenanaec.shared.repository.*

/** Team roster record shared between the team and profile adapters. */
internal data class RemoteMember(val membership: TeamMembership, val user: User)

/** The Phase 4 directory API exposes teams, memberships, display names, and positions. */
internal class RemoteDirectory(private val http: SchedulingHttp) : TeamRepository, UserRepository, PositionRepository {
    /**
     * Observes roster display profiles and roles from the same team endpoint.
     * @param teamId Team whose roster is requested.
     * @return Roster snapshots refreshed after writes in the session.
     */
    fun observeRoster(teamId: String) = http.observe { roster(teamId) }

    /** @return All teams visible to the local API. */
    suspend fun allTeams(): RepositoryResult<List<Team>> =
        http.request(HttpMethod.Get, listOf("teams")) { it.rows().map(JsonObject::team) }

    /**
     * @param teamId Team to inspect.
     * @return Its roster and display names or a repository failure.
     */
    suspend fun roster(teamId: String): RepositoryResult<List<RemoteMember>> =
        http.request(HttpMethod.Get, listOf("teams", teamId, "members")) {
            it.rows().map { row ->
                val id = row.text("memberId")
                RemoteMember(TeamMembership(id, teamId, TeamRole.valueOf(row.text("role"))), User(id, row.text("name")))
            }.sortedBy { member -> member.user.id }
        }

    /**
     * @param userId Member to look up.
     * @return Team snapshots filtered to the member's memberships.
     */
    override fun observeTeams(userId: String) = http.observe {
        val teams = allTeams()
        if (http.secured || teams is RepositoryResult.Failure) return@observe teams
        val memberships = mutableListOf<Team>()
        for (team in (teams as RepositoryResult.Success).value) {
            when (val roster = roster(team.id)) {
                is RepositoryResult.Failure -> return@observe roster
                is RepositoryResult.Success -> if (roster.value.any { it.user.id == userId }) memberships.add(team)
            }
        }
        RepositoryResult.Success(memberships.sortedBy(Team::id))
    }

    /**
     * @param teamId Owning team.
     * @return Live roster snapshots refreshed after session writes.
     */
    override fun observeMembers(teamId: String) = http.observe {
        roster(teamId).map { it.map(RemoteMember::membership) }
    }

    /**
     * @param id Team identifier.
     * @return The team returned by the API.
     */
    override suspend fun getTeam(id: String) =
        http.request(HttpMethod.Get, listOf("teams", id)) { it.row().team() }

    /**
     * @param team Team to create.
     * @return The persisted team or a conflict for an existing ID.
     */
    override suspend fun saveTeam(team: Team) = http.request(HttpMethod.Post, listOf("teams"), buildJsonObject {
        put("id", team.id)
        put("name", team.name)
        put("description", team.description)
    }) { it.row().team() }

    /**
     * @param id Member identifier.
     * @return The display profile derived from a server roster.
     */
    override suspend fun getUser(id: String): RepositoryResult<User> {
        if (id.isBlank()) return failure(RepositoryError.INVALID_INPUT)
        when (val teams = allTeams()) {
            is RepositoryResult.Failure -> return teams
            is RepositoryResult.Success -> for (team in teams.value) {
                when (val roster = roster(team.id)) {
                    is RepositoryResult.Failure -> return roster
                    is RepositoryResult.Success -> roster.value.firstOrNull { it.user.id == id }?.let {
                        return RepositoryResult.Success(it.user)
                    }
                }
            }
        }
        return failure(RepositoryError.NOT_FOUND)
    }

    /**
     * @param id Member identifier.
     * @return The profile read after collection and session writes.
     */
    override fun observeUser(id: String) = http.observe { getUser(id) }

    /**
     * @param user Profile write request.
     * @return A failure because Phase 4 only exposes roster display names.
     */
    override suspend fun saveUser(user: User): RepositoryResult<User> = failure(RepositoryError.INVALID_INPUT)

    /**
     * @param membership Membership to save.
     * @return The stored team role or a repository failure.
     */
    override suspend fun saveMembership(membership: TeamMembership): RepositoryResult<TeamMembership> =
        when (val profile = getUser(membership.userId)) {
            is RepositoryResult.Failure -> profile
            is RepositoryResult.Success -> http.request(HttpMethod.Put,
                listOf("teams", membership.teamId, "members", membership.userId), buildJsonObject {
                    put("name", profile.value.displayName)
                    put("role", membership.role.name)
                }) { membership }
        }

    /**
     * Checks the currently observed role before sending the replacement to the roster endpoint.
     * @param expected Editor's baseline role.
     * @param updated Replacement membership with the same identity.
     * @return The saved role or a conflict when the observed baseline changed.
     */
    override suspend fun changeMembershipRole(expected: TeamMembership, updated: TeamMembership): RepositoryResult<TeamMembership> {
        if (expected.teamId != updated.teamId || expected.userId != updated.userId) {
            return failure(RepositoryError.INVALID_INPUT)
        }
        return when (val current = roster(expected.teamId)) {
            is RepositoryResult.Failure -> current
            is RepositoryResult.Success -> {
                val member = current.value.firstOrNull { it.user.id == expected.userId }
                    ?: return failure(RepositoryError.NOT_FOUND)
                if (member.membership != expected) return failure(RepositoryError.CONFLICT)
                http.request(HttpMethod.Put, listOf("teams", updated.teamId, "members", updated.userId),
                    buildJsonObject {
                        put("name", member.user.displayName)
                        put("role", updated.role.name)
                    }) { updated }
            }
        }
    }

    /**
     * @param teamId Owning team.
     * @param userId Member to remove.
     * @return Unsupported operation for Phase 4.
     */
    override suspend fun removeMembership(teamId: String, userId: String): RepositoryResult<Unit> =
        failure(RepositoryError.INVALID_INPUT)

    /**
     * @param teamId Team being inspected.
     * @return An empty list because the API has no invitation allowlist.
     */
    override fun observeAllowedEmails(teamId: String) = flowOf(RepositoryResult.Success(emptyList<String>()))

    /**
     * @param teamId Owning team.
     * @param email Address to allow.
     * @return Unsupported operation for Phase 4.
     */
    override suspend fun allowEmail(teamId: String, email: String): RepositoryResult<String> =
        failure(RepositoryError.INVALID_INPUT)

    /**
     * @param teamId Owning team.
     * @param email Address to remove.
     * @return Unsupported operation for Phase 4.
     */
    override suspend fun removeAllowedEmail(teamId: String, email: String): RepositoryResult<Unit> =
        failure(RepositoryError.INVALID_INPUT)

    /**
     * @param teamId Owning team.
     * @return Position snapshots ordered by ID.
     */
    override fun observePositions(teamId: String) = http.observe {
        http.request(HttpMethod.Get, listOf("teams", teamId, "positions")) {
            it.rows().map { row -> Position(row.text("id"), teamId, row.text("name")) }.sortedBy(Position::id)
        }
    }

    /**
     * @param position Position to create.
     * @return The server's saved position.
     */
    override suspend fun savePosition(position: Position) = http.request(HttpMethod.Post,
        listOf("teams", position.teamId, "positions"), buildJsonObject {
            put("id", position.id)
            put("name", position.name)
        }) {
        val row = it.row()
        Position(row.text("id"), row.text("teamId"), row.text("name"))
    }

    /**
     * @param id Position to remove.
     * @return Unsupported operation for Phase 4.
     */
    override suspend fun removePosition(id: String): RepositoryResult<Unit> = failure(RepositoryError.INVALID_INPUT)
}

/** @return A team decoded from the scheduling API. */
private fun JsonObject.team() = Team(text("id"), text("name"), optional("description"))
