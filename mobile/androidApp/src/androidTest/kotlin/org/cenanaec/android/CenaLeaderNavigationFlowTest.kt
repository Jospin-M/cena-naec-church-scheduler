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
import org.cenanaec.ui.App
import androidx.compose.runtime.SideEffect
import org.junit.Rule
import org.junit.Test

/** Verifies app-level entry points and Back behavior for leader management. */
class CenaLeaderNavigationFlowTest {
    @get:Rule val compose = createComposeRule()

    /** Opens both Manage Team tabs and returns to Settings while retaining the Schedule tab selection. */
    @Test
    fun leaderNavigatesBetweenTeamManagementAndEvents() {
        val dependencies = ClientDependencies.appDemo()
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        var systemBack: (() -> Unit)? = null
        compose.setContent {
            App(dependencies, leader) { enabled, back ->
                SideEffect { systemBack = back.takeIf { enabled } }
            }
        }
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("Past").performClick().assertIsSelected()
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Manage Team").performClick()
        compose.onNodeWithText("Team Members").assertIsSelected()
        compose.onNodeWithText("Roles").performClick().assertIsSelected()
        compose.onNodeWithText("+ Add Role").assertIsDisplayed()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-46-leader-roles.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Team Members").assertIsSelected()
        compose.onNodeWithText("Roles").performClick().assertIsSelected()
        compose.runOnIdle { checkNotNull(systemBack).invoke() }
        compose.onNodeWithText("Team Members").assertIsSelected()
        compose.runOnIdle { checkNotNull(systemBack).invoke() }
        compose.onNodeWithText("Manage Team").assertIsDisplayed()
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("Past").assertIsSelected()
    }

    /** Role defaults prefill creation, and a cleared assignment affects only the current event. */
    @Test
    fun roleDefaultCanBeClearedForOneEvent() {
        val dependencies = ClientDependencies.appDemo()
        val leader = FakeNavigationSession("leader-1", "worship", TeamRole.LEADER)
        compose.setContent { App(dependencies, leader) }
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Manage Team").performClick()
        compose.onNodeWithText("Roles").performClick()
        compose.onNodeWithText("Front Entrance").performClick()
        compose.onNode(hasText("Unassigned") and hasAnyAncestor(isDialog())).performClick()
        compose.onNode(hasScrollToNodeAction() and hasAnyAncestor(isDialog()))
            .performScrollToNode(hasText("Sam Member"))
        compose.onNodeWithText("Sam Member").performClick()
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Schedule").performClick()
        compose.onNodeWithText("+ New Event").performClick()
        compose.onNodeWithText("Sam Member").performScrollTo().performClick()
        compose.onNodeWithText("Unassigned").performClick()
        compose.onNodeWithText("Sam Member").assertDoesNotExist()
        compose.onNodeWithText("Church Service").performClick()
        compose.onNode(hasText("Tuesday of Impact") and hasAnyAncestor(isPopup())).performClick()
        compose.onNodeWithText("Save").performClick()
        compose.onNodeWithText("Tuesday of Impact").performClick()
        compose.onNodeWithText("No assignments").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("+ New Event").performClick()
        compose.onNodeWithText("Sam Member").assertIsDisplayed()
    }

    /** The member Settings tab cannot open the leader-only Manage Team route. */
    @Test
    fun memberSettingsHideTeamManagement() {
        val dependencies = ClientDependencies.appDemo()
        compose.setContent { App(dependencies) }
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Manage Team").assertDoesNotExist()
    }
}
