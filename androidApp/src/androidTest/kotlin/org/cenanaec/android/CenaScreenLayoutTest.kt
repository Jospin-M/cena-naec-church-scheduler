package org.cenanaec.android

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Density
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.ui.layout.*
import org.cenanaec.ui.navigation.*
import org.cenanaec.ui.theme.CenaTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Verifies layout conventions with actual Compose scrolling, insets and interaction. */
class CenaScreenLayoutTest {
    @get:Rule val compose = createComposeRule()
    private val labels = CenaNavigationLabels("Home", "Schedule", "Events", "Team", "Settings")

    /** Body gutters do not affect the pinned bars, and the last form row can scroll fully into view. */
    @Test
    fun formBodyScrollsBetweenFixedBars() {
        compose.setContent {
            CenaTheme {
                CenaScreen(
                    contentPadding = CenaScreenPadding.Home,
                    windowInsets = WindowInsets(0),
                    topBar = { Text("Header", Modifier.fillMaxWidth().height(48.dp).testTag("header")) },
                    footer = { Text("Footer", Modifier.fillMaxWidth().height(48.dp).testTag("footer")) },
                ) {
                    repeat(35) { Text("Field ${it + 1}", Modifier.fillMaxWidth().height(52.dp)) }
                }
            }
        }
        val header = compose.onNodeWithTag("header").fetchSemanticsNode().boundsInRoot
        val footer = compose.onNodeWithTag("footer").fetchSemanticsNode().boundsInRoot
        val first = compose.onNodeWithText("Field 1").fetchSemanticsNode().boundsInRoot
        val density = compose.density.density
        assertEquals(16 * density, first.left, 1f)
        assertEquals(header.bottom + 6 * density, first.top, 1f)
        compose.onNodeWithText("Field 35").performScrollTo().assertIsDisplayed()
        assertEquals(header, compose.onNodeWithTag("header").fetchSemanticsNode().boundsInRoot)
        assertEquals(footer, compose.onNodeWithTag("footer").fetchSemanticsNode().boundsInRoot)
        assertTrue(compose.onNodeWithText("Field 35").fetchSemanticsNode().boundsInRoot.bottom <= footer.top)
    }

    /** Lazy list position survives leaving and returning to a tab through the real navigation host. */
    @Test
    fun lazyScreenRetainsPositionAcrossTabs() {
        val navigation = CenaNavigationState(FakeNavigationSession("member-1", "worship"))
        compose.setContent {
            CenaTheme {
                CenaNavigationHost(navigation, labels, windowInsets = WindowInsets(0)) { entry ->
                    val destination = (entry.route as CenaRoute.Root).destination
                    CenaLazyScreen(windowInsets = WindowInsets(0)) {
                        items((0..99).toList(), key = { it }) {
                            Text("${destination.name} row $it", Modifier.height(56.dp))
                        }
                    }
                }
            }
        }
        compose.onNode(hasScrollAction()).performScrollToIndex(65)
        compose.onNodeWithText("Home row 65").assertIsDisplayed()
        compose.onNodeWithText("Events").performClick()
        compose.onNodeWithText("Events row 0").assertIsDisplayed()
        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithText("Home row 65").assertIsDisplayed()
        compose.onNodeWithText("Home row 0").assertDoesNotExist()
    }

    /** A root bar reserves the bottom inset once; a nested screen reserves it when no bar is present. */
    @Test
    fun navigationHostReservesBottomInsetExactlyOnce() {
        val navigation = CenaNavigationState(FakeNavigationSession("member-1", "worship"))
        navigation.selectTab(CenaDestination.Settings)
        val insets = WindowInsets(top = 19, bottom = 27)
        compose.setContent {
            CenaTheme {
                CenaNavigationHost(navigation, labels, windowInsets = insets) {
                    CenaScreen(
                        windowInsets = insets,
                        topBar = { Text("Header", Modifier.height(48.dp).testTag("header")) },
                        footer = { Text("Footer", Modifier.height(48.dp).testTag("footer")) },
                    ) { Text("Content") }
                }
            }
        }
        val rootBottom = compose.onRoot().fetchSemanticsNode().boundsInRoot.bottom
        assertEquals(19f, compose.onNodeWithTag("header").fetchSemanticsNode().boundsInRoot.top, 1f)
        val rootFooter = compose.onNodeWithTag("footer").fetchSemanticsNode().boundsInRoot.bottom
        assertEquals(27f + 73 * compose.density.density, rootBottom - rootFooter, 1f)
        compose.runOnIdle { navigation.openSettings(CenaSettingsDestination.Account) }
        val nestedFooter = compose.onNodeWithTag("footer").fetchSemanticsNode().boundsInRoot.bottom
        assertEquals(27f, rootBottom - nestedFooter, 1f)
    }

