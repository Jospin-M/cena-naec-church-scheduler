package org.cenanaec.shared.repository.local

import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.cenanaec.shared.model.*
import org.cenanaec.shared.repository.*
import org.cenanaec.shared.repository.RepositoryError.*
import org.cenanaec.shared.repository.RepositoryResult.Success

@OptIn(ExperimentalCoroutinesApi::class)
class InMemoryRepositoriesTest {
    private val seed = DemoRepositoryData.create()
    private val member = seed.users.last()
    private val leader = seed.users.first()
    private val team = seed.teams.single()
    private val event = seed.events.first()
    private val position = seed.positions.single()
    private val slot = seed.assignments.first()
    private fun repositories() = InMemoryRepositories(seed)
    private fun <T> RepositoryResult<T>.value(): T = assertIs<Success<T>>(this).value
    private fun failure(error: RepositoryError) = RepositoryResult.Failure(error)

    @Test
    fun demoDataIsRepeatableAndRepositoryInstancesAreIsolated() = runTest {
        assertEquals(seed, DemoRepositoryData.create())
        val first = repositories()
        val second = repositories()
        first.users.saveUser(member.copy(displayName = "Changed"))
        assertEquals(member, second.users.getUser(member.id).value())
        assertEquals("Changed", first.users.getUser(member.id).value().displayName)
    }

    @Test
    fun seedCollectionsAreCopiedAndInvalidReferencesOrDuplicateIdsAreRejected() = runTest {
        val users = seed.users.toMutableList()
        val repositories = InMemoryRepositories(seed.copy(users = users))
        users.clear()
        assertEquals(member, repositories.users.getUser(member.id).value())
        assertFailsWith<IllegalArgumentException> { InMemoryRepositories(seed.copy(users = seed.users + member)) }
        assertFailsWith<IllegalArgumentException> { InMemoryRepositories(seed.copy(teams = emptyList())) }
        assertFailsWith<IllegalArgumentException> { InMemoryRepositories(seed.copy(memberships = emptyList())) }
    }

