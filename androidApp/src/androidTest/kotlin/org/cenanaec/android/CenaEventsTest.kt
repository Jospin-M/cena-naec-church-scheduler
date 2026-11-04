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
import org.cenanaec.ui.App
import org.junit.Rule
import org.junit.Test

/** Exercises the Events tab through the shared application navigation. */
class CenaEventsTest {
    @get:Rule val compose = createComposeRule()

    /** Members can open a past published event and retain Past on return, with drafts hidden. */
    @Test
    fun memberSeesPublishedEventsAndReturnsToPast() {
        val dependencies = ClientDependencies.appDemo()
        compose.setContent { App(dependencies) }
        compose.onNodeWithText("Events").performClick().assertIsSelected()
        compose.onNodeWithText("Upcoming").assertIsSelected()
        compose.onNodeWithText("Prayer Service").assertIsDisplayed()
        compose.onNodeWithText("Seminar").assertDoesNotExist()
        compose.onNodeWithText("+ New Event").assertDoesNotExist()
        compose.onNodeWithText("Past").performClick().assertIsSelected()
        compose.onNodeWithText("Prayer Service").assertDoesNotExist()
        compose.onNodeWithText("Evening Service").performClick()
        compose.onNodeWithText("Publish").assertDoesNotExist()
        compose.onNodeWithText("Unpublish").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Past").assertIsSelected()
        compose.onNodeWithText("Evening Service").assertIsDisplayed()
    }

    /** Publishes a draft and returns it to draft, updating the available action and event list. */
    @Test
    fun leaderCanPublishAndUnpublishAnEvent() {
        val dependencies = ClientDependencies.appDemo()
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Events").performClick()
        compose.onNodeWithText("Seminar").performClick()
        compose.onNodeWithText("Unpublish").assertIsNotEnabled()
        compose.onNodeWithText("Publish").performScrollTo().performClick()
        compose.onNodeWithText("Publish").assertIsNotEnabled()
        compose.onNodeWithText("Unpublish").assertIsEnabled()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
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
        compose.onNodeWithText("Events").performClick()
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
        compose.onNodeWithText("Events").performClick()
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

    /** Rejects a reversed interval, then saves the corrected draft and its selected member together. */
    @Test
    fun leaderCreatesDraftAfterCorrectingEventTimes() {
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        val dependencies = ClientDependencies.appDemo()
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Events").performClick()
        compose.onNodeWithText("+ New Event").performClick()
        compose.onAllNodesWithText("Select member").onFirst().performScrollTo().performClick()
        compose.onNodeWithText("Daniel Agyemang").performClick()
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
        compose.onNodeWithText("Daniel Agyemang").assertIsDisplayed()
    }

    /** Shows the leader a published occurrence's notes, assigned members and open positions. */
    @Test
    fun leaderDetailsShowPublishedEventAndAssignments() {
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        val dependencies = ClientDependencies.appDemo()
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Events").performClick()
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
