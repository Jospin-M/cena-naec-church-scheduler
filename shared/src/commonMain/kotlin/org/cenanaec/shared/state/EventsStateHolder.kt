package org.cenanaec.shared.state

import kotlinx.coroutines.CoroutineScope
import org.cenanaec.shared.model.Event
import org.cenanaec.shared.model.EventId
import org.cenanaec.shared.model.TeamId
import org.cenanaec.shared.repository.EventRepository

/** Exposes drafts and published events; role-aware filtering is a separate screen policy. */
class EventsStateHolder(
    private val teamId: TeamId,
    private val repository: EventRepository,
    scope: CoroutineScope,
) : RepositoryStateHolder<List<Event>>(scope, { repository.observeEvents(teamId) }) {
    fun save(event: Event) = guardedMutation(event.teamId == teamId) { repository.saveEvent(event) }
    fun publish(id: EventId) = guardedMutation(contains(id)) { repository.publishEvent(id) }
    fun remove(id: EventId) = guardedMutation(contains(id)) { repository.removeEvent(id) }
    private fun contains(id: EventId) = state.value.data?.any { it.id == id } == true
}
