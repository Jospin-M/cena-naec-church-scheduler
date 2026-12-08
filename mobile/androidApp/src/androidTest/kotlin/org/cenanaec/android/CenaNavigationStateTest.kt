package org.cenanaec.android

import org.cenanaec.shared.model.EventStatus
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.local.DemoRepositoryData
import org.cenanaec.ui.navigation.*
import org.junit.Assert.*
import org.junit.Test

/** Exercises shared navigation logic on Android without a product-screen implementation or repository mutation. */
class CenaNavigationStateTest {
    private val member = FakeNavigationSession("member-1", "worship")
    private val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
    private val events = DemoRepositoryData.create().events

    /** Every role can select all four tabs, and each root's stable entry survives switching and reselection. */
    @Test
    fun bothRolesRetainFourIndependentTabRoots() {
        listOf(member, leader).forEach { session ->
            val state = CenaNavigationState(session)
            val original = state.entries
            CenaDestination.entries.forEach {
                state.selectTab(it)
                assertEquals(CenaRoute.Root(it), state.currentEntry.route)
                val entry = state.currentEntry
                state.selectTab(it)
                assertEquals(entry, state.currentEntry)
                assertFalse(state.back())
            }
            assertEquals(original, state.entries)
        }
    }

    /** Members cannot enter management routes or invoke hidden publication/deletion callbacks directly. */
    @Test
    fun memberRouteAndActionGuardsFailClosed() {
        val state = CenaNavigationState(member)
        var callbacks = 0
        CenaDestination.entries.forEach { tab ->
            state.selectTab(tab)
            CenaLeaderAction.entries.forEach {
                assertFalse(state.isAvailable(it))
                assertFalse(state.open(it))
                assertFalse(state.perform(it) { callbacks++ })
            }
        }
        state.selectTab(CenaDestination.Schedule)
        assertTrue(state.openEvent(events[0]))
        CenaLeaderAction.entries.forEach { assertFalse(state.perform(it) { callbacks++ }) }
        assertEquals(0, callbacks)
        assertEquals(1, state.visibleEvents(events).size)
    }

    /** Draft and foreign-team details are rejected before push, including forged requests from root tabs. */
    @Test
    fun eventEntryChecksTeamPublicationAndOrigin() {
        val state = CenaNavigationState(member)
        val entry = state.currentEntry
        assertFalse(state.openEvent(events[1]))
        assertFalse(state.openEvent(events[0].copy(teamId = "other")))
        assertEquals(entry, state.currentEntry)
        state.selectTab(CenaDestination.Team)
        assertFalse(state.openEvent(events[0]))
        val elevated = CenaNavigationState(leader)
        assertFalse(elevated.openEvent(events[1].copy(teamId = "other")))
        assertTrue(elevated.openEvent(events[1]))
        assertEquals(2, elevated.visibleEvents(events).size)
    }

    /** Back from event details returns to each originating tab and leaves other tab stacks intact. */
    @Test
    fun eventDetailsReturnToTheirOriginAndRetainTabStacks() {
        val state = CenaNavigationState(member)
        listOf(CenaDestination.Home, CenaDestination.Schedule).forEach { tab ->
            state.selectTab(tab)
            assertTrue(state.openEvent(events[0]))
        }
        listOf(CenaDestination.Home, CenaDestination.Schedule).forEach { tab ->
            state.selectTab(tab)
            assertEquals(CenaRoute.EventDetails(events[0]), state.currentEntry.route)
            assertTrue(state.back())
            assertEquals(CenaRoute.Root(tab), state.currentEntry.route)
        }
    }

