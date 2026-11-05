package org.cenanaec.android

import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateOf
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

/** Verifies that Event Details marks the member's explicit event-specific availability. */
class CenaAssignmentResponseTest {
    @get:Rule val compose = createComposeRule()

    /**
     * Exercises both choices through Schedule, then checks that a leader sees the same indicator.
     */
    @Test
    fun membersAndLeadersSeeExplicitAvailabilityOnly() {
        val dependencies = ClientDependencies.appDemo()
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        val session = mutableStateOf(FakeNavigationSession("member-1", "worship"))
        compose.setContent { App(dependencies, session = session.value) }
        compose.onNodeWithText("Schedule").performClick()
        compose.onAllNodesWithText("Church Service").onFirst().performClick()
        compose.onNodeWithContentDescription("Available").assertDoesNotExist()
        compose.onNodeWithContentDescription("Unavailable").assertDoesNotExist()
        compose.onNodeWithText("Unassigned").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onAllNodesWithText("Pending").onFirst().performClick()
        compose.onNodeWithText("Unavailable").performClick()
        compose.onAllNodesWithText("Church Service").onFirst().performClick()
        compose.onNodeWithContentDescription("Unavailable").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Unavailable").performClick()
        compose.onNode(hasText("Available") and hasAnyAncestor(isPopup())).performClick()

        compose.runOnIdle { session.value = leader }
        compose.onNodeWithText("Schedule").performClick()
        compose.onAllNodesWithText("Church Service").onFirst().performClick()
        compose.onAllNodesWithContentDescription("Available").assertCountEquals(1)
        compose.onNodeWithContentDescription("Unavailable").assertDoesNotExist()

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-42-member-responses.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
