package org.cenanaec.shared.state

import kotlin.test.*
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.Team
import org.cenanaec.shared.model.TeamMembership
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.model.User
import org.cenanaec.shared.repository.local.LocalRepositoryData

/** Checks team scoping and live profile and membership updates. */
@OptIn(ExperimentalCoroutinesApi::class)
class TeamRosterStateHolderTest {
    /** Only active-team profiles appear, and profile and role changes update existing rows. */
    @Test
    fun rosterTracksProfilesAndRolesInTheSelectedTeam() = runTest {
        val first = User("first", "Original Name")
        val second = User("second", "Other Team")
        val graph = ClientDependencies.local(LocalRepositoryData(
            users = listOf(first, second),
            teams = listOf(Team("a", "A"), Team("b", "B")),
            memberships = listOf(TeamMembership(first.id, "a"), TeamMembership(second.id, "b", TeamRole.LEADER)),
        ))
        val holder = TeamRosterStateHolder(graph, "a", backgroundScope)
        runCurrent()
        assertEquals(listOf(RosterPerson(first, TeamRole.MEMBER)), holder.state.value.data)
        val renamed = first.copy(displayName = "Updated Name")
        graph.users.saveUser(renamed)
        graph.teams.saveMembership(TeamMembership(first.id, "a", TeamRole.LEADER))
        runCurrent()
        assertEquals(listOf(RosterPerson(renamed, TeamRole.LEADER)), holder.state.value.data)
        graph.teams.removeMembership("a", first.id)
        runCurrent()
        assertEquals(emptyList(), holder.state.value.data)
        holder.close()
    }
}