    @Test
    fun missingUserObservationRecoversWhenTheProfileIsCreatedAndUpdated() = runTest {
        val repositories = InMemoryRepositories()
        val results = mutableListOf<RepositoryResult<User>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repositories.users.observeUser(member.id).collect { results.add(it) }
        }
        assertEquals<List<RepositoryResult<User>>>(listOf(failure(NOT_FOUND)), results)
        repositories.users.saveUser(member)
        repositories.users.saveUser(member.copy(displayName = "Updated"))
        assertEquals(listOf(failure(NOT_FOUND), Success(member), Success(member.copy(displayName = "Updated"))), results)
    }

    @Test
    fun teamRosterIsSortedUniqueAndMembershipRoleUpdatesReplaceTheSameKey() = runTest {
        val repositories = repositories()
        val results = mutableListOf<RepositoryResult<List<TeamMembership>>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repositories.teams.observeMembers(team.id).collect { results.add(it) }
        }
        val initial = results.last().value()
        assertEquals(initial.sortedBy { it.userId.value }, initial)
        val updated = TeamMembership(member.id, team.id, TeamRole.LEADER)
        assertEquals(updated, repositories.teams.saveMembership(updated).value())
        assertEquals(2, results.last().value().size)
        assertEquals(updated, results.last().value().single { it.userId == member.id })
        assertEquals(TeamRole.MEMBER, initial.single { it.userId == member.id }.role)
        assertEquals(listOf(team), repositories.teams.observeTeams(member.id).first().value())
    }

    @Test
    fun emptyQueriesAreDistinctFromMissingParentsAndInvalidMemberships() = runTest {
        val repositories = InMemoryRepositories()
        assertEquals(failure(NOT_FOUND), repositories.teams.observeTeams(member.id).first())
        assertEquals(failure(NOT_FOUND), repositories.events.observeEvents(team.id).first())
        assertEquals(failure(NOT_FOUND), repositories.assignments.observeAssignments(event.id).first())
        repositories.users.saveUser(member)
        repositories.teams.saveTeam(team)
        assertEquals(emptyList(), repositories.teams.observeMembers(team.id).first().value())
        assertEquals(emptyList(), repositories.events.observeEvents(team.id).first().value())
        assertEquals(emptyList(), repositories.positions.observePositions(team.id).first().value())
        assertEquals(emptyList(), repositories.assignments.observeAssignmentsForUser(member.id).first().value())
        assertEquals(failure(INVALID_REFERENCE), repositories.availability.observeAvailability(team.id, member.id).first())
        repositories.teams.saveMembership(TeamMembership(member.id, team.id))
        assertEquals(emptyList(), repositories.availability.observeAvailability(team.id, member.id).first().value())
    }

    @Test
    fun invalidWritesDoNotChangeStateOrEmitSuccessSnapshots() = runTest {
        val repositories = repositories()
        val results = mutableListOf<RepositoryResult<List<Event>>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repositories.events.observeEvents(team.id).collect { results.add(it) }
        }
        assertEquals(failure(INVALID_REFERENCE), repositories.events.saveEvent(event.copy(teamId = TeamId("missing"))))
        assertEquals(failure(INVALID_REFERENCE), repositories.positions.savePosition(position.copy(teamId = TeamId("missing"))))
        assertEquals(failure(INVALID_REFERENCE), repositories.teams.saveMembership(TeamMembership(UserId("missing"), team.id)))
        assertEquals(1, results.size)
        assertEquals(event, repositories.events.getEvent(event.id).value())
    }

    @Test
    fun ownershipCannotBeChangedForEventsPositionsOrAvailability() = runTest {
        val repositories = repositories()
        val other = team.copy(id = TeamId("welcome"))
        repositories.teams.saveTeam(other)
        repositories.teams.saveMembership(TeamMembership(member.id, other.id))
        assertEquals(failure(CONFLICT), repositories.events.saveEvent(event.copy(teamId = other.id)))
        assertEquals(failure(CONFLICT), repositories.positions.savePosition(position.copy(teamId = other.id)))
        assertEquals(failure(CONFLICT), repositories.availability.saveAvailability(seed.availability.single().copy(teamId = other.id)))
        assertEquals(failure(CONFLICT), repositories.availability.saveAvailability(seed.availability.single().copy(userId = leader.id)))
    }

    @Test
    fun eventPublicationIsIdempotentAndUpdatesCurrentObservers() = runTest {
        val repositories = repositories()
        val draft = seed.events.last()
        val results = mutableListOf<RepositoryResult<List<Event>>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repositories.events.observeEvents(team.id).collect { results.add(it) }
        }
        val published = repositories.events.publishEvent(draft.id).value()
        assertEquals(EventStatus.PUBLISHED, published.status)
        assertEquals(published, results.last().value().single { it.id == draft.id })
        assertEquals(published, repositories.events.publishEvent(draft.id).value())
        assertEquals(2, results.size)
    }

    @Test
    fun dependentRecordsPreventDeletionUntilExplicitlyRemoved() = runTest {
        val repositories = repositories()
        assertEquals(failure(CONFLICT), repositories.events.removeEvent(event.id))
        assertEquals(failure(CONFLICT), repositories.positions.removePosition(position.id))
        assertEquals(failure(CONFLICT), repositories.teams.removeMembership(team.id, member.id))
        seed.assignments.forEach { repositories.assignments.removeAssignment(it.id).value() }
        assertEquals(failure(CONFLICT), repositories.teams.removeMembership(team.id, member.id))
        repositories.availability.removeAvailability(seed.availability.single().id).value()
        assertEquals(Unit, repositories.teams.removeMembership(team.id, member.id).value())
        assertEquals(Unit, repositories.positions.removePosition(position.id).value())
        assertEquals(Unit, repositories.events.removeEvent(event.id).value())
        assertEquals(failure(NOT_FOUND), repositories.events.getEvent(event.id))
        assertEquals(failure(NOT_FOUND), repositories.events.removeEvent(event.id))
        assertEquals(failure(NOT_FOUND), repositories.positions.removePosition(position.id))
        assertEquals(failure(NOT_FOUND), repositories.assignments.removeAssignment(slot.id))
        assertEquals(failure(NOT_FOUND), repositories.availability.removeAvailability(seed.availability.single().id))
        assertEquals(failure(NOT_FOUND), repositories.teams.removeMembership(team.id, member.id))
    }

    @Test
    fun overlappingAvailabilityIsRetainedAndEmittedInIdentifierOrder() = runTest {
        val repositories = repositories()
        val second = seed.availability.single().copy(id = AvailabilityId("a-first"), status = AvailabilityStatus.UNAVAILABLE)
        repositories.availability.saveAvailability(second).value()
        val records = repositories.availability.observeAvailability(team.id, member.id).first().value()
        assertEquals(listOf(second, seed.availability.single()), records)
        assertTrue(records.all { it.overlaps(event) })
    }

    @Test
    fun assignmentReferencesAndResponsesAreValidatedBeforeStorage() = runTest {
        val repositories = repositories()
        val fresh = slot.copy(id = AssignmentId("new"))
        assertEquals(failure(INVALID_INPUT), repositories.assignments.saveAssignment(fresh.copy(response = AssignmentResponse.ACCEPTED)))
        assertEquals(failure(INVALID_REFERENCE), repositories.assignments.saveAssignment(fresh.copy(userId = UserId("missing"))))
        assertEquals(failure(INVALID_REFERENCE), repositories.assignments.saveAssignment(fresh.copy(eventId = EventId("missing"))))
        assertEquals(failure(INVALID_INPUT), repositories.assignments.respond(slot.id, member.id, AssignmentResponse.PENDING))
        assertEquals(failure(CONFLICT), repositories.assignments.respond(slot.id, leader.id, AssignmentResponse.ACCEPTED))
        assertEquals(failure(NOT_FOUND), repositories.assignments.respond(AssignmentId("missing"), member.id, AssignmentResponse.ACCEPTED))
        assertEquals(failure(INVALID_INPUT), repositories.assignments.saveAssignment(slot.copy(response = AssignmentResponse.ACCEPTED)))
        assertEquals(slot, repositories.assignments.observeAssignmentsForUser(member.id).first().value().single())
    }

    @Test
    fun assignmentsCannotMoveSlotsOrReferenceAnotherTeamsPosition() = runTest {
        val repositories = repositories()
        val other = Team(TeamId("other"), "Other")
        repositories.teams.saveTeam(other)
        val otherPosition = position.copy(id = PositionId("other-position"), teamId = other.id)
        repositories.positions.savePosition(otherPosition)
        assertEquals(failure(INVALID_REFERENCE), repositories.assignments.saveAssignment(slot.copy(positionId = otherPosition.id)))
        assertEquals(failure(CONFLICT), repositories.assignments.saveAssignment(slot.copy(eventId = seed.events.last().id)))
        assertEquals(failure(CONFLICT), repositories.assignments.respond(seed.assignments.last().id, member.id, AssignmentResponse.ACCEPTED))
    }

    @Test
    fun reassignmentResetsResponsesAndUpdatesBothEventAndUserQueries() = runTest {
        val repositories = repositories()
        val accepted = repositories.assignments.respond(slot.id, member.id, AssignmentResponse.ACCEPTED).value()
        assertEquals(accepted, repositories.assignments.respond(slot.id, member.id, AssignmentResponse.ACCEPTED).value())
        val results = mutableListOf<RepositoryResult<List<Assignment>>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repositories.assignments.observeAssignments(event.id).collect { results.add(it) }
        }
        val reassigned = repositories.assignments.saveAssignment(accepted.copy(userId = leader.id)).value()
        assertEquals(AssignmentResponse.PENDING, reassigned.response)
        assertEquals(emptyList(), repositories.assignments.observeAssignmentsForUser(member.id).first().value())
        assertEquals(listOf(reassigned), repositories.assignments.observeAssignmentsForUser(leader.id).first().value())
        assertEquals(reassigned, results.last().value().single { it.id == slot.id })
        assertEquals(AssignmentResponse.ACCEPTED, results.first().value().single { it.id == slot.id }.response)
        assertEquals(failure(CONFLICT), repositories.assignments.respond(slot.id, member.id, AssignmentResponse.DECLINED))
        repositories.assignments.respond(slot.id, leader.id, AssignmentResponse.DECLINED).value()
        assertEquals(AssignmentResponse.PENDING, repositories.assignments.saveAssignment(reassigned).value().response)
    }

    @Test
    fun simulatedOutageRejectsWritesAndObserversRecoverWithoutResubscribing() = runTest {
        val repositories = repositories()
        val results = mutableListOf<RepositoryResult<User>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repositories.users.observeUser(member.id).collect { results.add(it) }
        }
        repositories.setUnavailable(true)
        assertEquals(failure(UNAVAILABLE), repositories.users.getUser(member.id))
        assertEquals(failure(UNAVAILABLE), repositories.users.saveUser(member.copy(displayName = "Not stored")))
        assertEquals(failure(UNAVAILABLE), results.last())
        repositories.setUnavailable(false)
        assertEquals(listOf(Success(member), failure(UNAVAILABLE), Success(member)), results)
    }

    @Test
    fun concurrentReassignAndResponseOperationsNeverStoreTheOldMembersResponseOnANewAssignee() = runTest {
        val repositories = repositories()
        repeat(20) {
            repositories.assignments.saveAssignment(slot).value()
            coroutineScope {
                launch(Dispatchers.Default) { repositories.assignments.respond(slot.id, member.id, AssignmentResponse.ACCEPTED) }
                launch(Dispatchers.Default) { repositories.assignments.saveAssignment(slot.copy(userId = leader.id)) }
            }
            val stored = repositories.assignments.observeAssignmentsForUser(leader.id).first().value().single()
            assertEquals(AssignmentResponse.PENDING, stored.response)
        }
    }

    @Test
    fun cancellingACollectorStopsUpdatesAndCollectorExceptionsPropagate() = runTest {
        val repositories = repositories()
        val results = mutableListOf<RepositoryResult<User>>()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repositories.users.observeUser(member.id).collect { results.add(it) }
        }
        job.cancelAndJoin()
        repositories.users.saveUser(member.copy(displayName = "Changed"))
        assertEquals(1, results.size)
        val expected = IllegalStateException("Collector failed")
        assertSame(expected, assertFailsWith<IllegalStateException> {
            repositories.users.observeUser(member.id).collect { throw expected }
        })
    }

    @Test
    fun anAlreadyCancelledWriterCannotMutateTheStore() = runTest {
        val repositories = repositories()
        val writer = launch(UnconfinedTestDispatcher(testScheduler)) {
            currentCoroutineContext().cancel()
            assertFailsWith<CancellationException> {
                repositories.users.saveUser(member.copy(displayName = "Not stored"))
            }
        }
        writer.join()
        assertEquals(member, repositories.users.getUser(member.id).value())
    }

    @Test
    fun queriesAndDeletionDependenciesAreScopedToTheRequestedTeam() = runTest {
        val repositories = repositories()
        val other = Team(TeamId("a-welcome"), "Welcome")
        repositories.teams.saveTeam(other).value()
        repositories.teams.saveMembership(TeamMembership(leader.id, other.id)).value()
        val otherEvent = event.copy(id = EventId("a-event"), teamId = other.id)
        repositories.events.saveEvent(otherEvent).value()
        val otherPosition = position.copy(id = PositionId("a-position"), teamId = other.id)
        repositories.positions.savePosition(otherPosition).value()
        val otherSlot = slot.copy(id = AssignmentId("a-slot"), eventId = otherEvent.id, positionId = otherPosition.id, userId = leader.id)
        repositories.assignments.saveAssignment(otherSlot).value()
        assertEquals(listOf(other, team), repositories.teams.observeTeams(leader.id).first().value())
        assertEquals(listOf(otherEvent), repositories.events.observeEvents(other.id).first().value())
        assertEquals(listOf(otherPosition), repositories.positions.observePositions(other.id).first().value())
        assertEquals(listOf(otherSlot), repositories.assignments.observeAssignmentsForUser(leader.id).first().value())
        assertEquals(Unit, repositories.teams.removeMembership(team.id, leader.id).value())
        assertEquals(listOf(other), repositories.teams.observeTeams(leader.id).first().value())
    }
}
