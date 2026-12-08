package org.cenanaec.shared.state

import kotlin.test.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.test.*
import org.cenanaec.shared.model.*
import org.cenanaec.shared.repository.*
import org.cenanaec.shared.repository.RepositoryResult.Success
import org.cenanaec.shared.repository.local.DemoRepositoryData
import org.cenanaec.shared.repository.local.InMemoryRepositories

/**
 * Behavioral tests for shared UI observation, mutation, retry, and lifecycle behavior.
 *
 * Fixtures use deterministic IDs and timestamps. Assertions specify observable outcomes
 * rather than relying on external services or production credentials.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StateHolderTest {
    private val seed = DemoRepositoryData.create()
    private val member = seed.users.last()
    private val team = seed.teams.single()
    private val event = seed.events.first()
    /**
     * Creates an expected failure value for assertions without invoking repository code.
     *
     * @param error Category expected from the operation under test.
     * @return A Failure containing the requested category.
     */
    private fun failure(error: RepositoryError) = RepositoryResult.Failure(error)

    /**
     * Minimal concrete holder exposing the reusable observation/mutation engine to tests.
     *
     * @param T Non-null observed fixture type.
     * @param scope Controlled parent lifecycle scope.
     * @param source Factory returning the scenario's observation stream.
     */
    private class TestHolder<T : Any>(scope: CoroutineScope, source: () -> Flow<RepositoryResult<T>>) :
        RepositoryStateHolder<T>(scope, source) {
        /**
         * Exposes the protected mutation runner to state-machine tests.
         * It intentionally adds no feature-specific scope guard.
         *
         * @param operation Controlled suspending result producer used by the test.
         * @return The accepted job, or null if the test holder is busy or disposed.
         */
        fun submit(operation: suspend () -> RepositoryResult<*>) = mutate(operation)
    }

    /**
     * Starts a profile holder on a controlled scheduler and saves through it. Initial loading must become observed content, while mutation success is separately acknowledged.
     */
    @Test
    fun profileStartsLoadingThenReceivesUpdatesFromTheRepository() = runTest {
        val repositories = InMemoryRepositories(seed)
        val holder = ProfileStateHolder(member.id, repositories.users, backgroundScope)
        assertTrue(holder.state.value.isLoading)
        assertNull(holder.state.value.data)
        runCurrent()
        assertEquals(member, holder.state.value.data)
        assertFalse(holder.state.value.isLoading)
        val updated = member.copy(displayName = "Updated")
        holder.save(updated)!!.join()
        runCurrent()
        assertEquals(updated, holder.state.value.data)
        assertEquals(MutationState.Succeeded, holder.mutation.value)
        holder.clearMutation()
        assertEquals(MutationState.Idle, holder.mutation.value)
    }

    /**
     * Observes an existing team without events. Its holder must expose an empty list with neither loading nor error after the initial result.
     */
    @Test
    fun emptyListsAreSuccessfulContentRatherThanLoadingOrMissingData() = runTest {
        val repositories = InMemoryRepositories(seed.copy(events = emptyList(), assignments = emptyList()))
        val holder = EventsStateHolder(team.id, repositories.events, backgroundScope)
        runCurrent()
        assertEquals(emptyList(), holder.state.value.data)
        assertFalse(holder.state.value.isLoading)
        assertNull(holder.state.value.error)
    }

    /**
     * Introduces a repository outage after successful profile observation. The holder must retain data, expose the expected error, and clear it on recovery without a refresh.
     */
    @Test
    fun failedReadsKeepPreviousDataAndRecoverOnTheSameSubscription() = runTest {
        val repositories = InMemoryRepositories(seed)
        val holder = ProfileStateHolder(member.id, repositories.users, backgroundScope)
        runCurrent()
        repositories.setUnavailable(true)
        runCurrent()
        assertEquals(member, holder.state.value.data)
        assertEquals(UiError.Repository(RepositoryError.UNAVAILABLE), holder.state.value.error)
        assertFalse(holder.state.value.isLoading)
        repositories.setUnavailable(false)
        runCurrent()
        assertEquals(UiState(member, isLoading = false), holder.state.value)
    }

    /**
     * Observes an absent profile and later creates it. Null initial data with NOT_FOUND must transition to successful content on the same read subscription.
     */
    @Test
    fun initialMissingDataIsAnErrorAndCanRecoverWhenCreated() = runTest {
        val repositories = InMemoryRepositories()
        val holder = ProfileStateHolder(member.id, repositories.users, backgroundScope)
        runCurrent()
        assertNull(holder.state.value.data)
        assertEquals(UiError.Repository(RepositoryError.NOT_FOUND), holder.state.value.error)
        repositories.users.saveUser(member)
        runCurrent()
        assertEquals(member, holder.state.value.data)
        assertNull(holder.state.value.error)
    }

    /**
     * Counts active observation subscriptions under controlled scheduling. Refresh must retain content while loading, replace rather than duplicate the collector, and close must release it.
     */
    @Test
    fun refreshCancelsTheOldSubscriptionAndRetainsDataWhileLoading() = runTest {
        val stream = MutableStateFlow<RepositoryResult<User>>(Success(member))
        var active = 0
        var started = 0
        val holder = TestHolder(backgroundScope) {
            flow {
                started++
                active++
                try { emitAll(stream) } finally { active-- }
            }
        }
        runCurrent()
        assertEquals(1, active)
        assertTrue(holder.refresh())
        assertEquals(member, holder.state.value.data)
        assertTrue(holder.state.value.isLoading)
        runCurrent()
        assertEquals(1, active)
        assertEquals(2, started)
        holder.close()
        runCurrent()
        assertEquals(0, active)
    }

    /**
     * Makes the first observation throw and the retried one succeed. The holder must expose Unexpected without cancelling its parent and clear the error after retry.
     */
    @Test
    fun unexpectedReadFailuresCanBeRetriedWithoutCrashingTheParentScope() = runTest {
        var attempts = 0
        val holder = TestHolder(backgroundScope) {
            flow {
                if (attempts++ == 0) error("Broken read")
                emit(Success(member))
            }
        }
        runCurrent()
        assertEquals(UiError.Unexpected, holder.state.value.error)
        assertTrue(backgroundScope.isActive)
        holder.refresh()
        runCurrent()
        assertEquals(UiState(member, isLoading = false), holder.state.value)
    }

    /**
     * Provides an empty completing flow. A holder must stop loading and report Unexpected when no initial result can ever arrive.
     */
    @Test
    fun aReadThatCompletesWithoutASnapshotDoesNotLoadForever() = runTest {
        val holder = TestHolder<User>(backgroundScope) { emptyFlow() }
        runCurrent()
        assertEquals(UiError.Unexpected, holder.state.value.error)
        assertFalse(holder.state.value.isLoading)
    }

    /**
     * Suspends a mutation behind a controlled gate and attempts another submission and dismissal. Only one write may run; its failure must preserve content and permit a later successful action.
     */
    @Test
    fun duplicateWritesAreRejectedWhileOneIsRunningAndFailuresDoNotEraseData() = runTest {
        val holder = TestHolder(backgroundScope) { flowOf(Success(member)) }
        runCurrent()
        val release = CompletableDeferred<Unit>()
        var writes = 0
        val job = holder.submit {
            writes++
            release.await()
            failure(RepositoryError.CONFLICT)
        }!!
        runCurrent()
        assertEquals(MutationState.Running, holder.mutation.value)
        assertNull(holder.submit { writes++; Success(Unit) })
        holder.clearMutation()
        assertEquals(MutationState.Running, holder.mutation.value)
        release.complete(Unit)
        job.join()
        assertEquals(1, writes)
        assertEquals(MutationState.Failed(UiError.Repository(RepositoryError.CONFLICT)), holder.mutation.value)
        assertEquals(member, holder.state.value.data)
        holder.submit { Success(Unit) }!!.join()
        assertEquals(MutationState.Succeeded, holder.mutation.value)
    }

    /**
     * Cancels a running mutation waiting indefinitely. The holder must return to Idle without a failure indicator and accept a subsequent write.
     */
    @Test
    fun cancellationIsNotDisplayedAsFailureAndAllowsAnotherWrite() = runTest {
        val holder = TestHolder(backgroundScope) { flowOf(Success(member)) }
        val started = CompletableDeferred<Unit>()
        val write = holder.submit { started.complete(Unit); awaitCancellation() }!!
        started.await()
        write.cancelAndJoin()
        assertEquals(MutationState.Idle, holder.mutation.value)
        holder.submit { Success(Unit) }!!.join()
        assertEquals(MutationState.Succeeded, holder.mutation.value)
    }

    /**
     * Cancels an accepted job before scheduler execution. The repository callback must not run, completion must release the busy gate, and a later write must succeed.
     */
    @Test
    fun aWriteCancelledBeforeStartingDoesNotLeaveTheHolderBusy() = runTest {
        val holder = TestHolder(backgroundScope) { flowOf(Success(member)) }
        var called = false
        val job = holder.submit { called = true; Success(Unit) }!!
        job.cancelAndJoin()
        assertFalse(called)
        assertEquals(MutationState.Idle, holder.mutation.value)
        holder.submit { Success(Unit) }!!.join()
        assertEquals(MutationState.Succeeded, holder.mutation.value)
    }

    /**
     * Throws from a mutation and then changes the observed stream. Mutation status must show Unexpected while live observation continues supplying fresh profile data.
     */
    @Test
    fun unexpectedWriteFailuresBecomeMutationErrorsAndDoNotKillObservation() = runTest {
        val stream = MutableStateFlow<RepositoryResult<User>>(Success(member))
        val holder = TestHolder(backgroundScope) { stream }
        runCurrent()
        holder.submit { error("Broken write") }!!.join()
        assertEquals(MutationState.Failed(UiError.Unexpected), holder.mutation.value)
        val updated = member.copy(displayName = "Still observing")
        stream.value = Success(updated)
        runCurrent()
        assertEquals(updated, holder.state.value.data)
    }

    /**
     * Closes a holder twice with active read/write work. Child work must stop, the parent must remain active, later actions must be rejected, and later repository changes must not replace retained content.
     */
    @Test
    fun closeCancelsReadsAndWritesWithoutCancellingTheParent() = runTest {
        val repositories = InMemoryRepositories(seed)
        val holder = TestHolder(backgroundScope) { repositories.users.observeUser(member.id) }
        runCurrent()
        var cancelled = false
        holder.submit { try { awaitCancellation() } finally { cancelled = true } }
        runCurrent()
        holder.close()
        holder.close()
        runCurrent()
        assertTrue(cancelled)
        assertTrue(backgroundScope.isActive)
        assertFalse(holder.refresh())
        assertNull(holder.submit { Success(Unit) })
        repositories.users.saveUser(member.copy(displayName = "Ignored"))
        runCurrent()
        assertEquals(member, holder.state.value.data)
    }

    /**
     * Cancels an explicitly owned parent lifecycle scope. Its holder must reject refresh/writes and stop receiving later repository updates.
     */
    @Test
    fun parentCancellationStopsTheHolder() = runTest {
        val parent = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val repositories = InMemoryRepositories(seed)
        val holder = ProfileStateHolder(member.id, repositories.users, parent)
        runCurrent()
        parent.cancel()
        runCurrent()
        assertFalse(holder.refresh())
        assertNull(holder.save(member))
        repositories.users.saveUser(member.copy(displayName = "Ignored"))
        runCurrent()
        assertEquals(member, holder.state.value.data)
    }

    /**
     * Exercises create, publication, and deletion through a team-bound holder.
     * Live state follows stored results, and deleting a past event surfaces a mutation conflict.
     */
    @Test
    fun eventsCanBeCreatedPublishedAndDeletedThroughTheirTeamHolder() = runTest {
        val repositories = InMemoryRepositories(seed) { event.endsAt }
        val holder = EventsStateHolder(team.id, repositories.events, backgroundScope)
        runCurrent()
        val created = event.copy(
            id = "new", status = EventStatus.DRAFT, startsAt = event.endsAt,
            endsAt = event.endsAt + (event.endsAt - event.startsAt),
        )
        holder.save(created)!!.join()
        runCurrent()
        holder.publish(created.id)!!.join()
        runCurrent()
        assertEquals(EventStatus.PUBLISHED, holder.state.value.data!!.single { it.id == created.id }.status)
        holder.remove(created.id)!!.join()
        runCurrent()
        assertFalse(holder.state.value.data!!.any { it.id == created.id })
        holder.remove(event.id)!!.join()
        assertEquals(MutationState.Failed(UiError.Repository(RepositoryError.CONFLICT)), holder.mutation.value)
    }

    /**
     * Observes one repository from member and event holders while responding and clearing allocation. Both must receive consistent data, and a stale member response must be rejected locally.
     */
    @Test
    fun memberResponsesUpdateBothMemberAndEventHolders() = runTest {
        val repositories = InMemoryRepositories(seed)
        val memberHolder = MyAssignmentsStateHolder(member.id, repositories.assignments, backgroundScope)
        val eventHolder = AssignmentsStateHolder(event.id, repositories.assignments, backgroundScope)
        runCurrent()
        val assignment = seed.assignments.first()
        memberHolder.respond(assignment.id, AssignmentResponse.ACCEPTED)!!.join()
        runCurrent()
        assertEquals(AssignmentResponse.ACCEPTED, memberHolder.state.value.data!!.single().response)
        assertEquals(AssignmentResponse.ACCEPTED, eventHolder.state.value.data!!.single { it.id == assignment.id }.response)
        eventHolder.save(assignment.assignTo(null))!!.join()
        runCurrent()
        assertEquals(emptyList(), memberHolder.state.value.data)
        memberHolder.respond(assignment.id, AssignmentResponse.ACCEPTED)!!.join()
        assertEquals(MutationState.Failed(UiError.Repository(RepositoryError.INVALID_INPUT)), memberHolder.mutation.value)
    }

    /**
     * Submits snapshots outside each holder identity binding. Every action must report INVALID_INPUT locally rather than writing records outside its intended scope.
     */
    @Test
    fun holdersRejectWritesOutsideTheirBoundProfileTeamUserOrEvent() = runTest {
        val repositories = InMemoryRepositories(seed)
        val profile = ProfileStateHolder(member.id, repositories.users, backgroundScope)
        profile.save(seed.users.first())!!.join()
        assertEquals(MutationState.Failed(UiError.Repository(RepositoryError.INVALID_INPUT)), profile.mutation.value)
        val positions = PositionsStateHolder(team.id, repositories.positions, backgroundScope)
        positions.save(seed.positions.single().copy(teamId = "other"))!!.join()
        assertEquals(MutationState.Failed(UiError.Repository(RepositoryError.INVALID_INPUT)), positions.mutation.value)
        val availability = AvailabilityStateHolder(team.id, member.id, repositories.availability, backgroundScope)
        availability.save(seed.availability.single().copy(userId = seed.users.first().id))!!.join()
        assertEquals(MutationState.Failed(UiError.Repository(RepositoryError.INVALID_INPUT)), availability.mutation.value)
        val assignments = AssignmentsStateHolder(event.id, repositories.assignments, backgroundScope)
        assignments.save(seed.assignments.first().copy(eventId = "other"))!!.join()
        assertEquals(MutationState.Failed(UiError.Repository(RepositoryError.INVALID_INPUT)), assignments.mutation.value)
        val events = EventsStateHolder(team.id, repositories.events, backgroundScope)
        events.save(event.copy(teamId = "other"))!!.join()
        assertEquals(MutationState.Failed(UiError.Repository(RepositoryError.INVALID_INPUT)), events.mutation.value)
        val roster = RosterStateHolder(team.id, repositories.teams, backgroundScope)
        roster.save(TeamMembership(member.id, "other"))!!.join()
        assertEquals(MutationState.Failed(UiError.Repository(RepositoryError.INVALID_INPUT)), roster.mutation.value)
    }

    /**
     * Mutates membership role, position label, and availability through their holders. Controlled scheduling must deliver stored values and a removed declaration must produce successful empty content.
     */
    @Test
    fun rosterPositionAndAvailabilityChangesReachTheirObservers() = runTest {
        val repositories = InMemoryRepositories(seed)
        val teams = TeamsStateHolder(member.id, repositories.teams, backgroundScope)
        val roster = RosterStateHolder(team.id, repositories.teams, backgroundScope)
        val positions = PositionsStateHolder(team.id, repositories.positions, backgroundScope)
        val availability = AvailabilityStateHolder(team.id, member.id, repositories.availability, backgroundScope)
        runCurrent()
        assertEquals(listOf(team), teams.state.value.data)
        roster.save(TeamMembership(member.id, team.id, TeamRole.LEADER))!!.join()
        positions.save(seed.positions.single().copy(name = "Lead vocalist"))!!.join()
        availability.save(seed.availability.single().copy(status = AvailabilityStatus.UNAVAILABLE))!!.join()
        runCurrent()
        assertEquals(TeamRole.LEADER, roster.state.value.data!!.single { it.userId == member.id }.role)
        assertEquals("Lead vocalist", positions.state.value.data!!.single().name)
        assertEquals(AvailabilityStatus.UNAVAILABLE, availability.state.value.data!!.single().status)
        availability.remove(seed.availability.single().id)!!.join()
        runCurrent()
        assertEquals(emptyList(), availability.state.value.data)
    }
}
