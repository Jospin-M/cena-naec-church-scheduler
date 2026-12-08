@file:OptIn(kotlin.uuid.ExperimentalUuidApi::class)

package org.cenanaec.shared.repository.local

import kotlin.uuid.Uuid

import kotlin.time.Instant
import org.cenanaec.shared.model.*
import org.cenanaec.shared.platform.system.SystemClientEnvironment
import org.cenanaec.shared.repository.*
import org.cenanaec.shared.repository.RepositoryError.*
import org.cenanaec.shared.repository.RepositoryResult.Success

/**
 * Six repository interfaces backed by one isolated, non-persistent store.
 * Retain one bundle per client session so cross-record checks and observations share
 * state. Separate bundles never share records. Internal writes use a coroutine mutex,
 * retain old snapshots, and honor the CHU-19 expected-failure conventions. No authentication,
 * server synchronization, disk persistence, or notification delivery is implemented.
 *
 * @throws IllegalArgumentException if seed identifiers or cross-record references are invalid.
 *
 * @param seed Snapshot graph to copy and validate; defaults to an empty store.
 * @param now Clock used to determine whether an event is still upcoming.
 */
class InMemoryRepositories(
    seed: LocalRepositoryData = LocalRepositoryData(),
    private val now: () -> Instant = SystemClientEnvironment()::now,
) {
    private val store = LocalStore(seed)

    /**
     * Toggles a simulated outage without deleting or resetting records.
     * Existing observers emit UNAVAILABLE and recover when the flag is cleared. Reads and
     * writes fail while unavailable. Cancellation propagates; toggling is serialized with writes.
     *
     * @param unavailable True to reject data operations, false to restore access.
     */
    suspend fun setUnavailable(unavailable: Boolean) = store.setUnavailable(unavailable)

    /**
     * Profile interface backed by this bundle's store; updates are visible to its other repository views.
     */
    val users: UserRepository = object : UserRepository {
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Observes the latest profile, reporting NOT_FOUND until the user exists.
         * Expected failures are emitted as values, not null profiles. A later profile creation
         * or recovery may emit success without resubscribing. Cancellation and downstream
         * collector exceptions propagate; no localized error messages are supplied here.
         *
         * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
         *
         * @param id User profile to observe.
         * @return A cancellable stream of profile snapshots or expected repository failures.
         */
        override fun observeUser(id: String) = store.observe(id) { found(users[id]) }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Reads one profile snapshot without establishing an observation.
         * A missing ID produces NOT_FOUND and a temporary storage failure produces
         * UNAVAILABLE. The suspending read is non-blocking and propagates cancellation.
         *
         * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
         *
         * @param id Stable identity of the requested profile.
         * @return The current profile, or an expected failure.
         */
        override suspend fun getUser(id: String) = store.read(id) { found(users[id]) }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Creates or replaces a profile by its existing caller-supplied ID.
         * This stores profile data only; it neither authenticates a user nor changes membership roles.
         * The operation is suspending and must not block the caller thread. Expected storage failures
         * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
         * propagates; it does not roll back a write already committed before cancellation.
         *
         * @param user Validated profile snapshot to store.
         * @return The stored profile on success, or an expected failure.
         */
        override suspend fun saveUser(user: User) = store.write { saved(user, copy(users = users + (user.id to user))) }
    }

    /**
     * Team/membership interface sharing the store used for reference checks and observations.
     */
    val teams: TeamRepository = object : TeamRepository {

        /**
         * Watches pending approvals from the same store as team memberships.
         * @param teamId Team owning the allowlist.
         * @return Sorted addresses or a typed read failure.
         */
        override fun observeAllowedEmails(teamId: String) = store.observe(teamId) {
            if (teamId !in teams) RepositoryResult.Failure(NOT_FOUND)
            else Success(allowedEmails[teamId].orEmpty().sorted())
        }

        /**
         * Validates and atomically adds a pending approval.
         * @param teamId Team owning the allowlist.
         * @param email Raw address to trim and normalize.
         * @return Normalized email or a typed failure. Duplicate approvals leave data intact.
         */
        override suspend fun allowEmail(teamId: String, email: String) = store.write(teamId) {
            val normalized = email.trim().lowercase()
            if (!Regex("""[^\s@]+@[^\s@.]+(?:\.[^\s@.]+)+""").matches(normalized)) return@write failed(INVALID_INPUT)
            if (teamId !in teams) return@write failed(NOT_FOUND)
            val current = allowedEmails[teamId].orEmpty()
            if (normalized in current || users.values.any {
                    it.email?.trim()?.lowercase() == normalized && hasMembership(teamId, it.id)
                }
            ) return@write failed(CONFLICT)
            saved(normalized, copy(allowedEmails = allowedEmails + (teamId to (current + normalized))))
        }

        /**
         * Checks the original membership and updates its role in the same store transaction.
         * @param expected Membership observed by the editor.
         * @param updated Replacement membership for the same team and user.
         * @return Stored membership or a typed failure. A removed membership is never recreated.
         */
        override suspend fun changeMembershipRole(expected: TeamMembership, updated: TeamMembership) = store.write {
            val key = expected.teamId to expected.userId
            if (updated.teamId != expected.teamId || updated.userId != expected.userId) return@write failed(INVALID_INPUT)
            val current = memberships[key] ?: return@write failed(NOT_FOUND)
            if (current != expected) return@write failed(CONFLICT)
            saved(updated, copy(memberships = memberships + (key to updated)))
        }

        /**
         * Removes a pending approval in one store write.
         * @param teamId Team owning the allowlist.
         * @param email Address to normalize and remove.
         * @return Success after removal or NOT_FOUND if absent.
         */
        override suspend fun removeAllowedEmail(teamId: String, email: String) = store.write(teamId) {
            val normalized = email.trim().lowercase()
            val current = allowedEmails[teamId].orEmpty()
            if (normalized !in current) return@write failed(NOT_FOUND)
            saved(Unit, copy(allowedEmails = allowedEmails + (teamId to (current - normalized))))
        }

        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Observes teams containing a membership for the selected user, sorted by raw team ID.
         * Each subscription receives an initial result and later changed snapshots. Missing parents
         * produce NOT_FOUND; existing parents without matches produce a successful empty list.
         * Expected failures are values and may recover on the same subscription. Collection
         * is cancellable; collector failures and cancellation are not converted to domain errors.
         *
         * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
         *
         * @param userId User whose memberships determine the returned teams.
         * @return Complete, uniquely identified team snapshots or expected failures.
         */
        override fun observeTeams(userId: String) = store.observe(userId) {
            if (userId !in users) RepositoryResult.Failure(NOT_FOUND) else Success(
                memberships.values.filter { it.userId == userId }.mapNotNull { teams[it.teamId] }.sortedBy { it.id },
            )
        }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Observes membership records for one team, sorted by raw user ID.
         * Role changes replace the existing team/user record rather than adding duplicates.
         * Each subscription receives an initial result and later changed snapshots. Missing parents
         * produce NOT_FOUND; existing parents without matches produce a successful empty list.
         * Expected failures are values and may recover on the same subscription. Collection
         * is cancellable; collector failures and cancellation are not converted to domain errors.
         *
         * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
         *
         * @param teamId Team whose membership roster is observed.
         * @return Complete membership snapshots, including successful empty rosters.
         */
        override fun observeMembers(teamId: String) = store.observe(teamId) {
            if (teamId !in teams) RepositoryResult.Failure(NOT_FOUND) else Success(
                memberships.values.filter { it.teamId == teamId }.sortedBy { it.userId },
            )
        }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Reads one team snapshot without establishing an observation.
         * A missing ID produces NOT_FOUND and a temporary storage failure produces
         * UNAVAILABLE. The suspending read is non-blocking and propagates cancellation.
         *
         * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
         *
         * @param id Stable identity of the requested team.
         * @return The current team, or an expected failure.
         */
        override suspend fun getTeam(id: String) = store.read(id) { found(teams[id]) }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Creates or replaces a team by caller-supplied ID.
         * Saving a team does not automatically add memberships or grant leadership.
         * The operation is suspending and must not block the caller thread. Expected storage failures
         * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
         * propagates; it does not roll back a write already committed before cancellation.
         *
         * @param team Team snapshot to store.
         * @return The stored team on success, or an expected failure.
         */
        override suspend fun saveTeam(team: Team) = store.write { saved(team, copy(teams = teams + (team.id to team))) }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Creates or replaces the membership keyed by its team/user pair.
         * Missing team or user references produce INVALID_REFERENCE; saving an existing pair updates its role.
         * The operation is suspending and must not block the caller thread. Expected storage failures
         * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
         * propagates; it does not roll back a write already committed before cancellation.
         *
         * @param membership Relationship and team-scoped role to store.
         * @return The stored membership, or an expected failure.
         */
        override suspend fun saveMembership(membership: TeamMembership) = store.write {
            if (membership.teamId !in teams || membership.userId !in users) return@write failed(INVALID_REFERENCE)
            saved(membership, copy(memberships = memberships + ((membership.teamId to membership.userId) to membership)))
        }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Removes an existing team/user relationship without cascading dependent records.
         * A missing relationship is NOT_FOUND. Availability or assignments for this user in
         * this team prevent removal with CONFLICT; records in other teams do not block it.
         * The operation is suspending and must not block the caller thread. Expected storage failures
         * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
         * propagates; it does not roll back a write already committed before cancellation.
         *
         * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
         *
         * @param teamId Team of the relationship being removed.
         * @param userId User participating in that relationship.
         * @return Success(Unit) after removal, or an expected failure.
         */
        override suspend fun removeMembership(teamId: String, userId: String) = store.write(teamId, userId) {
            val key = teamId to userId
            if (key !in memberships) return@write failed(NOT_FOUND)
            if (availability.values.any { it.teamId == teamId && it.userId == userId } ||
                assignments.values.any { it.userId == userId && events[it.eventId]?.teamId == teamId }
            ) return@write failed(CONFLICT)
            val updatedPositions = positions.mapValues { (_, position) ->
                if (position.teamId == teamId && position.defaultUserId == userId) {
                    position.copy(defaultUserId = null)
                } else position
            }
            saved(Unit, copy(memberships = memberships - key, positions = updatedPositions))
        }
    }

    /**
     * Event interface sharing assignment references, publication state, and team records.
     */
    val events: EventRepository = object : EventRepository {
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Observes all events in one team, sorted by raw event ID.
         * Both draft and published events are included; member visibility filtering belongs to callers.
         * Each subscription receives an initial result and later changed snapshots. Missing parents
         * produce NOT_FOUND; existing parents without matches produce a successful empty list.
         * Expected failures are values and may recover on the same subscription. Collection
         * is cancellable; collector failures and cancellation are not converted to domain errors.
         *
         * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
         *
         * @param teamId Owning team whose events are observed.
         * @return Complete event snapshots or expected repository failures.
         */
        override fun observeEvents(teamId: String) = store.observe(teamId) {
            if (teamId !in teams) RepositoryResult.Failure(NOT_FOUND) else Success(
                events.values.filter { it.teamId == teamId }.sortedBy { it.id },
            )
        }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Reads one event snapshot without establishing an observation.
         * A missing ID produces NOT_FOUND and a temporary storage failure produces
         * UNAVAILABLE. The suspending read is non-blocking and propagates cancellation.
         *
         * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
         *
         * @param id Stable identity of the requested event.
         * @return The current event, or an expected failure.
         */
        override suspend fun getEvent(id: String) = store.read(id) { found(events[id]) }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Creates or replaces an ordinary event by ID without sending notifications.
         * Restricted types require an eligible team leader identity on the editor save path.
         * The team must exist (INVALID_REFERENCE), and an existing event cannot change teams (CONFLICT).
         * The operation is suspending and must not block the caller thread. Expected storage failures
         * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
         * propagates; it does not roll back a write already committed before cancellation.
         *
         * @param event Validated occurrence snapshot, including its desired publication status.
         * @return The stored event, or an expected failure.
         */
        override suspend fun saveEvent(event: Event) = store.write {
            if (RestrictedEventType.forTitle(event.title) != null) return@write failed(FORBIDDEN)
            if (event.teamId !in teams) return@write failed(INVALID_REFERENCE)
            if (events[event.id]?.let { it.teamId != event.teamId } == true) return@write failed(CONFLICT)
            saved(event, copy(events = events + (event.id to event)))
        }

        /**
         * Updates details atomically against the editor's baseline without recreating deleted events.
         * Assignments are retained. Invalid identity, ownership, or status changes fail before writing.
         * Cancellation propagates and does not undo a committed update.
         * @param expected Original snapshot used to detect concurrent writes.
         * @param event Validated replacement for the same event and publication state.
         * @return Updated event, INVALID_INPUT for forbidden changes, NOT_FOUND for a removed
         * event, or CONFLICT when the baseline is stale.
         */
        override suspend fun updateEvent(expected: Event, event: Event) =
            saveEventWithAssignments(expected, event, emptyList())

        /**
         * Validates the event and every changed slot under the same store lock before publishing
         * one replacement snapshot. Unchanged slots retain their responses and identities.
         * Cancellation propagates without undoing a committed transaction.
         * @param expected Event baseline, or null for a new event.
         * @param event Event details to save.
         * @param selections Slot changes with their previous assignee IDs.
         * @param editorUserId Editor checked against current leadership for restricted types and self-assignment.
         * @return The stored event or a typed failure with no partial writes.
         */
        override suspend fun saveEventWithAssignments(
            expected: Event?, event: Event, selections: List<EventAssignmentSelection>, editorUserId: String?,
        ) = store.write {
            val current = events[event.id]
            if (expected == null) {
                if (current != null) return@write failed(CONFLICT)
                if (event.teamId !in teams) return@write failed(INVALID_REFERENCE)
            } else {
                if (event.id != expected.id || event.teamId != expected.teamId || event.status != expected.status) {
                    return@write failed(INVALID_INPUT)
                }
                if (current == null) return@write failed(NOT_FOUND)
                if (current != expected) return@write failed(CONFLICT)
            }
            if (selections.distinctBy { it.positionId to it.slotId }.size != selections.size) {
                return@write failed(INVALID_INPUT)
            }
            val editorRole = editorUserId?.let { memberships[event.teamId to it]?.role }
            if (RestrictedEventType.forTitle(event.title)?.isAllowed(event.teamId, editorRole) == false) {
                return@write failed(FORBIDDEN)
            }
            if (selections.isEmpty()) return@write saved(event, copy(events = events + (event.id to event)))
            val editorIsLeader = editorRole == TeamRole.LEADER
            val updated = assignments.toMutableMap()
            for (selection in selections) {
                if (positions[selection.positionId]?.teamId != event.teamId ||
                    (selection.userId != null && !hasMembership(event.teamId, selection.userId))
                ) return@write failed(INVALID_REFERENCE)
                val slotId = selection.slotId
                val selfConfirmed = editorIsLeader && selection.userId == editorUserId
                val response = if (selfConfirmed) AssignmentResponse.ACCEPTED else AssignmentResponse.PENDING
                if (slotId == null) {
                    if (selection.previousUserId != null || selection.userId == null) return@write failed(INVALID_INPUT)
                    if (updated.values.any {
                            it.eventId == event.id && it.positionId == selection.positionId
                        }
                    ) return@write failed(CONFLICT)
                    val id = Uuid.random().toString()
                    updated[id] = Assignment(id, event.id, selection.positionId, selection.userId, response, selfConfirmed)
                } else {
                    val slot = updated[slotId] ?: return@write failed(CONFLICT)
                    if (slot.eventId != event.id || slot.positionId != selection.positionId ||
                        slot.userId != selection.previousUserId
                    ) return@write failed(CONFLICT)
                    if (slot.userId != selection.userId) {
                        updated[slotId] = slot.copy(userId = selection.userId, response = response, selfConfirmed = selfConfirmed)
                    }
                }
            }
            saved(event, copy(events = events + (event.id to event), assignments = updated))
        }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Atomically marks an existing event PUBLISHED without sending notifications.
         * Missing events produce NOT_FOUND. Publishing an already published event succeeds unchanged.
         * The operation is suspending and must not block the caller thread. Expected storage failures
         * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
         * propagates; it does not roll back a write already committed before cancellation.
         *
         * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
         *
         * @param id Existing event to publish.
         * @return The published event snapshot, or an expected failure.
         */
        override suspend fun publishEvent(id: String) = changePublication(id, EventStatus.PUBLISHED)

        /**
         * Atomically returns the event to draft while retaining event details and assignments.
         * Missing events fail and repeated requests succeed. Cancellation propagates.
         * @param id Existing occurrence to unpublish.
         * @return The draft occurrence or a typed storage failure.
         */
        override suspend fun unpublishEvent(id: String) = changePublication(id, EventStatus.DRAFT)

        /**
         * Changes only the publication flag of the latest event under the store lock.
         * Missing or invalid IDs cannot create an event. Cancellation follows the store contract.
         * @param id Existing occurrence identity.
         * @param status Desired publication status.
         * @return Updated occurrence or a typed failure.
         */
        private suspend fun changePublication(id: String, status: EventStatus) = store.write(id) {
            val event = events[id] ?: return@write failed(NOT_FOUND)
            val updated = event.copy(status = status)
            saved(updated, copy(events = events + (id to updated)))
        }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Atomically removes an upcoming event, its assignments and event-specific declarations.
         * Missing events produce NOT_FOUND; events with a start before the current time produce CONFLICT.
         * The operation is suspending and must not block the caller thread. Expected storage failures
         * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
         * propagates; it does not roll back a write already committed before cancellation.
         *
         * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
         *
         * @param id Upcoming event to remove.
         * @return Success(Unit) after removal, or an expected failure.
         */
        override suspend fun removeEvent(id: String) = store.write(id) {
            val event = events[id] ?: return@write failed(NOT_FOUND)
            if (event.startsAt < now()) return@write failed(CONFLICT)
            saved(Unit, copy(
                events = events - id,
                assignments = assignments.filterValues { it.eventId != id },
                availability = availability.filterValues { it.eventId != id },
            ))
        }
    }

    /**
     * Position interface sharing event/assignment team-consistency and deletion checks.
     */
    val positions: PositionRepository = object : PositionRepository {
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Observes scheduling responsibilities owned by one team, sorted by raw position ID.
         * Each subscription receives an initial result and later changed snapshots. Missing parents
         * produce NOT_FOUND; existing parents without matches produce a successful empty list.
         * Expected failures are values and may recover on the same subscription. Collection
         * is cancellable; collector failures and cancellation are not converted to domain errors.
         *
         * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
         *
         * @param teamId Owning team whose positions are observed.
         * @return Complete position snapshots or expected repository failures.
         */
        override fun observePositions(teamId: String) = store.observe(teamId) {
            if (teamId !in teams) RepositoryResult.Failure(NOT_FOUND) else Success(
                positions.values.filter { it.teamId == teamId }.sortedBy { it.id },
            )
        }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Creates or replaces a scheduling position by ID.
         * Its team must exist (INVALID_REFERENCE); changing an existing position's owning team is CONFLICT.
         * The operation is suspending and must not block the caller thread. Expected storage failures
         * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
         * propagates; it does not roll back a write already committed before cancellation.
         *
         * @param position Responsibility snapshot to store.
         * @return The stored position, or an expected failure.
         */
        override suspend fun savePosition(position: Position) = store.write {
            if (position.teamId !in teams) return@write failed(INVALID_REFERENCE)
            if (position.defaultUserId?.let { !hasMembership(position.teamId, it) } == true) {
                return@write failed(INVALID_REFERENCE)
            }
            if (positions[position.id]?.let { it.teamId != position.teamId } == true) return@write failed(CONFLICT)
            saved(position, copy(positions = positions + (position.id to position)))
        }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Removes an existing scheduling position without cascading assignment deletions.
         * Missing positions produce NOT_FOUND; positions referenced by any slot produce CONFLICT.
         * The operation is suspending and must not block the caller thread. Expected storage failures
         * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
         * propagates; it does not roll back a write already committed before cancellation.
         *
         * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
         *
         * @param id Position to remove after dependent assignments have been removed.
         * @return Success(Unit) after removal, or an expected failure.
         */
        override suspend fun removePosition(id: String) = store.write(id) {
            if (id !in positions) return@write failed(NOT_FOUND)
            if (assignments.values.any { it.positionId == id }) return@write failed(CONFLICT)
            saved(Unit, copy(positions = positions - id))
        }
    }

    /**
     * Declaration interface sharing membership records and immutable snapshots.
     */
    val availability: AvailabilityRepository = object : AvailabilityRepository {
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Observes explicit declarations for a user within a team, sorted by declaration ID.
         * Overlapping records are preserved; no implicit availability verdict is computed. A missing
         * membership is INVALID_REFERENCE, while a missing user or team is NOT_FOUND.
         * Each subscription receives an initial result and later changed snapshots. Missing parents
         * produce NOT_FOUND; existing parents without matches produce a successful empty list.
         * Expected failures are values and may recover on the same subscription. Collection
         * is cancellable; collector failures and cancellation are not converted to domain errors.
         *
         * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
         *
         * @param teamId Team scope of the declarations.
         * @param userId User whose declarations are observed.
         * @return Complete declaration snapshots or expected failures.
         */
        override fun observeAvailability(teamId: String, userId: String) = store.observe(teamId, userId) {
            when {
                teamId !in teams || userId !in users -> RepositoryResult.Failure(NOT_FOUND)
                !hasMembership(teamId, userId) -> RepositoryResult.Failure(INVALID_REFERENCE)
                else -> Success(availability.values.filter { it.teamId == teamId && it.userId == userId }.sortedBy { it.id })
            }
        }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Creates or replaces an explicit availability declaration by ID.
         * A valid team/user membership is required (INVALID_REFERENCE). Existing declarations cannot
         * move to another team or user (CONFLICT). Event-scoped writes reuse the existing ID
         * for the same event and member. General overlapping declarations remain separate records.
         * The operation is suspending and must not block the caller thread. Expected storage failures
         * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
         * propagates; it does not roll back a write already committed before cancellation.
         *
         * @param availability Validated interval and availability status to store.
         * @return The stored declaration, or an expected failure.
         */
        override suspend fun saveAvailability(availability: Availability) = store.write {
            if (!hasMembership(availability.teamId, availability.userId)) return@write failed(INVALID_REFERENCE)
            if (this.availability[availability.id]?.let {
                it.teamId != availability.teamId || it.userId != availability.userId
            } == true) return@write failed(CONFLICT)
            val existing = availability.eventId?.let { eventId ->
                this.availability.values.firstOrNull {
                    it.teamId == availability.teamId && it.userId == availability.userId && it.eventId == eventId
                }
            }
            val declaration = existing?.let { availability.copy(id = it.id) } ?: availability
            saved(declaration, copy(availability = this.availability + (declaration.id to declaration)))
        }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Removes one explicit availability declaration by ID.
         * A missing declaration produces NOT_FOUND; removal does not infer an opposite declaration.
         * The operation is suspending and must not block the caller thread. Expected storage failures
         * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
         * propagates; it does not roll back a write already committed before cancellation.
         *
         * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
         *
         * @param id Declaration to remove.
         * @return Success(Unit) after removal, or an expected failure.
         */
        override suspend fun removeAvailability(id: String) = store.write(id) {
            if (id !in availability) return@write failed(NOT_FOUND)
            saved(Unit, copy(availability = availability - id))
        }
    }

    /**
     * Slot/response interface sharing event, position, membership, and user records.
     */
    val assignments: AssignmentRepository = object : AssignmentRepository {
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Observes filled and unfilled slots in one event, sorted by raw assignment ID.
         * Pending, accepted, and declined responses are all included.
         * Each subscription receives an initial result and later changed snapshots. Missing parents
         * produce NOT_FOUND; existing parents without matches produce a successful empty list.
         * Expected failures are values and may recover on the same subscription. Collection
         * is cancellable; collector failures and cancellation are not converted to domain errors.
         *
         * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
         *
         * @param eventId Parent event whose slots are observed.
         * @return Complete assignment snapshots or expected repository failures.
         */
        override fun observeAssignments(eventId: String) = store.observe(eventId) {
            if (eventId !in events) RepositoryResult.Failure(NOT_FOUND) else Success(
                assignments.values.filter { it.eventId == eventId }.sortedBy { it.id },
            )
        }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Observes assignments currently allocated to one user across their teams.
         * All response states are retained and records are sorted by raw assignment ID. Unfilled
         * slots and assignments allocated to other users are excluded.
         * Each subscription receives an initial result and later changed snapshots. Missing parents
         * produce NOT_FOUND; existing parents without matches produce a successful empty list.
         * Expected failures are values and may recover on the same subscription. Collection
         * is cancellable; collector failures and cancellation are not converted to domain errors.
         *
         * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
         *
         * @param userId Current assignee used to select assignments.
         * @return Complete user-assignment snapshots or expected repository failures.
         */
        override fun observeAssignmentsForUser(userId: String) = store.observe(userId) {
            if (userId !in users) RepositoryResult.Failure(NOT_FOUND) else Success(
                assignments.values.filter { it.userId == userId }.sortedBy { it.id },
            )
        }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Creates a pending slot or updates an existing slot without bypassing response rules.
         * The event and position must share a team; an assignee must be a member (INVALID_REFERENCE).
         * Existing event/position IDs cannot change (CONFLICT). New slots must be PENDING. Changing
         * assignee resets the response; for the same assignee, save may preserve or reset a response
         * but cannot introduce acceptance/decline (INVALID_INPUT). Use respond for member responses.
         * The operation is suspending and must not block the caller thread. Expected storage failures
         * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
         * propagates; it does not roll back a write already committed before cancellation.
         *
         * @param assignment Slot snapshot to create or update; the returned response may be reset to PENDING.
         * @return The actual stored assignment, or an expected failure.
         */
        override suspend fun saveAssignment(assignment: Assignment) = store.write {
            val event = events[assignment.eventId] ?: return@write failed(INVALID_REFERENCE)
            if (positions[assignment.positionId]?.teamId != event.teamId ||
                (assignment.userId != null && !hasMembership(event.teamId, assignment.userId))
            ) return@write failed(INVALID_REFERENCE)
            val old = assignments[assignment.id]
            if (old != null && (old.eventId != assignment.eventId || old.positionId != assignment.positionId)) {
                return@write failed(CONFLICT)
            }
            if (old == null && assignment.response != AssignmentResponse.PENDING) return@write failed(INVALID_INPUT)
            if (old != null && old.userId == assignment.userId && old.selfConfirmed != assignment.selfConfirmed) {
                return@write failed(INVALID_INPUT)
            }
            if (old != null && old.userId == assignment.userId && assignment.response != old.response &&
                assignment.response != AssignmentResponse.PENDING
            ) return@write failed(INVALID_INPUT)
            val stored = if (old != null && old.userId != assignment.userId) {
                assignment.assignTo(assignment.userId)
            } else assignment
            saved(stored, copy(assignments = assignments + (stored.id to stored)))
        }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Atomically records ACCEPTED or DECLINED for the current assignee.
         * PENDING is INVALID_INPUT; an absent or different assignee is CONFLICT, and a missing slot
         * is NOT_FOUND. Self-confirmed assignments reject a conflicting response. Repeating the
         * same response succeeds unchanged. userId identifies the
         * responding member for consistency checking; it is not an authentication credential.
         * The operation is suspending and must not block the caller thread. Expected storage failures
         * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
         * propagates; it does not roll back a write already committed before cancellation.
         *
         * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
         *
         * @param id Existing assignment receiving the response.
         * @param userId User expected to be the current assignee.
         * @param response ACCEPTED or DECLINED choice to record.
         * @return The updated assignment snapshot, or an expected failure.
         */
        override suspend fun respond(id: String, userId: String, response: AssignmentResponse) = store.write(id, userId) {
            val old = assignments[id] ?: return@write failed(NOT_FOUND)
            if (response == AssignmentResponse.PENDING) return@write failed(INVALID_INPUT)
            if (old.userId != userId) return@write failed(CONFLICT)
            if (old.selfConfirmed && response != old.response) return@write failed(CONFLICT)
            val updated = old.copy(response = response)
            saved(updated, copy(assignments = assignments + (id to updated)))
        }
        /**
         * Executes the repository operation against this bundle's isolated in-memory store.
         *
         * Removes an existing assignment slot, including its recorded response.
         * A missing slot produces NOT_FOUND. The parent event and position are retained.
         * The operation is suspending and must not block the caller thread. Expected storage failures
         * return UNAVAILABLE. Validation failure leaves stored data unchanged. Cancellation
         * propagates; it does not roll back a write already committed before cancellation.
         *
         * Blank String ID arguments produce INVALID_INPUT rather than a missing-record result.
         *
         * @param id Slot to remove.
         * @return Success(Unit) after removal, or an expected failure.
         */
        override suspend fun removeAssignment(id: String) = store.write(id) {
            if (id !in assignments) return@write failed(NOT_FOUND)
            saved(Unit, copy(assignments = assignments - id))
        }
    }
}
