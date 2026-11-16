package org.cenanaec.android

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.cenanaec.ui.components.CenaPasswordField
import org.cenanaec.ui.components.CenaTextField
import org.cenanaec.ui.theme.CenaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Verifies shared form inputs against Android editing, focus, semantics and rendering. */
class CenaTextFieldsTest {
    @get:Rule
    val compose = createComposeRule()

    /** Verifies Android packages the original eye and every bundled Inter face required by the theme. */
    @Test
    fun androidPackagesEyeAndBundledInterFonts() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        listOf(
            "drawable/auth_password_eye.png",
            "font/inter_regular.ttf",
            "font/inter_medium.ttf",
            "font/inter_semibold.ttf",
            "font/inter_bold.ttf",
        ).forEach { path ->
            assets.open("composeResources/org.cenanaec.ui.resources/$path").use {
                assertTrue("Missing or empty theme asset: $path", it.read() >= 0)
            }
        }
    }

    /** Verifies the Authentication fields retain 48dp height without adding above-field captions. */
    @Test
    fun authenticationFieldsKeepSourceGeometryAndAccessibleNames() {
        compose.setContent {
            CenaTheme {
                Column(Modifier.width(345.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    CenaTextField("", {}, "Email address")
                    CenaPasswordField("", {}, "Password", false, {}, "Show password", "Hide password")
                }
            }
        }
        compose.onNodeWithContentDescription("Email address").assertHeightIsEqualTo(48.dp)
        compose.onNodeWithContentDescription("Password").assertHeightIsEqualTo(48.dp)
        compose.onRoot().assertHeightIsEqualTo(110.dp)
    }

    /** Captures the empty Sign In input pair at its exact source width and 14dp vertical gap. */
    @Test
    fun captureAuthenticationFieldReference() {
        compose.setContent {
            CenaTheme {
                Surface {
                    Column(Modifier.width(345.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        CenaTextField("", {}, "Email address")
                        CenaPasswordField("", {}, "Password", false, {}, "Show password", "Hide password")
                    }
                }
            }
        }
        compose.waitForIdle()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-26-auth-fields.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    /** Verifies edits preserve whitespace and caller-owned replacement values immediately render. */
    @Test
    fun editsAndProgrammaticValuesRemainCallerOwned() {
        val value = mutableStateOf("")
        compose.setContent {
            CenaTheme { CenaTextField(value.value, { value.value = it }, "Name", placeholder = "Your name") }
        }
        compose.onNodeWithContentDescription("Name").performTextInput(" Sarah ")
        compose.runOnIdle { assertEquals(" Sarah ", value.value) }
        compose.runOnIdle { value.value = "Daniel" }
        compose.onNodeWithContentDescription("Name").assertTextEquals("Daniel")
        compose.onNodeWithText("Your name").assertDoesNotExist()
    }

    /** Verifies validation replaces guidance, exposes error semantics and clears with caller state. */
    @Test
    fun validationMessageReplacesHelperAndClearsAccessibly() {
        val error = mutableStateOf<String?>(null)
        compose.setContent {
            CenaTheme { CenaTextField("", {}, "Email", helperText = "Use your email", errorText = error.value) }
        }
        compose.onNodeWithText("Use your email").assertExists()
        compose.runOnIdle { error.value = "Enter a valid email" }
        compose.onNodeWithText("Use your email").assertDoesNotExist()
        compose.onNodeWithText("Enter a valid email").assertExists()
        compose.onNodeWithContentDescription("Email")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Enter a valid email"))
        compose.runOnIdle { error.value = " " }
        compose.onNodeWithContentDescription("Email").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
        compose.onNodeWithText("Use your email").assertExists()
    }

    /** Verifies explicit focus requests, default IME Next traversal and caller-owned Done submission. */
    @Test
    fun focusAndImeActionsFollowTheFormOrder() {
        val first = FocusRequester()
        var submissions = 0
        compose.setContent {
            val focus = LocalFocusManager.current
            CenaTheme {
                Column {
                    CenaTextField("", {}, "First", Modifier.focusRequester(first), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next))
                    CenaTextField("", {}, "Disabled", enabled = false)
                    CenaTextField(
                        "", {}, "Last",
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submissions++; focus.clearFocus() }),
                    )
                }
            }
        }
        compose.onNodeWithContentDescription("First").assertIsNotFocused()
        compose.runOnIdle { first.requestFocus() }
        compose.onNodeWithContentDescription("First").assertIsFocused().performImeAction()
        compose.onNodeWithContentDescription("Disabled").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Focused))
        compose.onNodeWithContentDescription("Last").assertIsFocused().performImeAction()
        compose.runOnIdle { assertEquals(1, submissions) }
        compose.onNodeWithContentDescription("Last").assertIsNotFocused()
    }

    /** Verifies disabled inputs reject focus and read-only fields retain focus without accepting keys. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun disabledAndReadOnlyFieldsDoNotEmitEdits() {
        var edits = 0
        compose.setContent {
            CenaTheme {
                Column {
                    CenaTextField("Fixed", { edits++ }, "Disabled", enabled = false)
                    CenaTextField("Fixed", { edits++ }, "Read only", readOnly = true)
                }
            }
        }
        compose.onNodeWithContentDescription("Disabled").assertIsNotEnabled().performClick()
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Focused))
        compose.onNodeWithContentDescription("Read only").performClick().assertIsFocused()
            .performKeyInput { keyDown(Key.A); keyUp(Key.A) }.assertTextEquals("Fixed")
        compose.runOnIdle { assertEquals(0, edits) }
    }

    /** Verifies masking/reveal are hoisted without value edits and disabled reveal suppresses callbacks. */
    @Test
    fun passwordVisibilityChangesWithoutEditingTheValue() {
        val visible = mutableStateOf(false)
        val enabled = mutableStateOf(true)
        var edits = 0
        compose.setContent {
            CenaTheme {
                CenaPasswordField(
                    "secret", { edits++ }, "Password", visible.value, { visible.value = it },
                    "Show password", "Hide password", enabled = enabled.value,
                )
            }
        }
        compose.onNodeWithContentDescription("Password").assert(SemanticsMatcher.expectValue(SemanticsProperties.Password, Unit))
        compose.onNodeWithContentDescription("Show password").performClick()
        compose.onNodeWithContentDescription("Password").assertTextEquals("secret")
        compose.onNodeWithContentDescription("Hide password").performClick()
        compose.runOnIdle { enabled.value = false }
        compose.onNodeWithContentDescription("Show password").assertIsNotEnabled().performClick()
        compose.runOnIdle { assertEquals(false, visible.value); assertEquals(0, edits) }
    }

    /** Verifies multiline input at double font scale grows while preserving its entire editable value. */
    @Test
    fun multilineTextGrowsAtLargeFontScale() {
        val notes = "First line\nSecond line\nThird line"
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                CenaTheme {
                    CenaTextField(notes, {}, "Notes", Modifier.width(240.dp), singleLine = false)
                }
            }
        }
        compose.onNodeWithContentDescription("Notes").assertTextEquals(notes).assertHeightIsAtLeast(100.dp)
    }

    /** Captures a test-only gallery of plain, icon, password, validation, disabled and multiline fields. */
    @Test
    fun captureFormFieldGallery() {
        compose.setContent {
            CenaTheme {
                Surface {
                    Column(Modifier.width(393.dp).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("Authentication fields", style = CenaTheme.typography.screenHeader)
                        CenaTextField("", {}, "Email address")
                        CenaPasswordField("", {}, "Password", false, {}, "Show password", "Hide password")
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CenaTextField("", {}, "First name", Modifier.weight(1f))
                            CenaTextField("", {}, "Last name", Modifier.weight(1f))
                        }
                        CenaTextField("", {}, "Email address", minHeight = CenaTheme.dimensions.resetFieldHeight)
                        Text("Validation and disabled states", style = CenaTheme.typography.screenHeader)
                        CenaTextField("invalid", {}, "Email address", errorText = "Enter a valid email address")
                        CenaTextField("Assigned by your leader", {}, "Team", enabled = false)
                        CenaTextField("Sunday service\nBring your music stand", {}, "Notes", singleLine = false)
                    }
                }
            }
        }
        compose.waitForIdle()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-26-form-fields.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
