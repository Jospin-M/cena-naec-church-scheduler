package org.cenanaec.android

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.cenanaec.ui.navigation.CenaBottomNavigation
import org.cenanaec.ui.navigation.CenaDestination
import org.cenanaec.ui.navigation.CenaNavigationLabels
import org.cenanaec.ui.theme.CenaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Exercises the real shared navigation bar's source variants, typed selection, semantics and insets. */
class CenaBottomNavigationTest {
    @get:Rule
    val compose = createComposeRule()
    private val labels = CenaNavigationLabels("Home", "Schedule", "Team", "Settings")
    private val tabMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)

    /** Pointer taps on the label and column padding do nothing, while tapping the icon selects the tab. */
    @Test
    fun onlyIconBoundsRespondToPointerTaps() {
        val selected = mutableStateOf(CenaDestination.Home)
        compose.setContent {
            CenaTheme {
                CenaBottomNavigation(selected.value, labels, { selected.value = it }, Modifier.width(393.dp), WindowInsets(0))
            }
        }
        val schedule = compose.onNodeWithText("Schedule")
        schedule.performTouchInput { click(Offset(center.x, height * 0.75f)) }
        compose.runOnIdle { assertEquals(CenaDestination.Home, selected.value) }
        schedule.performTouchInput { click(Offset(center.x, height - 3f)) }
        compose.runOnIdle { assertEquals(CenaDestination.Home, selected.value) }
        schedule.performTouchInput { click(Offset(2f, height / 3f)) }
        compose.runOnIdle { assertEquals(CenaDestination.Home, selected.value) }
        schedule.performTouchInput { click(Offset(center.x, height / 3f)) }
        schedule.assertIsSelected()
        compose.runOnIdle { assertEquals(CenaDestination.Schedule, selected.value) }
    }

    /** Captures all four active variants with a constant 393dp width and 73dp height. */
    @Test
    fun captureNavigationVariants() {
        compose.setContent {
            CenaTheme {
                Surface {
                    Column(Modifier.width(393.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CenaDestination.entries.forEach { destination ->
                            CenaBottomNavigation(destination, labels, {}, Modifier.testTag("bar-$destination"), WindowInsets(0))
                        }
                    }
                }
            }
        }
        CenaDestination.entries.forEach { destination ->
            compose.onNodeWithTag("bar-$destination").assertHeightIsEqualTo(73.dp).assertWidthIsEqualTo(393.dp)
        }
        compose.onAllNodes(tabMatcher).assertCountEquals(16)
        compose.onAllNodes(isSelected()).assertCountEquals(4)
        compose.waitForIdle()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-28-navigation.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    /** Verifies all four approved tabs remain available, typed callbacks select them, and reselection is a no-op. */
    @Test
    fun typedSelectionUpdatesOnlyOnDifferentTabActivation() {
        val selected = mutableStateOf(CenaDestination.Home)
        val requests = mutableListOf<CenaDestination>()
        compose.setContent {
            CenaTheme {
                CenaBottomNavigation(selected.value, labels, { requests += it; selected.value = it }, Modifier.width(393.dp), WindowInsets(0))
            }
        }
        compose.onAllNodes(tabMatcher).assertCountEquals(4)
        compose.onNodeWithText("Home").performClick()
        compose.runOnIdle { assertEquals(emptyList<CenaDestination>(), requests) }
        val labels = listOf("Schedule", "Team", "Settings", "Home")
        val bounds = labels.map { compose.onNodeWithText(it).getUnclippedBoundsInRoot() }
        labels.forEach { label ->
            compose.onNodeWithText(label).performClick().assertIsSelected()
            compose.onNodeWithText(label).performClick()
            compose.onAllNodes(isSelected()).assertCountEquals(1)
            assertEquals(bounds, labels.map { compose.onNodeWithText(it).getUnclippedBoundsInRoot() })
        }
        compose.runOnIdle {
            assertEquals(listOf(CenaDestination.Schedule, CenaDestination.Team,
                CenaDestination.Settings, CenaDestination.Home), requests)
        }
    }

    /** Verifies external route changes render selection without emitting a navigation request during composition. */
    @Test
    fun externalSelectionIsRenderedWithoutARequest() {
        val selected = mutableStateOf(CenaDestination.Home)
        var requests = 0
        compose.setContent {
            CenaTheme { CenaBottomNavigation(selected.value, labels, { requests++ }, Modifier.width(393.dp), WindowInsets(0)) }
        }
        compose.runOnIdle { selected.value = CenaDestination.Schedule }
        compose.onNodeWithText("Schedule").assertIsSelected()
        compose.onNodeWithText("Schedule").performClick()
        compose.runOnIdle { assertEquals(0, requests) }
    }

    /** Verifies localized labels map to stable destination identities rather than English names or displayed positions. */
    @Test
    fun localizationPreservesDestinationIdentity() {
        val translated = CenaNavigationLabels("Accueil", "Planning", "Équipe", "Réglages")
        val selected = mutableStateOf(CenaDestination.Home)
        compose.setContent {
            CenaTheme { CenaBottomNavigation(selected.value, translated, { selected.value = it }, Modifier.width(393.dp), WindowInsets(0)) }
        }
        compose.onNodeWithText("Équipe").performClick().assertIsSelected()
        compose.runOnIdle { assertEquals(CenaDestination.Team, selected.value) }
        compose.onAllNodes(tabMatcher).assertCountEquals(4)
    }

    /** Verifies a focused tab can be selected with a hardware keyboard using normal selectable semantics. */
    @OptIn(ExperimentalTestApi::class)
    @Test
    fun keyboardActivationSelectsTheFocusedDestination() {
        val selected = mutableStateOf(CenaDestination.Home)
        lateinit var inputModeManager: InputModeManager
        compose.setContent {
            inputModeManager = LocalInputModeManager.current
            CenaTheme { CenaBottomNavigation(selected.value, labels, { selected.value = it }, Modifier.width(393.dp), WindowInsets(0)) }
        }
        compose.runOnIdle { inputModeManager.requestInputMode(InputMode.Keyboard) }
        compose.onNodeWithText("Team").performSemanticsAction(SemanticsActions.RequestFocus) { it() }
        compose.onNodeWithText("Team").assertIsFocused()
        compose.onNodeWithText("Team").performKeyInput { keyDown(Key.Enter); keyUp(Key.Enter) }
        compose.runOnIdle { assertEquals(CenaDestination.Team, selected.value) }
        compose.onNodeWithText("Team").assertIsSelected()
    }

    /** Verifies requested system insets add safe area outside the source bar's baseline. */
    @Test
    fun safeAreaInsetsAreOutsideTheSourceBaseline() {
        compose.setContent {
            CenaTheme {
                CenaBottomNavigation(CenaDestination.Home, labels, {}, Modifier.width(393.dp).testTag("insets"),
                    WindowInsets(left = 8, right = 12, bottom = 24))
            }
        }
        val density = compose.density.density
        compose.onNodeWithTag("insets").assertHeightIsEqualTo(73.dp + (24 / density).dp).assertWidthIsEqualTo(393.dp)
    }

    /** Verifies ancestor-consumed insets are not applied a second time by the bar. */
    @Test
    fun ancestorConsumedInsetsAreNotAddedTwice() {
        val inset = WindowInsets(bottom = 24)
        compose.setContent {
            CenaTheme {
                Box(Modifier.width(393.dp).windowInsetsPadding(inset)) {
                    CenaBottomNavigation(CenaDestination.Home, labels, {}, windowInsets = inset)
                }
            }
        }
        val density = compose.density.density
        compose.onRoot().assertHeightIsEqualTo(73.dp + (24 / density).dp)
    }

    /** Verifies large localized labels remain visible and increase bar height on a narrow device width. */
    @Test
    fun largeLocalizedLabelsGrowWithoutHidingDestinations() {
        val translated = CenaNavigationLabels("Startseite", "Dienstplanung", "Gemeindeteam", "Einstellungen")
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                CenaTheme {
                    CenaBottomNavigation(CenaDestination.Home, translated, {}, Modifier.width(320.dp).testTag("large"), WindowInsets(0))
                }
            }
        }
        compose.onNodeWithTag("large").assertHeightIsAtLeast(80.dp)
        listOf(translated.home, translated.schedule, translated.team, translated.settings).forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
        compose.onAllNodes(tabMatcher).assertCountEquals(4)
    }
}
