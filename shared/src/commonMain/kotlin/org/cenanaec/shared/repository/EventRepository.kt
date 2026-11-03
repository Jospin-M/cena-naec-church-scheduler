package org.cenanaec.shared.repository

import kotlinx.coroutines.flow.Flow
import org.cenanaec.shared.model.Event
import org.cenanaec.shared.model.EventId
import org.cenanaec.shared.model.TeamId

/** Event storage contracts. See docs/repository-contracts.md. */
interface EventRepository {
    /** Emits both draft and published events; member visibility is a caller policy. */
    fun observeEvents(teamId: TeamId): Flow<RepositoryResult<List<Event>>>

    suspend fun getEvent(id: EventId): RepositoryResult<Event>

    /** Creates or replaces an event; its owning team cannot change after creation. */
    suspend fun saveEvent(event: Event): RepositoryResult<Event>

    /** Sets PUBLISHED atomically. An already published event succeeds unchanged. */
    suspend fun publishEvent(id: EventId): RepositoryResult<Event>

    /** Returns CONFLICT if assignments reference the event; does not cascade silently. */
    suspend fun removeEvent(id: EventId): RepositoryResult<Unit>
}
