package org.cenanaec.android

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.cenanaec.shared.model.EventStatus
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.local.DemoRepositoryData
import org.cenanaec.ui.components.*
import org.cenanaec.ui.navigation.*
import org.cenanaec.ui.theme.CenaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Verifies real host composition, saveable entry isolation and current-session control visibility. */
class CenaNavigationHostTest {
    @get:Rule val compose = createComposeRule()
    private val labels = CenaNavigationLabels("Home", "Schedule", "Events", "Team", "Settings")
    private val member = FakeNavigationSession("member-1", "worship")
    private val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
    private val events = DemoRepositoryData.create().events

    /** Root input and nested detail input survive tab changes independently and Back restores the root input. */
    @Test
    fun tabAndNestedEntryStateAreRetainedIndependently() {
        val state = CenaNavigationState(member)
        compose.setContent { CenaTheme { EntryFixture(state) } }
        compose.onNodeWithTag("value").performTextInput("home value")
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithTag("value").performTextInput("schedule value")
        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithTag("value").assertTextEquals("home value")
        compose.runOnIdle { state.openEvent(events[0]) }
        compose.onNodeWithText("Home").assertDoesNotExist()
        compose.onNodeWithTag("value").assertTextEquals("").performTextInput("details value")
        compose.runOnIdle { state.selectTab(CenaDestination.Schedule) }
        compose.onNodeWithTag("value").assertTextEquals("schedule value")
        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithTag("value").assertTextEquals("details value")
        compose.runOnIdle { state.back() }
        compose.onNodeWithTag("value").assertTextEquals("home value")
    }

    /** Cancel removes the editor's local saveable state so a later create starts with empty input. */
    @Test
    fun cancelledEditorStateIsDiscarded() {
        val state = CenaNavigationState(leader)
        state.selectTab(CenaDestination.Events)
        compose.setContent { CenaTheme { EntryFixture(state) } }
        compose.runOnIdle { state.open(CenaLeaderAction.NewEvent) }
        compose.onNodeWithTag("value").performTextInput("unsaved draft")
        compose.runOnIdle { state.cancelEdit() }
        compose.onNodeWithTag("value").assertTextEquals("")
        compose.runOnIdle { state.open(CenaLeaderAction.NewEvent) }
        compose.onNodeWithTag("value").assertTextEquals("")
    }

    /** A role downgrade hides leader controls, evicts saved inputs and rejects a previously emitted click. */
    @Test
    fun roleChangesHideControlsAndInvalidateSavedStateAndCallbacks() {
        val state = CenaNavigationState(leader)
        state.selectTab(CenaDestination.Settings)
        var retainedClick: (() -> Unit)? = null
        var calls = 0
        compose.setContent {
            CenaTheme {
                CenaNavigationHost(state, labels, windowInsets = WindowInsets(0)) {
                    Column {
                        var value by rememberSaveable { mutableStateOf("") }
                        BasicTextField(value, { value = it }, Modifier.testTag("value"))
                        CenaLeaderControl(state, CenaLeaderAction.ManageTeam, { calls++ }) { click ->
                            retainedClick = click
                            CenaSecondaryButton("Manage Team", click)
                        }
                    }
                }
            }
        }
        compose.onNodeWithTag("value").performTextInput("leader state")
        compose.onNodeWithText("Manage Team").performClick()
        compose.runOnIdle { assertEquals(1, calls); state.updateSession(member) }
        compose.onNodeWithText("Manage Team").assertDoesNotExist()
        compose.onNodeWithTag("value").assertTextEquals("")
        compose.runOnIdle { retainedClick!!(); assertEquals(1, calls) }
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithTag("value").assertTextEquals("")
        compose.onNodeWithText("Manage Team").assertDoesNotExist()
    }

