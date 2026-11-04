package org.cenanaec.android

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.AssignmentResponse
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.ui.App
import org.junit.Rule
import org.junit.Test

/** Verifies that leaders see the stored responses on Event Details. */
class CenaAssignmentResponseTest {
    @get:Rule val compose = createComposeRule()

    /**
     * Checks both response marks, leaves pending and unassigned rows unmarked, and verifies that
     * a new response updates the row even when the member's availability has not changed.
     */
    @Test
    fun leaderSeesLiveAssignmentResponses() {
        val dependencies = ClientDependencies.appDemo()
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        compose.setContent { App(dependencies, session = leader) }
        compose.onNodeWithText("Events").performClick()
        compose.onAllNodesWithText("Church Service").onFirst().performClick()

        compose.onAllNodesWithContentDescription("Accepted").assertCountEquals(1)
        compose.onAllNodesWithContentDescription("Declined").assertCountEquals(1)
        compose.onNodeWithContentDescription("Available").assertDoesNotExist()
        compose.onNodeWithContentDescription("Unavailable").assertDoesNotExist()
        compose.onNodeWithText("Sarah Mensah").assertIsDisplayed()
        compose.onNodeWithText("Unassigned").assertIsDisplayed()

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-42-member-responses.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }

        runBlocking {
            check(dependencies.assignments.respond("assignment-1", "member-1", AssignmentResponse.DECLINED)
                is RepositoryResult.Success)
        }
        compose.onNodeWithContentDescription("Accepted").assertDoesNotExist()
        compose.onAllNodesWithContentDescription("Declined").assertCountEquals(2)
    }
}
