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
import org.cenanaec.ui.theme.CenaTheme
import org.cenanaec.ui.team.CenaManageTeamRoles
import org.junit.Rule
import org.junit.Test

/** Exercises the Roles content and its local position writes. */
class CenaManageTeamRolesTest {
    @get:Rule val compose = createComposeRule()

    /** Displays live membership counts and adds, renames and removes an unused event role. */
    @Test
    fun leaderManagesEventRoles() {
        val dependencies = ClientDependencies.appDemo()
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        compose.setContent { CenaTheme { CenaManageTeamRoles(dependencies, leader) } }
        compose.onNodeWithText("Team Leader").assertIsDisplayed()
        compose.onNodeWithText("2 members").assertIsDisplayed()
        compose.onNodeWithText("Front Entrance").assertIsDisplayed()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-45-team-roles.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithText("+ Add Role").performClick()
        compose.onNodeWithContentDescription("Role name").performTextInput("Sound")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Sound").performClick()
        compose.onNodeWithContentDescription("Role name").performTextReplacement("Audio")
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Audio").performClick()
        compose.onNodeWithText("Remove").performClick()
        compose.onNodeWithText("Remove").performClick()
        compose.onNodeWithText("Audio").assertDoesNotExist()
    }
}
