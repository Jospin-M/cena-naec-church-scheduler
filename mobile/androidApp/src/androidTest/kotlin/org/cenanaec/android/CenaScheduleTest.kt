package org.cenanaec.android

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import org.junit.Rule
import org.junit.Test

/** Exercises My Schedule through the actual app navigation and repository graph. */
class CenaScheduleTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    /** Verifies availability persists across navigation, can be cleared, and Past can be selected. */
    @Test
    fun scheduleAvailabilityAndTabsWorkThroughTheApp() {
        compose.onNodeWithText("View all").performClick()
        compose.onNodeWithText("Upcoming").assertIsSelected()
        compose.onAllNodesWithText("Pending").assertCountEquals(3)
        File(compose.activity.getExternalFilesDir(null), "chu-33-schedule.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onAllNodesWithText("Pending")[0].performClick()
        compose.onNodeWithText("Unavailable").performClick()
        compose.onNodeWithText("Unavailable").assertIsDisplayed()
        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithText("Unavailable").assertIsDisplayed()
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("Unavailable").assertIsDisplayed().performClick()
        compose.onNode(hasText("Pending") and hasAnyAncestor(isPopup())).performClick()
        compose.onAllNodesWithText("Pending").assertCountEquals(3)
        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithText("Pending").assertIsDisplayed()
        compose.onNodeWithText("Schedule").performClick()
        compose.onAllNodesWithText("Pending")[0].performClick()
        compose.onNode(hasText("Available") and hasAnyAncestor(isPopup())).performClick()
        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithText("Confirmed").assertIsDisplayed()
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("Prayer Service").performClick()
        compose.onNodeWithText("Prayer Service").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Past").performClick().assertIsSelected()
        compose.onNodeWithText("No past assignments").assertIsDisplayed()
    }
}
