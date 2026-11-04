package org.cenanaec.android

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import org.junit.Rule
import org.junit.Test

/** Verifies real member Event Details from both existing navigation entry points. */
class CenaMemberEventDetailsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    /** Shows assignments and notes without write controls, and returns to the originating tab. */
    @Test
    fun memberDetailsShowReadOnlyDataAndKeepTheBackOrigin() {
        compose.onNodeWithText("View Details").performClick()
        compose.onNodeWithText("Church Service").assertIsDisplayed()
        compose.onNodeWithText("Assignments").assertIsDisplayed()
        compose.onNodeWithText("Front Entrance").assertIsDisplayed()
        compose.onNodeWithText("Daniel Agyemang").assertIsDisplayed()
        compose.onNodeWithText("Unassigned").assertIsDisplayed()
        compose.onAllNodesWithContentDescription("Available").assertCountEquals(2)
        compose.onNodeWithContentDescription("Unavailable").assertIsDisplayed()
        compose.onNodeWithText("Notes").assertIsDisplayed()
        compose.onNodeWithText("Accept").assertDoesNotExist()
        compose.onNodeWithText("Decline").assertDoesNotExist()
        compose.onNodeWithText("Edit").assertDoesNotExist()
        File(compose.activity.getExternalFilesDir(null), "chu-35-event-details.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Home").assertIsSelected()
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("Prayer Service").performClick()
        compose.onNodeWithText("Prayer Service").assertIsDisplayed()
        compose.onNodeWithText("Sarah Mensah").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Schedule").assertIsSelected()
    }
}
