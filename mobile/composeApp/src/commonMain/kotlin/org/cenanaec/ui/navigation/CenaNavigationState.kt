package org.cenanaec.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.cenanaec.shared.model.Event
import org.cenanaec.shared.navigation.FakeNavigationSession

/** Approved Settings destinations shared by both roles; team management is guarded separately. */
enum class CenaSettingsDestination { Account, Calendars, Notifications, Language, Support }

/** Leader-only controls whose visibility and activation are checked against the current route/session. */
enum class CenaLeaderAction { NewEvent, EditEvent, PublishEvent, UnpublishEvent, DeleteEvent, ManageTeam, ManageRoles }

/** Typed routes; event details keep their originating tab rather than creating an Assignment Details route. */
sealed interface CenaRoute {
    /** Top-level screen belonging to one of the four visible tabs. */
    data class Root(val destination: CenaDestination) : CenaRoute
    /** Read-only for members; management controls are available only through current-session guards. */
    data class EventDetails(val event: Event) : CenaRoute
    /** Local create/edit screen; a null event starts an unsaved create operation. */
    data class EventEditor(val event: Event? = null) : CenaRoute
    /** Common account/preferences destination within the Settings stack. */
    data class Settings(val destination: CenaSettingsDestination) : CenaRoute
    /** Leader-only team management within Settings. */
    data object ManageTeam : CenaRoute
    /** Leader-only roles screen opened from team management. */
    data object ManageRoles : CenaRoute
}

/** Stable screen-entry identity; separate visits have separate saveable form/scroll state. */
data class CenaNavigationEntry(val id: Long, val route: CenaRoute)

/**
 * Main-thread-owned, observable fake-session navigation with independent stacks for all four tabs.
 *
 * No repository writes, authentication, coroutine scopes or platform APIs are created here.
 * Route entry guards complement hidden controls and recheck the live session on every activation.
 * Session changes reset every stack, including inactive privileged screens and local form state.
 * This in-memory foundation retains tab positions during navigation, not across process death.
 *
 * @param initialSession Explicit local member/leader context; never inferred from a global user.
 */
class CenaNavigationState(initialSession: FakeNavigationSession) {
    /** Current explicit local context; replace through updateSession to invalidate previous history. */
    var session by mutableStateOf(initialSession)
        private set
    /** Selected all-role tab; changes only through selectTab or session replacement. */
    var activeDestination by mutableStateOf(CenaDestination.Home)
        private set
    private var nextId = 0L
    private var stacks by mutableStateOf(rootStacks())
    /** Current screen entry in the selected tab's always-nonempty stack. */
    val currentEntry: CenaNavigationEntry get() = stacks.getValue(activeDestination).last()
    /** Snapshot of live entries across tabs, used by the host to evict removed saveable state. */
    val entries: List<CenaNavigationEntry> get() = stacks.values.flatten()
    /** Whether Back can pop the current tab without exiting its root. */
    val canGoBack: Boolean get() = stacks.getValue(activeDestination).size > 1

    /**
     * Switches tabs without resetting any stack or screen state; active-tab reselection is a no-op.
     * @param destination One of the four tabs available to both roles.
     */
    fun selectTab(destination: CenaDestination) { activeDestination = destination }

    /**
     * Replaces fake context and clears all route/form history when identity, team or role changes.
     * @param replacement New immutable context; an equal snapshot preserves navigation unchanged.
     */
    fun updateSession(replacement: FakeNavigationSession) {
        if (session == replacement) return
        session = replacement
        stacks = rootStacks()
        activeDestination = CenaDestination.Home
    }

    /**
     * Filters the caller's event snapshot without mutating it or retaining hidden draft records.
     * @param events Repository events; ordering is preserved.
     * @return Only published current-team events for members; leaders also see current-team drafts.
     */
    fun visibleEvents(events: List<Event>): List<Event> = events.filter(session::canView)

    /**
     * Opens authorized event details from Home, Schedule or Events, preserving the Back origin.
     * @param event Candidate current repository snapshot; foreign-team events and member drafts fail closed.
     * @return True if a details entry was pushed; false leaves all navigation unchanged.
     */
    fun openEvent(event: Event): Boolean {
        if (activeDestination !in listOf(CenaDestination.Home, CenaDestination.Schedule) ||
            currentEntry.route !is CenaRoute.Root || !session.canView(event)) return false
        push(CenaRoute.EventDetails(event))
        return true
    }

