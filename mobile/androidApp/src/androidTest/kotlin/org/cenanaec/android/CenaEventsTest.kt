package org.cenanaec.android

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.EventAddressLookup
import org.cenanaec.shared.repository.EventAddressSuggestion
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.shared.repository.local.DemoRepositoryData
import org.cenanaec.ui.App
import org.junit.Rule
import org.junit.Test

/** Exercises the role-specific Schedule tab through the shared application navigation. */
class CenaEventsTest {
    @get:Rule val compose = createComposeRule()

    /** Searches at seven characters, caps the menu at five and fills the selected address. */
    @Test
    fun leaderCanChooseAnAutocompleteAddress() {
        val demo = ClientDependencies.appDemo()
        val lookup = object : EventAddressLookup {
            /** Returns six rows so the editor's display limit is exercised. */
            override suspend fun suggest(input: String, sessionToken: String) =
                RepositoryResult.Success(List(6) { EventAddressSuggestion("place_$it", "Main Street $it") })

            /** Resolves the selected fixture to the value expected in the field. */
            override suspend fun resolve(placeId: String, sessionToken: String) =
                RepositoryResult.Success("123 Main Street, Edmonton")
        }
        val dependencies = ClientDependencies(demo.users, demo.teams, demo.events, demo.availability,
            demo.positions, demo.assignments, demo.environment, lookup)
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("+ New Event").performClick()
        val location = compose.onNodeWithContentDescription("Location")
        location.performClick().performTextInput("123456")
        compose.mainClock.advanceTimeBy(350)
        compose.onNodeWithText("Main Street 0").assertDoesNotExist()
        location.performTextInput("7")
        compose.mainClock.advanceTimeBy(350)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Main Street 4").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Main Street 5").assertDoesNotExist()
        compose.onNodeWithText("Main Street 0").performScrollTo().performClick()
        location.assertTextEquals("123 Main Street, Edmonton")
        compose.onNodeWithText("Main Street 0").assertDoesNotExist()
    }

    /** Members see assignments and the Past empty state without leader controls or a second calendar tab. */
    @Test
    fun memberSeesAssignmentsAndPastEmptyState() {
        val dependencies = ClientDependencies.appDemo()
        compose.setContent { App(dependencies) }
        compose.onNodeWithText("Schedule").performClick().assertIsSelected()
        compose.onNodeWithText("Events").assertDoesNotExist()
        compose.onNodeWithText("Upcoming").assertIsSelected()
        compose.onNodeWithText("Prayer Service").assertIsDisplayed()
        compose.onNodeWithText("Seminar").assertDoesNotExist()
        compose.onNodeWithText("+ New Event").assertDoesNotExist()
        compose.onNodeWithText("Past").performClick().assertIsSelected()
        compose.onNodeWithText("Prayer Service").assertDoesNotExist()
        compose.onNodeWithText("No past assignments").assertIsDisplayed()
        compose.onNodeWithText("Your previous assignments will appear here.").assertIsDisplayed()
    }

    /** Gives both periods distinct guidance when a member has no assignments. */
    @Test
    fun memberScheduleExplainsBothEmptyPeriods() {
        val dependencies = ClientDependencies.local(DemoRepositoryData.create().copy(assignments = emptyList()))
        compose.setContent { App(dependencies) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("No upcoming assignments").assertIsDisplayed()
        compose.onNodeWithText("When you’re scheduled for an event, it will appear here.").assertIsDisplayed()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "schedule-empty-upcoming.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithText("Past").performClick()
        compose.onNodeWithText("No past assignments").assertIsDisplayed()
        File(context.getExternalFilesDir(null), "schedule-empty-past.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    /** Publishes a draft and returns it to draft, updating the available action and event list. */
    @Test
    fun leaderCanPublishAndUnpublishAnEvent() {
        val dependencies = ClientDependencies.appDemo()
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Schedule").performClick()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "schedule-leader.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithText("Seminar").performClick()
        compose.onNodeWithText("Unpublish").assertIsNotEnabled()
        compose.onNodeWithText("Publish").performScrollTo().performClick()
        compose.onNodeWithText("Publish").assertIsNotEnabled()
        compose.onNodeWithText("Unpublish").assertIsEnabled()
        File(context.getExternalFilesDir(null), "chu-43-event-publication.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Draft").assertDoesNotExist()
        compose.onNodeWithText("Seminar").performClick()
        compose.onNodeWithText("Unpublish").performScrollTo().performClick()
        compose.onNodeWithText("Publish").assertIsEnabled()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Draft").assertIsDisplayed()
    }

    /** Leaders can open drafts and reach the guarded editor route from the list. */
    @Test
    fun leaderSeesDraftsAndCanOpenNewEvent() {
        val dependencies = ClientDependencies.appDemo()
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("Draft").assertIsDisplayed()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-37-events.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithText("Seminar").performClick()
        compose.onNodeWithText("Seminar").assertIsDisplayed()
        compose.onNodeWithText("No assignments").assertIsDisplayed()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("Edit Event").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Seminar").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("+ New Event").performClick()
        compose.onNodeWithText("Create Event").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Upcoming").assertIsSelected()
    }

    /** Saves edits to a published event and discards pending details and assignment changes on Cancel. */
    @Test
    fun leaderEditsPublishedEventAndCanCancelFurtherChanges() {
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        val dependencies = ClientDependencies.appDemo()
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onAllNodesWithText("Church Service").onFirst().performClick()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("Church Service").assertIsDisplayed()
        compose.onNodeWithContentDescription("Location").assertTextEquals("11815 118 Ave NW, Edmonton")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-40-edit-event.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithContentDescription("Location").performTextReplacement("Main hall")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Main hall").assertIsDisplayed()
        compose.onNodeWithText("Daniel Agyemang").assertIsDisplayed()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithContentDescription("Location").assertTextEquals("Main hall")
        compose.onNodeWithText("Daniel Agyemang").performScrollTo().performClick()
        compose.onNodeWithText("Unassigned").performClick()
        compose.onNodeWithContentDescription("Location").performTextReplacement("Side hall")
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Main hall").assertIsDisplayed()
        compose.onNodeWithText("Side hall").assertDoesNotExist()
        compose.onNodeWithText("Daniel Agyemang").assertIsDisplayed()
    }

    /** Rejects a reversed interval and confirms the leader's self-assignment when saving the corrected draft. */
    @Test
    fun leaderCreatesDraftAfterCorrectingEventTimes() {
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        val dependencies = ClientDependencies.appDemo()
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("+ New Event").performClick()
        compose.onAllNodesWithText("Select member").onFirst().performScrollTo().performClick()
        compose.onNode(hasScrollToNodeAction() and hasAnyAncestor(isDialog()))
            .performScrollToNode(hasText("Michael Osei"))
        compose.onNodeWithText("Michael Osei").performClick()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-41-assign-members.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithText("Church Service").performClick()
        compose.onNodeWithContentDescription("Event title").performTextReplacement("Choir rehearsal")
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("12:00 PM").performClick()
        compose.onNodeWithContentDescription("HH:mm").performTextReplacement("09:00")
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("End time must be after start time").assertIsDisplayed()
        compose.onNodeWithText("9:00 AM").performClick()
        compose.onNodeWithContentDescription("HH:mm").performTextReplacement("11:30")
        compose.onNodeWithText("Done").performClick()
        compose.onNodeWithContentDescription("Location").performTextInput("Choir room")
        compose.onNodeWithContentDescription("Notes").performTextInput("Bring sheet music")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Choir rehearsal").performClick()
        compose.onNodeWithText("Choir room").assertIsDisplayed()
        compose.onNodeWithText("Bring sheet music").assertIsDisplayed()
        compose.onNodeWithText("10:00 AM – 11:30 AM").assertIsDisplayed()
        compose.onNodeWithText("Front Entrance").assertIsDisplayed()
        compose.onNodeWithText("Michael Osei").assertIsDisplayed()
        compose.onNodeWithContentDescription("Confirmed").assertIsDisplayed()
        compose.onNodeWithText("Pending").assertDoesNotExist()
    }

    /** Shows the leader a published occurrence's notes, assigned members and open positions. */
    @Test
    fun leaderDetailsShowPublishedEventAndAssignments() {
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        val dependencies = ClientDependencies.appDemo()
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onAllNodesWithText("Church Service").onFirst().performClick()
        compose.onNodeWithText("11815 118 Ave NW, Edmonton").assertIsDisplayed()
        compose.onNodeWithText("Assignments").assertIsDisplayed()
        compose.onNodeWithText("Daniel Agyemang").assertIsDisplayed()
        compose.onNodeWithText("Unassigned").assertIsDisplayed()
        compose.onNodeWithText("Notes").assertIsDisplayed()
        compose.onNodeWithText("Edit").assertIsDisplayed()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-38-event-details.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
