package org.cenanaec.shared.di

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.cenanaec.shared.model.AssignmentResponse
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.model.User
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.shared.repository.UserRepository
import org.cenanaec.shared.repository.local.DemoRepositoryData
import org.cenanaec.shared.repository.local.InMemoryRepositories

/** Integration tests for session bindings, replaceable interfaces, and fresh screen lifetimes. */
@OptIn(ExperimentalCoroutinesApi::class)
class ClientDependenciesTest {
    /**
     * Obtains every holder through the graph and advances controlled scheduling.
     * All must observe the same seeded records through their correctly scoped bindings.
     */
    @Test
    fun allStateHolderFactoriesUseTheSessionBindings() = runTest {
        val graph = ClientDependencies.demo()
        val profile = graph.profile("member-1", backgroundScope)
        val teams = graph.teams("member-1", backgroundScope)
        val roster = graph.roster("worship", backgroundScope)
        val events = graph.events("worship", backgroundScope)
        val positions = graph.positions("worship", backgroundScope)
        val availability = graph.availability("worship", "member-1", backgroundScope)
        val slots = graph.assignments("service-1", backgroundScope)
        val mine = graph.myAssignments("member-1", backgroundScope)
        runCurrent()
        assertEquals("member-1", profile.state.value.data!!.id)
        assertEquals("worship", teams.state.value.data!!.single().id)
        assertEquals(TeamRole.MEMBER, roster.state.value.data!!.single { it.userId == "member-1" }.role)
        assertEquals(2, events.state.value.data!!.size)
        assertEquals("vocalist", positions.state.value.data!!.single().id)
        assertEquals("availability-1", availability.state.value.data!!.single().id)
        assertEquals(2, slots.state.value.data!!.size)
        assertEquals("assignment-1", mine.state.value.data!!.single().id)
    }

    /**
     * Responds through a member holder created by the graph and observes an event holder.
     * Factory calls must not construct separate assignment stores for each screen.
     */
    @Test
    fun writesAreSharedAcrossIndependentlyCreatedHolders() = runTest {
        val graph = ClientDependencies.demo()
        val mine = graph.myAssignments("member-1", backgroundScope)
        val event = graph.assignments("service-1", backgroundScope)
        runCurrent()
        mine.respond("assignment-1", AssignmentResponse.ACCEPTED)!!.join()
        runCurrent()
        assertEquals(AssignmentResponse.ACCEPTED, event.state.value.data!!.single { it.id == "assignment-1" }.response)
    }

    /**
     * Reuses the graph after closing one screen holder. Repository changes must continue
     * reaching the second holder, and factory calls must never return a disposed instance.
     */
    @Test
    fun holdersHaveIndependentLifetimesOverTheSameRepositories() = runTest {
        val graph = ClientDependencies.demo()
        val first = graph.profile("member-1", backgroundScope)
        val second = graph.profile("member-1", backgroundScope)
        assertNotSame(first, second)
        runCurrent()
        val original = first.state.value.data!!
        first.close()
        second.save(original.copy(displayName = "Changed"))!!.join()
        runCurrent()
        assertEquals(original, first.state.value.data)
        assertEquals("Changed", second.state.value.data!!.displayName)
        assertNull(first.save(original))
    }

    /**
     * Constructs two demo sessions and edits one. Graph factories must allocate isolated
     * stores, with no global singleton or previously selected user leaking between sessions.
     */
    @Test
    fun separateGraphsDoNotShareMutableSessionData() = runTest {
        val first = ClientDependencies.demo()
        val second = ClientDependencies.demo()
        val member = DemoRepositoryData.create().users.last()
        first.users.saveUser(member.copy(displayName = "Changed"))
        assertEquals(RepositoryResult.Success(member), second.users.getUser(member.id))
        assertNotSame(first.users, second.users)
    }

    /**
     * Replaces only the profile interface through constructor injection. A factory-created
     * holder must use that supplied binding while other repository references stay intact.
     */
    @Test
    fun repositoryBindingsCanBeReplacedWithoutChangingHolderCode() = runTest {
        val repositories = InMemoryRepositories(DemoRepositoryData.create())
        var saved = false
        val replacement = object : UserRepository by repositories.users {
            /**
             * Records invocation and delegates storage to the fixture repository.
             *
             * @param user Profile snapshot supplied by the state holder.
             * @return The fixture repository result, with its normal validation semantics.
             */
            override suspend fun saveUser(user: User): RepositoryResult<User> {
                saved = true
                return repositories.users.saveUser(user)
            }
        }
        val graph = ClientDependencies(
            replacement, repositories.teams, repositories.events,
            repositories.availability, repositories.positions, repositories.assignments,
        )
        assertSame(replacement, graph.users)
        assertSame(repositories.events, graph.events)
        val holder = graph.profile("member-1", backgroundScope)
        runCurrent()
        holder.save(holder.state.value.data!!.copy(displayName = "Injected"))!!.join()
        assertEquals(true, saved)
    }

    /**
     * Uses the unseeded factory and invalid screen keys. Empty graphs must remain empty,
     * and blank factory bindings must fail before allocating observing screen holders.
     */
    @Test
    fun localFactoryIsEmptyAndHolderFactoriesRejectBlankKeys() = runTest {
        val graph = ClientDependencies.local()
        val missing = graph.profile("member-1", backgroundScope)
        runCurrent()
        assertNull(missing.state.value.data)
        assertFailsWith<IllegalArgumentException> { graph.profile(" ", backgroundScope) }
        assertFailsWith<IllegalArgumentException> { graph.teams("", backgroundScope) }
        assertFailsWith<IllegalArgumentException> { graph.roster("", backgroundScope) }
        assertFailsWith<IllegalArgumentException> { graph.events("", backgroundScope) }
        assertFailsWith<IllegalArgumentException> { graph.positions("", backgroundScope) }
        assertFailsWith<IllegalArgumentException> { graph.availability("", "member-1", backgroundScope) }
        assertFailsWith<IllegalArgumentException> { graph.availability("worship", "", backgroundScope) }
        assertFailsWith<IllegalArgumentException> { graph.assignments("", backgroundScope) }
        assertFailsWith<IllegalArgumentException> { graph.myAssignments("", backgroundScope) }
    }
}
