package org.cenanaec.android

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import org.junit.Rule
import org.junit.Test

/** Verifies the real Team tab and name search with the demo repository. */
class CenaTeamRosterTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    /** Renders both roles, filters names case-insensitively and keeps the query across tab switches. */
    @Test
    fun teamTabShowsRosterAndKeepsItsSearch() {
        compose.onNodeWithText("Team").performClick().assertIsSelected()
        compose.onNodeWithText("Team Leaders").assertIsDisplayed()
        compose.onNodeWithText("Alex Leader").assertIsDisplayed()
        compose.onNodeWithText("Jamie Lead").assertIsDisplayed()
        compose.onNodeWithText("Team Members (6)").assertIsDisplayed()
        compose.onNodeWithText("Jordan Volunteer").assertIsDisplayed()
        File(compose.activity.getExternalFilesDir(null), "chu-34-roster.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        val search = compose.onNodeWithContentDescription("Search team members")
        search.performTextInput("tAyLoR")
        compose.onNodeWithText("Taylor Volunteer").assertIsDisplayed()
        compose.onNodeWithText("Team Members (1)").assertIsDisplayed()
        compose.onNodeWithText("Alex Leader").assertDoesNotExist()
        search.performTextReplacement("Jamie")
        compose.onNodeWithText("Jamie Lead").assertIsDisplayed()
        compose.onNodeWithText("Team Members (0)").assertIsDisplayed()
        search.performTextReplacement("zzzz")
        compose.onNodeWithText("No matching team members").assertIsDisplayed()
        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithText("Team").performClick()
        compose.onNodeWithText("No matching team members").assertIsDisplayed()
    }
}