    /**
     * Opens a guarded leader route from its approved source; event mutations remain screen-owned.
     * @param action Route-producing action; publication/deletion actions have no route and return false.
     * @param event Latest details snapshot for Edit Event, when supplied. It must match the active occurrence.
     * @return True when an authorized route was pushed, otherwise false without side effects.
     */
    fun open(action: CenaLeaderAction, event: Event? = null): Boolean {
        if (!isAvailable(action)) return false
        val route = when (action) {
            CenaLeaderAction.NewEvent -> CenaRoute.EventEditor()
            CenaLeaderAction.EditEvent -> {
                val selected = (currentEntry.route as CenaRoute.EventDetails).event
                if (event != null && (event.id != selected.id || event.teamId != selected.teamId)) return false
                val latest = event ?: selected
                if (!session.canEdit(latest)) return false
                CenaRoute.EventEditor(latest)
            }
            CenaLeaderAction.ManageTeam -> CenaRoute.ManageTeam
            CenaLeaderAction.ManageRoles -> CenaRoute.ManageRoles
            else -> return false
        }
        push(route)
        return true
    }

    /**
     * Opens common account/preferences screens from the Settings root for either role.
     * @param destination Approved Settings destination; does not imply external platform integration.
     * @return True when pushed; false if invoked outside the Settings root.
     */
    fun openSettings(destination: CenaSettingsDestination): Boolean {
        if (currentEntry.route != CenaRoute.Root(CenaDestination.Settings)) return false
        push(CenaRoute.Settings(destination))
        return true
    }

    /**
     * Checks both role and current route for a leader control, including stale callback invocations.
     * @param action Requested management capability.
     * @return True only for an appropriate current-team leader route; tabs alone grant no capability.
     */
    fun isAvailable(action: CenaLeaderAction): Boolean {
        if (!session.canManage()) return false
        val route = currentEntry.route
        return when (action) {
            CenaLeaderAction.NewEvent -> route == CenaRoute.Root(CenaDestination.Schedule)
            CenaLeaderAction.EditEvent -> route is CenaRoute.EventDetails && session.canEdit(route.event)
            CenaLeaderAction.ManageTeam -> route == CenaRoute.Root(CenaDestination.Settings)
            CenaLeaderAction.ManageRoles -> route == CenaRoute.ManageTeam
            else -> route is CenaRoute.EventDetails && session.canManage(route.event.teamId)
        }
    }

    /**
     * Rechecks a live action before synchronously invoking screen-owned work exactly once.
     * @param action Control being activated, not a grant cached by a previous composition.
     * @param onAllowed Screen callback owning mutation, errors, coroutine scope and cancellation.
     * @return True if invoked; false invokes no callback and changes no route. Callback exceptions propagate.
     */
    fun perform(action: CenaLeaderAction, onAllowed: () -> Unit): Boolean {
        if (!isAvailable(action)) return false
        onAllowed()
        return true
    }

    /**
     * Pops only the active tab's route, preserving every other tab and its return position.
     * Popping an editor discards that entry's host-owned saveable form state; it performs no save.
     * @return True when popped; false at a root, allowing the platform owner to handle exit.
     */
    fun back(): Boolean {
        val stack = stacks.getValue(activeDestination)
        if (stack.size == 1) return false
        stacks = stacks + (activeDestination to stack.dropLast(1))
        return true
    }

    /**
     * Discards a local editor by returning to its source without invoking persistence.
     * @return True if an editor was popped, false on other routes.
     */
    fun cancelEdit(): Boolean = currentEntry.route is CenaRoute.EventEditor && back()

    /**
     * Completes an editor save and returns to its origin. An edit replaces the preview's snapshot
     * with the persisted event and keeps the original Back destination.
     * @param event Event returned by the repository after a successful save.
     * @return True when the active editor was completed for this event.
     */
    internal fun finishEventSave(event: Event): Boolean {
        val editor = currentEntry.route as? CenaRoute.EventEditor ?: return false
        if (!session.canManage(event.teamId)) return false
        val original = editor.event ?: return back()
        if (original.id != event.id || original.teamId != event.teamId) return false

        val stack = stacks.getValue(activeDestination)
        val preview = stack.getOrNull(stack.lastIndex - 1) ?: return false
        val previousEvent = (preview.route as? CenaRoute.EventDetails)?.event ?: return false
        if (previousEvent.id != event.id || previousEvent.teamId != event.teamId) return false
        stacks = stacks + (activeDestination to (stack.dropLast(2) + preview.copy(route = CenaRoute.EventDetails(event))))
        return true
    }

    /**
     * Appends one validated route with a fresh state identity; callers must guard before entering.
     * @param route Route already approved by the public entry method.
     */
    private fun push(route: CenaRoute) {
        stacks = stacks + (activeDestination to (stacks.getValue(activeDestination) + CenaNavigationEntry(nextId++, route)))
    }

    /**
     * Creates isolated roots with fresh IDs so session replacement cannot restore another user's UI state.
     * @return One nonempty stack for every approved destination, in tab order.
     */
    private fun rootStacks(): Map<CenaDestination, List<CenaNavigationEntry>> = CenaDestination.entries.associateWith {
        listOf(CenaNavigationEntry(nextId++, CenaRoute.Root(it)))
    }
}