    /** App bars keep source baseline sizes, localized button actions and disabled Save behavior. */
    @Test
    fun capturesSourceBarVariantsAndChecksActions() {
        var backCalls = 0
        var editCalls = 0
        var cancelCalls = 0
        var saveCalls = 0
        val saveEnabled = mutableStateOf(true)
        compose.setContent {
            CenaTheme {
                Surface {
                    BarGallery(
                        back = { backCalls++ },
                        edit = { editCalls++ },
                        cancel = { cancelCalls++ },
                        save = { saveCalls++ },
                        saveEnabled = saveEnabled.value,
                    )
                }
            }
        }
        compose.onNodeWithTag("detail").assertHeightIsEqualTo(52.dp)
        compose.onNodeWithTag("account").assertHeightIsEqualTo(48.dp)
        compose.onNodeWithTag("preferences").assertHeightIsEqualTo(56.dp)
        compose.onNodeWithTag("editor").assertHeightIsEqualTo(53.dp)
        compose.onNodeWithTag("events").assertHeightIsEqualTo(62.dp)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-30-app-bars.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        compose.onNodeWithContentDescription("Back from details").performClick()
        compose.onNodeWithText("Edit").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Save").performClick()
        compose.runOnIdle {
            assertEquals(1, backCalls)
            assertEquals(1, editCalls)
            assertEquals(1, cancelCalls)
            assertEquals(1, saveCalls)
            saveEnabled.value = false
        }
        compose.onNodeWithText("Save").assertIsNotEnabled()
    }

    /** Narrow screens and large translated text grow the header without overlapping either action. */
    @Test
    fun narrowEditorBarKeepsLargeLocalizedActionsSeparate() {
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                CenaTheme {
                    CenaEditorAppBar("Événement à modifier", CenaBarAction("Annuler", {}),
                        CenaBarAction("Enregistrer", {}), Modifier.width(300.dp).testTag("editor"))
                }
            }
        }
        compose.onNodeWithTag("editor").assertHeightIsAtLeast(60.dp)
        val title = compose.onNodeWithText("Événement à modifier").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val cancel = compose.onNodeWithText("Annuler").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val save = compose.onNodeWithText("Enregistrer").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(cancel.right <= title.left && title.right <= save.left)
    }

    /**
     * Composes the real bars at the Figma reference width without implementing product screens.
     * @param back Records the detail Back activation.
     * @param edit Records the optional Edit activation.
     * @param cancel Records the editor Cancel activation.
     * @param save Records Save if enabled.
     * @param saveEnabled Availability toggled by the test to verify disabled semantics.
     */
    @Composable
    private fun BarGallery(back: () -> Unit, edit: () -> Unit, cancel: () -> Unit, save: () -> Unit, saveEnabled: Boolean) {
        Column(Modifier.width(393.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            CenaBackAppBar(CenaBarAction("Back from details", back), CenaBackBarStyle.EventDetails,
                Modifier.testTag("detail"), trailingAction = CenaBarAction("Edit", edit))
            CenaBackAppBar(CenaBarAction("Back from account", {}), CenaBackBarStyle.Account,
                Modifier.testTag("account"), title = "Account Settings")
            CenaBackAppBar(CenaBarAction("Back from language", {}), CenaBackBarStyle.Preferences,
                Modifier.testTag("preferences"), title = "Language")
            CenaEditorAppBar("Create Event", CenaBarAction("Cancel", cancel), CenaBarAction("Save", save, enabled = saveEnabled),
                Modifier.testTag("editor"))
            CenaEventsAppBar(Modifier.testTag("events"))
        }
    }
}
