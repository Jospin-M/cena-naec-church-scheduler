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
import org.cenanaec.ui.settings.CenaSettingsStore
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Verifies the member Settings routes and the preference writes issued through the app host. */
class CenaSettingsFlowTest {
    @get:Rule val compose = createComposeRule()

    /** Opens each new route and verifies that profile edits and preference changes survive a round trip. */
    @Test
    fun memberCanOpenSettingsScreensAndSavePreferences() {
        val values = mutableMapOf<String, String>()
        val store = object : CenaSettingsStore {
            /**
             * Reads a test preference.
             * @param key User-scoped setting name.
             * @return Saved setting, or null for defaults.
             */
            override fun read(key: String): String? = values[key]

            /**
             * Records a write for later assertions.
             * @param key User-scoped setting name.
             * @param value Persisted setting value.
             */
            override fun write(key: String, value: String) {
                values[key] = value
            }
        }
        val dependencies = ClientDependencies.appDemo()
        compose.setContent { App(dependencies, settingsStore = store) }
        compose.onNodeWithText("Settings").performClick()
        capture("chu-47-settings-member")
        compose.onNodeWithText("Account Settings").performClick()
        compose.onNodeWithText("Save Changes").assertIsDisplayed()
        capture("chu-48-account-settings")
        compose.onNodeWithContentDescription("First name").performTextReplacement("Daniela")
        compose.onNodeWithText("Save Changes").performClick()
        compose.onNodeWithText("Changes saved.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Account Settings").performClick()
        compose.onNodeWithText("Daniela").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()

        compose.onNodeWithText("Language").performClick()
        capture("chu-49-language")
        compose.onNodeWithText("Français").performClick().assertIsSelected()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Français", substring = true).assertIsDisplayed()
        compose.onNodeWithText("Language").performClick()
        compose.onNodeWithText("Français").assertIsSelected()
        compose.onNodeWithContentDescription("Back").performClick()

        compose.onNodeWithText("Notifications").performClick()
        capture("chu-50-notifications")
        compose.onNodeWithText("Schedule reminders").assertIsOn().performClick().assertIsOff()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Notifications").performClick()
        compose.onNodeWithText("Schedule reminders").assertIsOff()
        compose.onNodeWithContentDescription("Back").performClick()

        compose.onNodeWithText("Contact Support").performClick()
        compose.onNodeWithText("Send Message").assertIsDisplayed()
        capture("chu-51-contact-support")
        compose.runOnIdle {
            assertEquals("fr", values["language:member-1"])
            assertEquals("14", values["notifications:member-1"])
        }
    }

    /** Verifies that the leader Settings list shows the additional Manage Team entry. */
    @Test
    fun leaderSettingsIncludeTeamManagement() {
        compose.setContent {
            App(ClientDependencies.appDemo(), FakeNavigationSession("leader-1", "worship", TeamRole.LEADER))
        }
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Manage Team").assertIsDisplayed()
        capture("chu-47-settings-leader")
    }

    /**
     * Saves the currently rendered app screen for visual review.
     * @param name File basename in the instrumented app's external files directory.
     */
    private fun capture(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "$name.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