    /** Leaders enter create/edit routes from approved origins, while mutation callbacks remain explicit and guarded. */
    @Test
    fun leaderEventActionsRequireTheCorrectSourceRoute() {
        val state = CenaNavigationState(leader)
        assertFalse(state.open(CenaLeaderAction.NewEvent))
        state.selectTab(CenaDestination.Schedule)
        assertTrue(state.open(CenaLeaderAction.NewEvent))
        assertTrue(state.cancelEdit())
        assertFalse(state.cancelEdit())
        assertTrue(state.openEvent(events[1]))
        var callbacks = 0
        listOf(CenaLeaderAction.PublishEvent, CenaLeaderAction.UnpublishEvent, CenaLeaderAction.DeleteEvent).forEach {
            assertTrue(state.perform(it) { callbacks++ })
            assertFalse(state.open(it))
        }
        assertEquals(3, callbacks)
        assertTrue(state.open(CenaLeaderAction.EditEvent))
        assertEquals(CenaRoute.EventEditor(events[1]), state.currentEntry.route)
        assertFalse(state.perform(CenaLeaderAction.DeleteEvent) { callbacks++ })
        assertTrue(state.cancelEdit())
        assertEquals(CenaRoute.EventDetails(events[1]), state.currentEntry.route)
    }

    /** Rejects edit requests for both a cancelled preview and a cancellation received after the preview opened. */
    @Test
    fun cancelledEventsCannotOpenTheEditor() {
        val state = CenaNavigationState(leader)
        val event = events.first()
        val cancelled = event.copy(status = EventStatus.CANCELLED)
        assertTrue(state.openEvent(cancelled))
        assertFalse(state.isAvailable(CenaLeaderAction.EditEvent))
        assertFalse(state.open(CenaLeaderAction.EditEvent))
        assertTrue(state.back())
        assertTrue(state.openEvent(event))
        assertFalse(state.open(CenaLeaderAction.EditEvent, cancelled))
        assertEquals(CenaRoute.EventDetails(event), state.currentEntry.route)
    }

    /** Common settings are member-accessible; management and roles require leader context and their approved origin. */
    @Test
    fun settingsRoutesKeepCommonAndLeaderCapabilitiesSeparate() {
        val state = CenaNavigationState(member)
        assertFalse(state.openSettings(CenaSettingsDestination.Account))
        state.selectTab(CenaDestination.Settings)
        CenaSettingsDestination.entries.forEach {
            assertTrue(state.openSettings(it))
            assertTrue(state.back())
        }
        state.updateSession(leader)
        state.selectTab(CenaDestination.Settings)
        assertFalse(state.open(CenaLeaderAction.ManageRoles))
        assertTrue(state.open(CenaLeaderAction.ManageTeam))
        assertTrue(state.open(CenaLeaderAction.ManageRoles))
        assertTrue(state.back())
        assertEquals(CenaRoute.ManageTeam, state.currentEntry.route)
        assertTrue(state.back())
        assertEquals(CenaRoute.Root(CenaDestination.Settings), state.currentEntry.route)
    }

    /** Downgrades clear privileged history in inactive tabs and recheck callbacks captured before the change. */
    @Test
    fun sessionChangesClearAllHistoryAndRejectStaleActions() {
        val state = CenaNavigationState(leader)
        state.selectTab(CenaDestination.Schedule)
        state.openEvent(events[1])
        val oldIds = state.entries.map { it.id }.toSet()
        var callbacks = 0
        val staleClick = { state.perform(CenaLeaderAction.DeleteEvent) { callbacks++ } }
        state.selectTab(CenaDestination.Settings)
        state.open(CenaLeaderAction.ManageTeam)
        state.updateSession(member)
        assertFalse(staleClick())
        assertEquals(0, callbacks)
        assertEquals(CenaDestination.Home, state.activeDestination)
        assertEquals(4, state.entries.size)
        assertTrue(state.entries.all { it.route is CenaRoute.Root && it.id !in oldIds })
        state.selectTab(CenaDestination.Schedule)
        assertEquals(CenaRoute.Root(CenaDestination.Schedule), state.currentEntry.route)
    }

    /** User or team changes reset state even when the role matches; equal sessions preserve it. */
    @Test
    fun identityAndTeamChangesResetButEqualSnapshotsDoNot() {
        val state = CenaNavigationState(leader)
        state.openEvent(events[0])
        val entry = state.currentEntry
        state.updateSession(leader.copy())
        assertEquals(entry, state.currentEntry)
        state.updateSession(leader.copy(userId = "other-user"))
        assertFalse(state.canGoBack)
        state.openEvent(events[0])
        state.updateSession(leader.copy(teamId = "other-team"))
        assertFalse(state.canGoBack)
        assertTrue(state.visibleEvents(events).isEmpty())
    }
}
