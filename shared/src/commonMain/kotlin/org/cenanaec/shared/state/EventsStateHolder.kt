package org.cenanaec.shared.state

import kotlinx.coroutines.CoroutineScope
import org.cenanaec.shared.model.Event
import org.cenanaec.shared.model.EventId
import org.cenanaec.shared.model.TeamId
import org.cenanaec.shared.repository.EventRepository

/**
 * Observed draft and published events with team-scoped scheduling actions.
 *
 * Observation starts during construction. Close the holder when its owning screen is
 * disposed, or let cancellation of the supplied parent scope stop all child work.
 * A new bound identity requires a new holder. Scope guards are not authorization.
 *
 * @param teamId Owning team bound for observation and writes.
 * @param repository Event observation, storage, and publication boundary.
 * @param scope Lifecycle-bound parent scope with a Job and the intended UI dispatcher.
 */
class EventsStateHolder(
    private val teamId: TeamId,
    private val repository: EventRepository,
    scope: CoroutineScope,
) : RepositoryStateHolder<List<Event>>(scope, { repository.observeEvents(teamId) }) {
    /**
     * Requests storage of an event snapshot after checking that the event belongs to the bound team.
     * New IDs are allowed. A scope mismatch becomes INVALID_INPUT without a repository
     * call; repository validation still determines reference and conflict failures. Successful
     * writes reach read state through observation rather than optimistic snapshot editing.
     *
     * @param event Validated domain snapshot to create or update.
     * @return The mutation Job, or null when another write is active or this holder is closed.
     */
    fun save(event: Event) = guardedMutation(event.teamId == teamId) { repository.saveEvent(event) }
    /**
     * Requests publication of an event present in this holder's retained team list.
     * An unknown local ID produces INVALID_INPUT. Repository publication is idempotent and
     * sends no notifications; observed data supplies the final publication status.
     *
     * @param id Displayed event to publish.
     * @return The accepted mutation Job, or null when busy or closed.
     */
    fun publish(id: EventId) = guardedMutation(contains(id)) { repository.publishEvent(id) }
    /**
     * Requests removal of an item present in the latest retained scoped list.
     * Missing local content or an unknown ID produces INVALID_INPUT without a repository
     * call. The repository still checks current references and deletion conflicts; no dependent
     * records are removed implicitly. Observation supplies the resulting list.
     *
     * @param id Identity of the currently displayed item or membership to remove.
     * @return The accepted mutation Job, or null when busy or closed.
     */
    fun remove(id: EventId) = guardedMutation(contains(id)) { repository.removeEvent(id) }
    /**
     * Checks whether the latest successful event list contains a requested ID.
     * Retained data during refresh/failure is eligible; before initial content there is no match.
     *
     * @param id Event identity to search for in this holder's snapshot.
     * @return True when the ID exists in current retained data.
     */
    private fun contains(id: EventId) = state.value.data?.any { it.id == id } == true
}
