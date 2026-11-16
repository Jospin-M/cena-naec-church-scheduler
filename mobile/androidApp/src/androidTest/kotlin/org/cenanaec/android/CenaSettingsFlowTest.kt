package org.cenanaec.android

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.model.User
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.shared.repository.UserRepository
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
        compose.onNodeWithText("Changes saved.").assertDoesNotExist()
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

    /** Formats the area code as it is entered and saves the chosen country with the profile. */
    @Test
    fun accountFormatsAreaCodeAndSavesCountrySelection() {
        val dependencies = ClientDependencies.appDemo()
        compose.setContent { App(dependencies) }
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Account Settings").performClick()
        val phone = compose.onNodeWithContentDescription("Phone number")
        phone.performTextReplacement("780")
        phone.assertTextContains("(780)")
        phone.performTextReplacement("780555019612")
        phone.assertTextContains("(780) 555-0196")
        compose.onNodeWithContentDescription("Country code: Canada +1").performClick()
        compose.onNode(isDialog()).assertDoesNotExist()
        capture("account-country-picker")
        compose.onNodeWithContentDescription("Search countries or codes").performTextInput("Franc")
        compose.onNodeWithText("France").assertIsDisplayed()
        compose.onNodeWithText("+33").assertIsDisplayed()
        compose.onNodeWithText("France").performClick()
        compose.onNodeWithContentDescription("Country code: France +33").assertIsDisplayed()
        compose.onNodeWithText("Save Changes").performClick()
        compose.onNodeWithText("Changes saved.").assertDoesNotExist()
        val saved = runBlocking { dependencies.users.getUser("member-1") } as RepositoryResult.Success
        assertEquals("FR", saved.value.phoneRegion)
        assertEquals("7805550196", saved.value.phoneNumber?.filter(Char::isDigit))
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Account Settings").performClick()
        compose.onNodeWithContentDescription("Country code: France +33").assertIsDisplayed()
    }

    /** Shows progress for suspended profile reads and writes, then restores the save action silently. */
    @Test
    fun accountShowsProgressWhileLoadingAndSaving() {
        val demo = ClientDependencies.appDemo()
        val load = CompletableDeferred<Unit>()
        val save = CompletableDeferred<Unit>()
        val users = object : UserRepository by demo.users {
            /**
             * Waits for the test before collecting the actual profile flow.
             * @param id Profile identity requested by the screen.
             * @return Profile updates after the test releases the read.
             */
            override fun observeUser(id: String): Flow<RepositoryResult<User>> = flow {
                load.await()
                emitAll(demo.users.observeUser(id))
            }

            /**
             * Suspends the real save until the test has checked the button.
             * @param user Updated profile snapshot.
             * @return Result from the underlying in-memory repository.
             */
            override suspend fun saveUser(user: User): RepositoryResult<User> {
                save.await()
                return demo.users.saveUser(user)
            }
        }
        val dependencies = ClientDependencies(users, demo.teams, demo.events, demo.availability,
            demo.positions, demo.assignments, demo.environment)
        compose.setContent { App(dependencies) }
        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Account Settings").performClick()
        compose.onNodeWithContentDescription("Loading account information").assertIsDisplayed()
        compose.onNodeWithText("Loading profile…").assertDoesNotExist()
        capture("account-loading-progress")
        compose.runOnIdle { load.complete(Unit) }
        compose.onNodeWithText("Save Changes").assertIsEnabled().performClick()
        compose.onNodeWithContentDescription("Saving changes").assertIsDisplayed().assertIsNotEnabled()
        capture("account-saving-progress")
        compose.runOnIdle { save.complete(Unit) }
        compose.onNodeWithText("Save Changes").assertIsEnabled()
        compose.onNodeWithText("Changes saved.").assertDoesNotExist()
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
