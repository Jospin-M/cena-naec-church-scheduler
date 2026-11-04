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
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Past").assertIsSelected()
        compose.onNodeWithText("Evening Service").assertIsDisplayed()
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
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Seminar").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("+ New Event").performClick()
        compose.onNodeWithText("New Event").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Upcoming").assertIsSelected()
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