    /** A callback bound to one event entry cannot mutate another event after navigation changes. */
    @Test
    fun retainedControlCannotActivateFromAnotherEventEntry() {
        val state = CenaNavigationState(leader)
        state.selectTab(CenaDestination.Events)
        state.openEvent(events[0])
        var oldClick: (() -> Unit)? = null
        var calls = 0
        compose.setContent {
            CenaTheme {
                CenaNavigationHost(state, labels, windowInsets = WindowInsets(0)) {
                    CenaLeaderControl(state, CenaLeaderAction.DeleteEvent, { calls++ }) { click ->
                        if (oldClick == null) oldClick = click
                        CenaSecondaryButton("Delete event", click)
                    }
                }
            }
        }
        compose.onNodeWithText("Delete event").assertExists()
        compose.runOnIdle { state.back(); state.openEvent(events[1]); oldClick!!(); assertEquals(0, calls) }
        compose.onNodeWithText("Delete event").performClick()
        compose.runOnIdle { assertEquals(1, calls) }
    }

    /** Replacing the supplied fake session revokes callbacks through the same remembered owner before rendering. */
    @Test
    fun rememberedOwnerRevokesCallbacksWhenSuppliedSessionChanges() {
        val supplied = mutableStateOf(leader)
        lateinit var state: CenaNavigationState
        var oldClick: (() -> Unit)? = null
        var calls = 0
        compose.setContent {
            CenaTheme {
                state = rememberCenaNavigationState(supplied.value)
                CenaNavigationHost(state, labels, windowInsets = WindowInsets(0)) {
                    CenaLeaderControl(state, CenaLeaderAction.ManageTeam, { calls++ }) { click ->
                        oldClick = click
                        CenaSecondaryButton("Manage Team", click)
                    }
                }
            }
        }
        compose.runOnIdle { state.selectTab(CenaDestination.Settings) }
        compose.onNodeWithText("Manage Team").assertExists()
        val original = state
        compose.runOnIdle { supplied.value = member }
        compose.onNodeWithText("Home").assertIsSelected()
        compose.onNodeWithText("Manage Team").assertDoesNotExist()
        compose.runOnIdle {
            org.junit.Assert.assertSame(original, state)
            oldClick!!()
            assertEquals(0, calls)
            assertEquals(member, original.session)
        }
    }

    /** Captures the real host with source event rows: member sees published only, leader also sees a draft. */
    @Test
    fun captureMemberAndLeaderHostFixtures() {
        val memberState = CenaNavigationState(member).also { it.selectTab(CenaDestination.Events) }
        val leaderState = CenaNavigationState(leader).also { it.selectTab(CenaDestination.Events) }
        compose.setContent {
            CenaTheme {
                Surface {
                    Column(Modifier.width(393.dp)) {
                        listOf(memberState, leaderState).forEach { state ->
                            CenaNavigationHost(state, labels, Modifier.height(360.dp), WindowInsets(0)) {
                                Column {
                                    Text(if (state.session.role == TeamRole.MEMBER) "Member fixture" else "Leader fixture")
                                    state.visibleEvents(events).forEach { event ->
                                        CenaEventListItem(CenaDateLabels("NOV", "08", "SUN"), event.title,
                                            "10:00 AM – 12:00 PM", "Edmonton",
                                            if (event.status == EventStatus.PUBLISHED) CenaEventPublication.Published else CenaEventPublication.Draft,
                                            if (event.status == EventStatus.PUBLISHED) "Published" else "Draft", { state.openEvent(event) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        compose.onAllNodesWithText("Published").assertCountEquals(2)
        compose.onAllNodesWithText("Draft").assertCountEquals(1)
        compose.onAllNodesWithText("Events").assertCountEquals(2)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-29-role-navigation.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    /**
     * Renders an intentionally minimal test screen with entry-local editable state, not a product design.
     * @param state Navigation owner whose typed routes and saveable provider are exercised.
     */
    @Composable
    private fun EntryFixture(state: CenaNavigationState) {
        CenaNavigationHost(state, labels, windowInsets = WindowInsets(0)) {
            var value by rememberSaveable { mutableStateOf("") }
            BasicTextField(value, { value = it }, Modifier.testTag("value"))
        }
    }
}
