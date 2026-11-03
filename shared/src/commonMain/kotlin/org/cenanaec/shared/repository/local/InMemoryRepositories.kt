package org.cenanaec.shared.repository.local

import org.cenanaec.shared.model.*
import org.cenanaec.shared.repository.*
import org.cenanaec.shared.repository.RepositoryError.*
import org.cenanaec.shared.repository.RepositoryResult.Success

/** One isolated store shared by six repository interfaces. Nothing is persisted to disk. */
class InMemoryRepositories(seed: LocalRepositoryData = LocalRepositoryData()) {
    private val store = LocalStore(seed)

    /** Simulates a recoverable outage for all reads, writes, and current observers. */
    suspend fun setUnavailable(unavailable: Boolean) = store.setUnavailable(unavailable)

    val users: UserRepository = object : UserRepository {
        override fun observeUser(id: UserId) = store.observe { found(users[id]) }
        override suspend fun getUser(id: UserId) = store.read { found(users[id]) }
        override suspend fun saveUser(user: User) = store.write { saved(user, copy(users = users + (user.id to user))) }
    }

    val teams: TeamRepository = object : TeamRepository {
        override fun observeTeams(userId: UserId) = store.observe {
            if (userId !in users) RepositoryResult.Failure(NOT_FOUND) else Success(
                memberships.values.filter { it.userId == userId }.mapNotNull { teams[it.teamId] }.sortedBy { it.id.value },
            )
        }
        override fun observeMembers(teamId: TeamId) = store.observe {
            if (teamId !in teams) RepositoryResult.Failure(NOT_FOUND) else Success(
                memberships.values.filter { it.teamId == teamId }.sortedBy { it.userId.value },
            )
        }
        override suspend fun getTeam(id: TeamId) = store.read { found(teams[id]) }
        override suspend fun saveTeam(team: Team) = store.write { saved(team, copy(teams = teams + (team.id to team))) }
        override suspend fun saveMembership(membership: TeamMembership) = store.write {
            if (membership.teamId !in teams || membership.userId !in users) return@write failed(INVALID_REFERENCE)
            saved(membership, copy(memberships = memberships + ((membership.teamId to membership.userId) to membership)))
        }
        override suspend fun removeMembership(teamId: TeamId, userId: UserId) = store.write {
            val key = teamId to userId
            if (key !in memberships) return@write failed(NOT_FOUND)
            if (availability.values.any { it.teamId == teamId && it.userId == userId } ||
                assignments.values.any { it.userId == userId && events[it.eventId]?.teamId == teamId }
            ) return@write failed(CONFLICT)
            saved(Unit, copy(memberships = memberships - key))
        }
    }

    val events: EventRepository = object : EventRepository {
        override fun observeEvents(teamId: TeamId) = store.observe {
            if (teamId !in teams) RepositoryResult.Failure(NOT_FOUND) else Success(
                events.values.filter { it.teamId == teamId }.sortedBy { it.id.value },
            )
        }
        override suspend fun getEvent(id: EventId) = store.read { found(events[id]) }
        override suspend fun saveEvent(event: Event) = store.write {
            if (event.teamId !in teams) return@write failed(INVALID_REFERENCE)
            if (events[event.id]?.let { it.teamId != event.teamId } == true) return@write failed(CONFLICT)
            saved(event, copy(events = events + (event.id to event)))
        }
        override suspend fun publishEvent(id: EventId) = store.write {
            val event = events[id] ?: return@write failed(NOT_FOUND)
            val published = event.copy(status = EventStatus.PUBLISHED)
            saved(published, copy(events = events + (id to published)))
        }
        override suspend fun removeEvent(id: EventId) = store.write {
            if (id !in events) return@write failed(NOT_FOUND)
            if (assignments.values.any { it.eventId == id }) return@write failed(CONFLICT)
            saved(Unit, copy(events = events - id))
        }
    }

    val positions: PositionRepository = object : PositionRepository {
        override fun observePositions(teamId: TeamId) = store.observe {
            if (teamId !in teams) RepositoryResult.Failure(NOT_FOUND) else Success(
                positions.values.filter { it.teamId == teamId }.sortedBy { it.id.value },
            )
        }
        override suspend fun savePosition(position: Position) = store.write {
            if (position.teamId !in teams) return@write failed(INVALID_REFERENCE)
            if (positions[position.id]?.let { it.teamId != position.teamId } == true) return@write failed(CONFLICT)
            saved(position, copy(positions = positions + (position.id to position)))
        }
        override suspend fun removePosition(id: PositionId) = store.write {
            if (id !in positions) return@write failed(NOT_FOUND)
            if (assignments.values.any { it.positionId == id }) return@write failed(CONFLICT)
            saved(Unit, copy(positions = positions - id))
        }
    }

    val availability: AvailabilityRepository = object : AvailabilityRepository {
        override fun observeAvailability(teamId: TeamId, userId: UserId) = store.observe {
            when {
                teamId !in teams || userId !in users -> RepositoryResult.Failure(NOT_FOUND)
                !hasMembership(teamId, userId) -> RepositoryResult.Failure(INVALID_REFERENCE)
                else -> Success(availability.values.filter { it.teamId == teamId && it.userId == userId }.sortedBy { it.id.value })
            }
        }
        override suspend fun saveAvailability(availability: Availability) = store.write {
            if (!hasMembership(availability.teamId, availability.userId)) return@write failed(INVALID_REFERENCE)
            if (this.availability[availability.id]?.let {
                it.teamId != availability.teamId || it.userId != availability.userId
            } == true) return@write failed(CONFLICT)
            saved(availability, copy(availability = this.availability + (availability.id to availability)))
        }
        override suspend fun removeAvailability(id: AvailabilityId) = store.write {
            if (id !in availability) return@write failed(NOT_FOUND)
            saved(Unit, copy(availability = availability - id))
        }
    }

    val assignments: AssignmentRepository = object : AssignmentRepository {
        override fun observeAssignments(eventId: EventId) = store.observe {
            if (eventId !in events) RepositoryResult.Failure(NOT_FOUND) else Success(
                assignments.values.filter { it.eventId == eventId }.sortedBy { it.id.value },
            )
        }
        override fun observeAssignmentsForUser(userId: UserId) = store.observe {
            if (userId !in users) RepositoryResult.Failure(NOT_FOUND) else Success(
                assignments.values.filter { it.userId == userId }.sortedBy { it.id.value },
            )
        }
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
            if (old != null && old.userId == assignment.userId && assignment.response != old.response &&
                assignment.response != AssignmentResponse.PENDING
            ) return@write failed(INVALID_INPUT)
            val stored = if (old != null && old.userId != assignment.userId) {
                assignment.copy(response = AssignmentResponse.PENDING)
            } else assignment
            saved(stored, copy(assignments = assignments + (stored.id to stored)))
        }
        override suspend fun respond(id: AssignmentId, userId: UserId, response: AssignmentResponse) = store.write {
            val old = assignments[id] ?: return@write failed(NOT_FOUND)
            if (response == AssignmentResponse.PENDING) return@write failed(INVALID_INPUT)
            if (old.userId != userId) return@write failed(CONFLICT)
            val updated = old.copy(response = response)
            saved(updated, copy(assignments = assignments + (id to updated)))
        }
        override suspend fun removeAssignment(id: AssignmentId) = store.write {
            if (id !in assignments) return@write failed(NOT_FOUND)
            saved(Unit, copy(assignments = assignments - id))
        }
    }
}
