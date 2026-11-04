package org.cenanaec.android

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

/** Exercises member navigation through the installed Android app. */
class CenaMemberNavigationFlowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    /** Switches between real member screens and checks that system Back restores the originating tab. */
    @Test
    fun memberTabsAndSystemBackPreserveTheOrigin() {
        compose.onNodeWithText("Home").assertIsSelected()
        compose.onNodeWithText("View Details").performClick()
        compose.onNodeWithText("Assignments").assertIsDisplayed()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Home").assertIsSelected()

        compose.onNodeWithText("View all").performClick()
        compose.onNodeWithText("Schedule").assertIsSelected()
        compose.onNodeWithText("Prayer Service").performClick()
        compose.onNodeWithText("Assignments").assertIsDisplayed()
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText("Schedule").assertIsSelected()
        compose.onNodeWithText("Past").performClick()

        compose.onNodeWithText("Team").performClick().assertIsSelected()
        compose.onNodeWithText("Team Leaders").assertIsDisplayed()
        compose.onNodeWithText("Home").performClick().assertIsSelected()
        compose.onNodeWithText("NEXT ASSIGNMENT").assertIsDisplayed()
        compose.onNodeWithText("Schedule").performClick().assertIsSelected()
        compose.onNodeWithText("Past").assertIsSelected()
    }
}
