package org.cenanaec.android

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.SoftwareKeyboardController
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.TeamMembership
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.shared.repository.TeamRepository
import org.cenanaec.ui.team.CenaManageTeamRoles
import org.cenanaec.ui.team.CenaManageTeam
import org.cenanaec.ui.theme.CenaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Exercises the Manage Team shell and local approvals on Android. */
class CenaManageTeamTest {
    @get:Rule val compose = createComposeRule()

    /** Shows an accessible wheel on each loading tab and paints the Roles underline across its full width. */
    @Test
    fun pendingTeamTabsUseSpinnersAndRolesIndicatorFillsItsTab() {
        val demo = ClientDependencies.appDemo()
        val teams = object : TeamRepository by demo.teams {
            /**
             * Keeps the roster pending until the test screen leaves composition.
             * @param teamId Team being observed.
             * @return An observation that suspends until cancelled without emitting a roster.
             */
            override fun observeMembers(teamId: String): Flow<RepositoryResult<List<TeamMembership>>> =
                flow { awaitCancellation() }
        }
        val dependencies = ClientDependencies(demo.users, teams, demo.events, demo.availability,
            demo.positions, demo.assignments, demo.environment)
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        compose.setContent {
            CenaTheme {
                CenaManageTeam(dependencies, leader, onBack = {}) { CenaManageTeamRoles(dependencies, leader) }
            }
        }
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithContentDescription("Loading team members").assertIsDisplayed()
        compose.onNodeWithText("Loading team members").assertDoesNotExist()
        val roles = compose.onNodeWithText("Roles").performClick().assertIsSelected()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithContentDescription("Loading roles").assertIsDisplayed()
        compose.onNodeWithText("Loading roles").assertDoesNotExist()

        val tab = roles.captureToImage().asAndroidBitmap()
        val bottom = tab.height - 1
        val accent = tab.getPixel(tab.width / 2, bottom)
        assertTrue(Color.red(accent) > Color.green(accent))
        assertEquals(accent, tab.getPixel(2, bottom))
        assertEquals(accent, tab.getPixel(tab.width - 3, bottom))
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "manage-team-roles-loading.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    /** Approves a normalized address, rejects a duplicate, and shows the Roles content on selection. */
    @Test
    fun leaderApprovesEmailAndSwitchesTabs() {
        val dependencies = ClientDependencies.appDemo()
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        var keyboard: SoftwareKeyboardController? = null
        compose.setContent {
            keyboard = LocalSoftwareKeyboardController.current
            CenaTheme {
                CenaManageTeam(dependencies, leader, onBack = {}) {
                    androidx.compose.material3.Text("Roles content")
                }
            }
        }
        compose.onNodeWithText("Team Members").assertIsSelected()
        compose.onNodeWithText("TEAM MEMBERS (8)").assertIsDisplayed()
        compose.onNodeWithText("Sam Member").assertIsDisplayed()
        compose.onNodeWithText("sam@example.com").assertDoesNotExist()
        compose.onNodeWithContentDescription("Email address").performTextInput("New.Person@Example.COM")
        compose.onNodeWithText("Add").performClick()
        compose.runOnIdle { keyboard?.hide() }
        compose.onNodeWithText("new.person@example.com").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Email address").performScrollTo().performTextInput("new.person@example.com")
        compose.onNodeWithText("Add").performClick()
        compose.onNodeWithText("This change conflicts with an existing approval or membership.").assertIsDisplayed()
        compose.runOnIdle { keyboard?.hide() }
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
