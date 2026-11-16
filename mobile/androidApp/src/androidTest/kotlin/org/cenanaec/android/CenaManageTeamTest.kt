package org.cenanaec.android

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.espresso.Espresso.closeSoftKeyboard
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.ui.team.CenaManageTeam
import org.cenanaec.ui.theme.CenaTheme
import org.junit.Rule
import org.junit.Test

/** Exercises the Manage Team shell and local approvals on Android. */
class CenaManageTeamTest {
    @get:Rule val compose = createComposeRule()

    /** Approves a normalized address, rejects a duplicate, and shows the Roles content on selection. */
    @Test
    fun leaderApprovesEmailAndSwitchesTabs() {
        val dependencies = ClientDependencies.appDemo()
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        compose.setContent {
            CenaTheme {
                CenaManageTeam(dependencies, leader, onBack = {}) {
                    androidx.compose.material3.Text("Roles content")
                }
            }
        }
        compose.onNodeWithText("Team Members").assertIsSelected()
        compose.onNodeWithText("TEAM MEMBERS (8)").assertIsDisplayed()
        compose.onNodeWithText("Daniel Agyemang").assertIsDisplayed()
        compose.onNodeWithText("sam@example.com").assertDoesNotExist()
        compose.onNodeWithContentDescription("Email address").performTextInput("New.Person@Example.COM")
        compose.onNodeWithText("Add").performClick()
        closeSoftKeyboard()
        compose.onNodeWithText("new.person@example.com").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Email address").performScrollTo().performTextInput("new.person@example.com")
        compose.onNodeWithText("Add").performClick()
        compose.onNodeWithText("This change conflicts with an existing approval or membership.").assertIsDisplayed()
        closeSoftKeyboard()
        compose.onNodeWithText("Roles").performClick().assertIsSelected()
        compose.onNodeWithText("Roles content").assertIsDisplayed()
        compose.onNodeWithText("Team Members").performClick().assertIsSelected()
        compose.onNodeWithText("new.person@example.com").performScrollTo().assertIsDisplayed()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-44-manage-team-members.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
