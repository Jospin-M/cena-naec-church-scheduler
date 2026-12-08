package org.cenanaec.shared.repository.local

import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.cenanaec.shared.model.*
import org.cenanaec.shared.repository.*
import org.cenanaec.shared.repository.RepositoryError.*
import org.cenanaec.shared.repository.RepositoryResult.Success

/**
 * Behavioral tests for cross-repository consistency, observation, recovery, and cancellation.
 *
 * Fixtures use deterministic IDs and timestamps. Assertions specify observable outcomes
 * rather than relying on external services or production credentials.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class InMemoryRepositoriesTest {

    /** Normalizes approved addresses without creating memberships, and revokes only that team's approval. */
    @Test
    fun teamEmailAllowlistIsSeparateFromMembership() = runTest {
        val repositories = repositories()
        val members = repositories.teams.observeMembers(team.id).first()
        assertEquals(failure(INVALID_INPUT), repositories.teams.allowEmail(team.id, "invalid-address"))
        assertEquals(failure(CONFLICT), repositories.teams.allowEmail(team.id, " ALEX@example.com "))
        assertEquals(Success("new@example.com"), repositories.teams.allowEmail(team.id, " New@Example.COM "))
        assertEquals(failure(CONFLICT), repositories.teams.allowEmail(team.id, "new@example.com"))
        assertEquals(Success(listOf("new@example.com")), repositories.teams.observeAllowedEmails(team.id).first())
        assertEquals(members, repositories.teams.observeMembers(team.id).first())
        assertEquals(Success(Unit), repositories.teams.removeAllowedEmail(team.id, "NEW@example.com"))
        assertEquals(Success(emptyList<String>()), repositories.teams.observeAllowedEmails(team.id).first())
    }

    /**
     * Passes blank plain-string keys through every repository read/observe/write path
     * that accepts IDs directly. These inputs must produce INVALID_INPUT, leave stored
     * records unchanged, and never be mistaken for a missing non-blank record.
     */
    @Test
    fun blankStringArgumentsAreRejectedWithoutChangingStoredData() = runTest {
        val repositories = repositories()
        val operations: List<suspend () -> RepositoryResult<*>> = listOf(
            { repositories.users.getUser("") },
            { repositories.teams.getTeam(" ") },
            { repositories.events.getEvent("\t") },
            { repositories.users.observeUser("").first() },
            { repositories.teams.observeTeams("").first() },
            { repositories.teams.observeMembers("").first() },
            { repositories.events.observeEvents("").first() },
            { repositories.positions.observePositions("").first() },
            { repositories.availability.observeAvailability("", member.id).first() },
            { repositories.availability.observeAvailability(team.id, "").first() },
            { repositories.assignments.observeAssignments("").first() },
            { repositories.assignments.observeAssignmentsForUser("").first() },
            { repositories.teams.removeMembership("", member.id) },
            { repositories.teams.removeMembership(team.id, "") },
            { repositories.events.publishEvent("") },
            { repositories.events.removeEvent("") },
            { repositories.positions.removePosition("") },
            { repositories.availability.removeAvailability("") },
            { repositories.assignments.removeAssignment("") },
            { repositories.assignments.respond("", member.id, AssignmentResponse.ACCEPTED) },
            { repositories.assignments.respond(slot.id, "", AssignmentResponse.ACCEPTED) },
        )
        for (operation in operations) assertEquals(failure(INVALID_INPUT), operation())
        assertEquals(member, repositories.users.getUser(member.id).value())
        assertEquals(event, repositories.events.getEvent(event.id).value())
        assertEquals(slot, repositories.assignments.observeAssignmentsForUser(member.id).first().value().single())
    }

    private val seed = DemoRepositoryData.create()
    private val member = seed.users.last()
    private val leader = seed.users.first()
    private val team = seed.teams.single()
    private val event = seed.events.first()
    private val position = seed.positions.single()
    private val slot = seed.assignments.first()
    /**
     * Builds an isolated in-memory bundle from this test fixture's deterministic seed.
     * Each call creates independent state so writes do not leak across stores or test cases.
     *
     * @return A fresh repository bundle ready for the scenario.
     */
    private fun repositories() = InMemoryRepositories(seed) { seed.events.minOf(Event::startsAt) }
    /**
     * Asserts a repository operation succeeded and unwraps its domain value.
     * The assertion fails immediately if the operation returned an expected failure.
     *
     * @param T Successful result type expected by the test.
     * @return The successful value used in subsequent assertions.
     */
    private fun <T> RepositoryResult<T>.value(): T = assertIs<Success<T>>(this).value
    /**
     * Creates an expected failure value for assertions without invoking repository code.
     *
     * @param error Category expected from the operation under test.
     * @return A Failure containing the requested category.
     */
    private fun failure(error: RepositoryError) = RepositoryResult.Failure(error)

    /**
     * Compares independently generated seed data, then changes one store. Another store created from the same seed must retain its original profile.
     */
    @Test
    fun demoDataIsRepeatableAndRepositoryInstancesAreIsolated() = runTest {
        assertEquals(seed, DemoRepositoryData.create())
        val first = repositories()
        val second = repositories()
        first.users.saveUser(member.copy(displayName = "Changed"))
        assertEquals(member, second.users.getUser(member.id).value())
        assertEquals("Changed", first.users.getUser(member.id).value().displayName)
    }

    /**
     * Mutates a caller-owned seed list after construction and tests malformed seed graphs. Stores must own their indexes and reject duplicate IDs and dangling relationships.
     */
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

    /**
     * Collects a missing profile with eager controlled scheduling, then creates and updates it. The existing subscription must progress from NOT_FOUND to current successful snapshots.
     */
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

    /**
     * Observes the roster while changing one membership role. Ordering and uniqueness must hold, and an earlier emitted list must remain unchanged.
     */
    @Test
    fun teamRosterIsSortedUniqueAndMembershipRoleUpdatesReplaceTheSameKey() = runTest {
        val repositories = repositories()
        val results = mutableListOf<RepositoryResult<List<TeamMembership>>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repositories.teams.observeMembers(team.id).collect { results.add(it) }
        }
        val initial = results.last().value()
        assertEquals(initial.sortedBy { it.userId }, initial)
        val updated = TeamMembership(member.id, team.id, TeamRole.LEADER)
        assertEquals(updated, repositories.teams.saveMembership(updated).value())
        assertEquals(2, results.last().value().size)
        assertEquals(updated, results.last().value().single { it.userId == member.id })
        assertEquals(TeamRole.MEMBER, initial.single { it.userId == member.id }.role)
        assertEquals(listOf(team), repositories.teams.observeTeams(member.id).first().value())
    }

    /**
     * Exercises missing parents, valid empty collections, and unavailable membership scope. Results must distinguish NOT_FOUND, empty success, and INVALID_REFERENCE.
     */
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

    /**
     * Attempts several writes with missing references while collecting events. Rejected writes must leave records intact and produce no changed successful event snapshot.
     */
    @Test
    fun invalidWritesDoNotChangeStateOrEmitSuccessSnapshots() = runTest {
        val repositories = repositories()
        val results = mutableListOf<RepositoryResult<List<Event>>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            repositories.events.observeEvents(team.id).collect { results.add(it) }
        }
        assertEquals(failure(INVALID_REFERENCE), repositories.events.saveEvent(event.copy(teamId = "missing")))
        assertEquals(failure(INVALID_REFERENCE), repositories.positions.savePosition(position.copy(teamId = "missing")))
        assertEquals(failure(INVALID_REFERENCE), repositories.teams.saveMembership(TeamMembership("missing", team.id)))
        assertEquals(1, results.size)
        assertEquals(event, repositories.events.getEvent(event.id).value())
    }

    /**
     * Creates a second valid team and attempts to move existing owned records. Ownership or declaration-user changes must fail with CONFLICT even when destination references exist.
     */
    @Test
    fun ownershipCannotBeChangedForEventsPositionsOrAvailability() = runTest {
        val repositories = repositories()
        val other = team.copy(id = "welcome")
        repositories.teams.saveTeam(other)
        repositories.teams.saveMembership(TeamMembership(member.id, other.id))
        assertEquals(failure(CONFLICT), repositories.events.saveEvent(event.copy(teamId = other.id)))
        assertEquals(failure(CONFLICT), repositories.positions.savePosition(position.copy(teamId = other.id)))
        assertEquals(failure(CONFLICT), repositories.availability.saveAvailability(seed.availability.single().copy(teamId = other.id)))
        assertEquals(failure(CONFLICT), repositories.availability.saveAvailability(seed.availability.single().copy(userId = leader.id)))
    }

    /**
     * Publishes an observed draft twice. The first publication must reach observers and the second equal write must not introduce a duplicate snapshot.
     */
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

    /** Stale editors cannot overwrite publication changes or recreate an event after deletion. */
    @Test
    fun eventUpdateRequiresCurrentExistingSnapshot() = runTest {
        val repositories = repositories()
        val draft = seed.events.last()
        val published = repositories.events.publishEvent(draft.id).value()
        assertEquals(failure(CONFLICT), repositories.events.updateEvent(draft, draft.copy(title = "Stale edit")))
        val edited = published.copy(title = "Updated event")
        assertEquals(edited, repositories.events.updateEvent(published, edited).value())
        assertEquals(edited, repositories.events.getEvent(draft.id).value())
        repositories.events.removeEvent(draft.id).value()
        assertEquals(failure(NOT_FOUND), repositories.events.updateEvent(edited, edited.copy(title = "Removed")))
    }

    /** Invalid selections roll back the event and all slot changes. Reassignment resets only its own response. */
    @Test
    fun savesEventAndSelectionsAtomically() = runTest {
        val repositories = repositories()
        val accepted = repositories.assignments.respond(slot.id, member.id, AssignmentResponse.ACCEPTED).value()
        val edited = event.copy(title = "Rehearsal")
        val replace = EventAssignmentSelection(position.id, slot.id, member.id, leader.id)
        val invalid = EventAssignmentSelection("missing", null, null, member.id)
        assertEquals(failure(INVALID_REFERENCE), repositories.events.saveEventWithAssignments(event, edited, listOf(replace, invalid)))
        assertEquals(event, repositories.events.getEvent(event.id).value())
        assertEquals(accepted, repositories.assignments.observeAssignments(event.id).first().value().first { it.id == slot.id })

        assertEquals(edited, repositories.events.saveEventWithAssignments(event, edited, listOf(replace)).value())
        val slots = repositories.assignments.observeAssignments(event.id).first().value()
        assertEquals(accepted.assignTo(leader.id), slots.first { it.id == slot.id })
        assertEquals(seed.assignments.last(), slots.last())
        val stale = replace.copy(userId = null)
        assertEquals(failure(CONFLICT), repositories.events.saveEventWithAssignments(edited, edited, listOf(stale)))
    }

    /** Only the editing leader's own selection is confirmed, and changing assignees resets it. */
    @Test
    fun leaderSelfAssignmentConfirmsOnlyTheirOwnSlot() = runTest {
        val repositories = repositories()
        val toLeader = EventAssignmentSelection(position.id, slot.id, member.id, leader.id)
        repositories.events.saveEventWithAssignments(event, event, listOf(toLeader), leader.id).value()
        val confirmed = repositories.assignments.observeAssignments(event.id).first().value().first { it.id == slot.id }
        assertEquals(AssignmentResponse.ACCEPTED, confirmed.response)
        assertTrue(confirmed.selfConfirmed)
        assertEquals(failure(CONFLICT), repositories.assignments.respond(slot.id, leader.id, AssignmentResponse.DECLINED))

        val toMember = toLeader.copy(previousUserId = leader.id, userId = member.id)
        repositories.events.saveEventWithAssignments(event, event, listOf(toMember), leader.id).value()
        val pending = repositories.assignments.observeAssignments(event.id).first().value().first { it.id == slot.id }
        assertEquals(AssignmentResponse.PENDING, pending.response)
        assertFalse(pending.selfConfirmed)
    }

    /**
     * Keeps position and membership deletion guarded, and verifies repeated deletion reports NOT_FOUND.
     */
    @Test
    fun dependentRecordsPreventDeletionUntilExplicitlyRemoved() = runTest {
        val repositories = repositories()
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

    /** Deleting an upcoming event removes its slots and event-specific declarations only. */
    @Test
    fun upcomingEventDeletionRemovesDependentRecords() = runTest {
        val declaration = seed.availability.single()
        val eventChoice = declaration.copy(id = "event-choice", eventId = event.id)
        val repositories = InMemoryRepositories(seed.copy(availability = listOf(declaration, eventChoice))) { event.startsAt }
        repositories.events.removeEvent(event.id).value()
        assertEquals(failure(NOT_FOUND), repositories.events.getEvent(event.id))
        assertEquals(failure(NOT_FOUND), repositories.assignments.removeAssignment(slot.id))
        assertEquals(listOf(declaration), repositories.availability.observeAvailability(team.id, declaration.userId).first().value())
    }

    /**
     * Stores conflicting declarations covering the same event interval. Both records must remain present in deterministic raw-ID order without an invented scheduling priority.
     */
    @Test
    fun overlappingAvailabilityIsRetainedAndEmittedInIdentifierOrder() = runTest {
        val repositories = repositories()
        val second = seed.availability.single().copy(id = "a-first", status = AvailabilityStatus.UNAVAILABLE)
        repositories.availability.saveAvailability(second).value()
        val records = repositories.availability.observeAvailability(team.id, member.id).first().value()
        assertEquals(listOf(second, seed.availability.single()), records)
        assertTrue(records.all { it.overlaps(event) })
    }

    /**
     * Attempts invalid slot creation, direct response writes, wrong-member responses, and missing IDs. Each rejection must preserve the original member assignment.
     */
    @Test
    fun assignmentReferencesAndResponsesAreValidatedBeforeStorage() = runTest {
        val repositories = repositories()
        val fresh = slot.copy(id = "new")
        assertEquals(failure(INVALID_INPUT), repositories.assignments.saveAssignment(fresh.copy(response = AssignmentResponse.ACCEPTED)))
        assertEquals(failure(INVALID_REFERENCE), repositories.assignments.saveAssignment(fresh.copy(userId = "missing")))
        assertEquals(failure(INVALID_REFERENCE), repositories.assignments.saveAssignment(fresh.copy(eventId = "missing")))
        assertEquals(failure(INVALID_INPUT), repositories.assignments.respond(slot.id, member.id, AssignmentResponse.PENDING))
        assertEquals(failure(CONFLICT), repositories.assignments.respond(slot.id, leader.id, AssignmentResponse.ACCEPTED))
        assertEquals(failure(NOT_FOUND), repositories.assignments.respond("missing", member.id, AssignmentResponse.ACCEPTED))
        assertEquals(failure(INVALID_INPUT), repositories.assignments.saveAssignment(slot.copy(response = AssignmentResponse.ACCEPTED)))
        assertEquals(slot, repositories.assignments.observeAssignmentsForUser(member.id).first().value().single())
    }

    /**
     * Creates another team and position, then attempts cross-team and event-changing writes. Invalid references, immutable slot ownership, and unfilled-response conflicts must be enforced.
     */
    @Test
    fun assignmentsCannotMoveSlotsOrReferenceAnotherTeamsPosition() = runTest {
        val repositories = repositories()
        val other = Team("other", "Other")
        repositories.teams.saveTeam(other)
        val otherPosition = position.copy(id = "other-position", teamId = other.id)
        repositories.positions.savePosition(otherPosition)
        assertEquals(failure(INVALID_REFERENCE), repositories.assignments.saveAssignment(slot.copy(positionId = otherPosition.id)))
        assertEquals(failure(CONFLICT), repositories.assignments.saveAssignment(slot.copy(eventId = seed.events.last().id)))
        assertEquals(failure(CONFLICT), repositories.assignments.respond(seed.assignments.last().id, member.id, AssignmentResponse.ACCEPTED))
    }

    /**
     * Accepts a slot, reallocates it, and checks event/user query results and earlier snapshots. Previous acceptance must not follow the new member, and stale responses must conflict.
     */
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

    /**
     * Toggles the store outage flag around reads and a write. Observers must report UNAVAILABLE, reject mutation, then recover the unchanged data on the same subscription.
     */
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

    /**
     * Races reassignment against the old member response on real worker dispatchers. Repeated attempts must always leave the new assignee pending regardless of lock acquisition order.
     */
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

    /**
     * Cancels an active observer before a later write and separately throws from a collector. No cancelled observer update or relabeling of downstream exceptions is allowed.
     */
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

    /**
     * Cancels a coroutine before it calls save and then reads from an active caller. The cancelled operation must throw cancellation and leave the stored profile unchanged.
     */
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

    /**
     * Adds a second team with member-owned records and checks scoped sorted queries. Dependencies in that second team must not block removing an unrelated first-team membership.
     */
    @Test
    fun queriesAndDeletionDependenciesAreScopedToTheRequestedTeam() = runTest {
        val repositories = repositories()
        val other = Team("a-welcome", "Welcome")
        repositories.teams.saveTeam(other).value()
        repositories.teams.saveMembership(TeamMembership(leader.id, other.id)).value()
        val otherEvent = event.copy(id = "a-event", teamId = other.id)
        repositories.events.saveEvent(otherEvent).value()
        val otherPosition = position.copy(id = "a-position", teamId = other.id)
        repositories.positions.savePosition(otherPosition).value()
        val otherSlot = slot.copy(id = "a-slot", eventId = otherEvent.id, positionId = otherPosition.id, userId = leader.id)
        repositories.assignments.saveAssignment(otherSlot).value()
        assertEquals(listOf(other, team), repositories.teams.observeTeams(leader.id).first().value())
        assertEquals(listOf(otherEvent), repositories.events.observeEvents(other.id).first().value())
        assertEquals(listOf(otherPosition), repositories.positions.observePositions(other.id).first().value())
        assertEquals(listOf(otherSlot), repositories.assignments.observeAssignmentsForUser(leader.id).first().value())
        assertEquals(Unit, repositories.teams.removeMembership(team.id, leader.id).value())
        assertEquals(listOf(other), repositories.teams.observeTeams(leader.id).first().value())
    }
}
