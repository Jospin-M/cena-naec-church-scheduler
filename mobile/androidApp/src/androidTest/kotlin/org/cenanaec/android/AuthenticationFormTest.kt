package org.cenanaec.android

import android.graphics.Bitmap
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import org.cenanaec.ui.AuthenticationForm
import org.cenanaec.ui.AuthenticationRequest
import org.cenanaec.ui.AuthenticationScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Exercises the shared authentication layouts and verifies the UI's submitted values on Android. */
class AuthenticationFormTest {
    @get:Rule
    val compose = createComposeRule()

    /** Empty input is rejected, a valid sign-in submits once, and the password is cleared afterwards. */
    @Test
    fun signInValidatesAndClearsThePassword() {
        val requests = mount(AuthenticationScreen.SignIn)
        compose.onNodeWithText("Sign In").performClick()
        compose.onNodeWithText("Enter a valid email address.").assertExists()
        assertTrue(requests.isEmpty())
        enter("Email address", "alex@example.test")
        enter("Password", "example-password")
        compose.onNodeWithContentDescription("Show password").performClick()
        compose.onNodeWithContentDescription("Hide password").assertExists()
        compose.onNodeWithText("Sign In").performClick()
        compose.runOnIdle {
            val request = requests.single() as AuthenticationRequest.SignIn
            assertEquals("alex@example.test", request.email)
            assertEquals("example-password", request.password)
        }
        compose.onNodeWithContentDescription("Show password").assertExists()
        compose.onNodeWithText("Sign In").performClick()
        compose.onNodeWithText("Enter your password.").assertExists()
    }

    /** The Google button emits its own browser action without requiring a password or email. */
    @Test
    fun googleUsesItsOwnAction() {
        val requests = mount(AuthenticationScreen.SignIn)
        compose.onNodeWithText("Continue with Google").performClick()
        compose.runOnIdle { assertEquals(AuthenticationRequest.Google, requests.single()) }
    }

    /** The sign-up link routes to the profile form and submits the Canadian number in international format. */
    @Test
    fun signUpCollectsProfileAndCanReturnToSignIn() {
        val requests = mount(AuthenticationScreen.SignIn)
        compose.onNodeWithText("Sign up").performClick()
        compose.onNodeWithText("Create your account").assertExists()
        enter("First name", "Alex")
        enter("Last name", "Lee")
        enter("Email address", "alex@example.test")
        enter("Phone number", "7805550196")
        enter("Password", "example-password")
        compose.onNodeWithText("Create account").performClick()
        compose.runOnIdle {
            val request = requests.single() as AuthenticationRequest.SignUp
            assertEquals("+17805550196", request.phone)
            assertEquals("Alex", request.firstName)
            assertEquals("Lee", request.lastName)
        }
        compose.onNodeWithText("Sign in").performClick()
        compose.onNodeWithText("Welcome back").assertExists()
    }

    /** Recovery retains the sign-in address and submits only an email for code delivery. */
    @Test
    fun recoveryCarriesOverEmailAndReturnsToSignIn() {
        val requests = mount(AuthenticationScreen.SignIn)
        enter("Email address", "alex@example.test")
        compose.onNodeWithText("Forgot password?").performClick()
        compose.onNodeWithText("Reset your password").assertExists()
        compose.onNodeWithText("Send reset code").performClick()
        compose.runOnIdle {
            assertEquals("alex@example.test", (requests.single() as AuthenticationRequest.Recovery).email)
        }
        compose.onNodeWithContentDescription("Back to sign in").performClick()
        compose.onNodeWithText("Welcome back").assertExists()
    }

    /** Mismatched credentials never leave the new-password form. */
    @Test
    fun passwordResetRequiresMatchingConfirmation() {
        val requests = mount(AuthenticationScreen.NewPassword)
        enter("New password", "valid-example")
        enter("Confirm password", "different-example")
        compose.onNodeWithText("Reset password").performClick()
        compose.onNodeWithText("The passwords don’t match.").assertExists()
        assertTrue(requests.isEmpty())
    }

    /** Busy and error states remain accessible and do not allow a second submission. */
    @Test
    fun busyFormDisablesCompetingActionsAndPresentsStatus() {
        compose.setContent {
            AuthenticationForm(AuthenticationScreen.SignIn, "", true, "Waiting for sign-in", { _, _ -> }, {})
        }
        compose.onNodeWithText("Sign In").assertIsNotEnabled()
        compose.onNodeWithText("Continue with Google").assertIsNotEnabled()
        compose.onNodeWithText("Waiting for sign-in").assertExists()
    }

    /** Captures the three Figma-backed forms in their empty state using Android rendering. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun captureFigmaAuthenticationScreens() {
        mount(AuthenticationScreen.SignIn)
        capture("sign-in")
        compose.onNodeWithText("Sign up").performClick()
        capture("sign-up")
        compose.onNodeWithText("Sign in").performClick()
        compose.onNodeWithText("Forgot password?").performClick()
        capture("recovery")
    }

    /**
     * Renders a form with local navigation and a capture list rather than sending provider requests.
     * @param start First screen in the fixture.
     * @return Requests emitted by the form, read after the Compose UI becomes idle.
     */
    private fun mount(start: AuthenticationScreen): List<AuthenticationRequest> {
        val screen = mutableStateOf(start)
        val email = mutableStateOf("")
        val requests = mutableListOf<AuthenticationRequest>()
        compose.setContent {
            AuthenticationForm(screen.value, email.value, false, null, { destination, address ->
                screen.value = destination
                email.value = address
            }, { requests += it })
        }
        return requests
    }

    /**
     * Enters text in a field by its stable accessibility label.
     * @param label Accessible field name from the authentication screen.
     * @param text Test input.
     */
    private fun enter(label: String, text: String) {
        compose.onNodeWithContentDescription(label).performTextInput(text)
    }

    /**
     * Saves an image of the current Compose content to the test app's external files directory.
     * @param name Short screenshot label used by the capture test.
     */
    @OptIn(ExperimentalTestApi::class)
    private fun capture(name: String) {
        val directory = checkNotNull(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null))
        File(directory, "auth-$name.png").outputStream().use {
            assertTrue(compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }
}
