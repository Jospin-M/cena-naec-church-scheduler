package org.cenanaec.android

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import org.junit.Rule
import org.junit.Test

/** Checks the real app launch and Home prototype links using the local repository graph. */
class CenaHomeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    /** Captures the actual launch screen with the source logo, card, upcoming rows and navigation. */
    @Test
    fun capturesHomeFromTheApplicationGraph() {
        compose.onNodeWithContentDescription("CENA | NAEC").assertIsDisplayed()
        compose.onNodeWithText("Good morning, Daniel!").assertDoesNotExist()
        compose.onNodeWithText("NEXT ASSIGNMENT").assertIsDisplayed()
        compose.onNodeWithText("Front Entrance").assertIsDisplayed()
        compose.onNodeWithText("Confirmed").assertIsDisplayed()
        compose.onNodeWithText("Church Service").assertIsDisplayed()
        compose.onNodeWithText("Prayer Service").assertIsDisplayed()
        compose.onNodeWithText("Home").assertIsSelected()
        File(compose.activity.getExternalFilesDir(null), "chu-32-home.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    /** Card and row pass their own event to the guarded route; View all selects Schedule. */
    @Test
    fun homeActionsFollowThePrototypeRoutes() {
        compose.onNodeWithText("View Details").performClick()
        compose.onNodeWithText("Church Service").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Prayer Service").performScrollTo().performClick()
        compose.onNodeWithText("Prayer Service").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("View all").performScrollTo().performClick()
        compose.onAllNodes(isSelected() and hasText("Schedule")).assertCountEquals(1)
        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithText("Front Entrance").assertIsDisplayed()
    }
}
