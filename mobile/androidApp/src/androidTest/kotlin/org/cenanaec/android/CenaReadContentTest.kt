package org.cenanaec.android

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.cenanaec.shared.repository.RepositoryError
import org.cenanaec.shared.state.*
import org.cenanaec.ui.components.CenaDateLabels
import org.cenanaec.ui.components.CenaEventListItem
import org.cenanaec.ui.components.CenaEventPublication
import org.cenanaec.ui.components.CenaSecondaryButton
import org.cenanaec.ui.layout.CenaReadContent
import org.cenanaec.ui.layout.cenaReadStatus
import org.cenanaec.ui.theme.CenaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Exercises real Compose slot switching, retention, retry ownership and accessibility. */
class CenaReadContentTest {
    @get:Rule val compose = createComposeRule()
    private val unavailable = UiError.Repository(RepositoryError.UNAVAILABLE)

    /** Initial loading, successful empty, blocking error and normal data appear in separate slots. */
    @Test
    fun readTransitionsSelectOneSlotAndRetryIsCallerOwned() {
        val state = mutableStateOf(UiState<List<String>>())
        var retryCount = 0
        compose.setContent {
            CenaTheme { EventFixture(state.value) { retryCount++; state.value = UiState() } }
        }
        compose.onNodeWithText("Loading events").assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.ProgressBarRangeInfo, ProgressBarRangeInfo.Indeterminate))
        compose.runOnIdle { state.value = UiState(emptyList(), isLoading = false) }
        compose.onNodeWithText("No events").assertIsDisplayed()
        compose.onNodeWithText("Loading events").assertDoesNotExist()
        compose.runOnIdle { state.value = UiState(isLoading = false, error = unavailable) }
        compose.onNodeWithText("Events unavailable").assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        compose.onNodeWithText("No events").assertDoesNotExist()
        compose.runOnIdle { assertEquals(0, retryCount) }
        compose.onNodeWithText("Retry").performClick()
        compose.onNodeWithText("Loading events").assertIsDisplayed()
        compose.onNodeWithText("Retry").assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, retryCount); state.value = UiState(listOf("Church Service"), isLoading = false) }
        compose.onNodeWithText("Church Service").assertIsDisplayed()
        compose.onNodeWithText("Loading events").assertDoesNotExist()
    }

    /** Retained content remains composed through a refresh, read failure and recovery. */
    @Test
    fun refreshAndReadFailureDoNotResetContentState() {
        val state = mutableStateOf(UiState(listOf("Church Service"), isLoading = false))
        compose.setContent {
            CenaTheme {
                CenaReadContent(
                    state.value.toReadPresentation(),
                    loading = { Text("Blocking loading") },
                    error = { Text("Blocking error") },
                    content = { data, status ->
                        var visits by remember { mutableIntStateOf(0) }
                        Column {
                            Text(data.single())
                            CenaSecondaryButton("Visits: $visits", { visits++ })
                            when (status) {
                                SnapshotStatus.Current -> Unit
                                SnapshotStatus.Refreshing -> Text("Refreshing", Modifier.cenaReadStatus(loading = true))
                                is SnapshotStatus.Failed -> Text("Refresh failed", Modifier.cenaReadStatus())
                            }
                        }
                    },
                )
            }
        }
        compose.onNodeWithText("Visits: 0").performClick()
        compose.runOnIdle { state.value = state.value.copy(isLoading = true) }
        compose.onNodeWithText("Refreshing").assertIsDisplayed()
        compose.onNodeWithText("Visits: 1").assertIsDisplayed()
        compose.onNodeWithText("Blocking loading").assertDoesNotExist()
        compose.runOnIdle { state.value = state.value.copy(isLoading = false, error = unavailable) }
        compose.onNodeWithText("Refresh failed").assertIsDisplayed()
        compose.onNodeWithText("Visits: 1").assertIsDisplayed()
        compose.onNodeWithText("Blocking error").assertDoesNotExist()
        compose.runOnIdle { state.value = UiState(listOf("Prayer Service"), isLoading = false) }
        compose.onNodeWithText("Prayer Service").assertIsDisplayed()
        compose.onNodeWithText("Visits: 1").assertIsDisplayed()
        compose.onNodeWithText("Refresh failed").assertDoesNotExist()
    }

    /** A retained empty result can show refresh/failure alongside its empty message. */
    @Test
    fun retainedEmptySlotDoesNotBecomeBlocking() {
        val state = mutableStateOf(UiState(emptyList<String>(), isLoading = true))
        compose.setContent { CenaTheme { EventFixture(state.value) {} } }
        compose.onNodeWithText("No events").assertIsDisplayed()
        compose.onNodeWithText("Refreshing events").assertIsDisplayed()
        compose.runOnIdle { state.value = state.value.copy(isLoading = false, error = unavailable) }
        compose.onNodeWithText("No events").assertIsDisplayed()
        compose.onNodeWithText("Could not refresh events").assertIsDisplayed()
        compose.onNodeWithText("Events unavailable").assertDoesNotExist()
    }

    /** Captures fixture states using existing theme components; only the normal row is a source design. */
    @Test
    fun capturesReadSlotFixtures() {
        compose.setContent {
            CenaTheme {
                Surface {
                    Column(Modifier.width(393.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        EventFixture(UiState()) {}
                        EventFixture(UiState(emptyList(), isLoading = false)) {}
                        EventFixture(UiState(isLoading = false, error = unavailable)) {}
                        EventFixture(UiState(listOf("Church Service"), isLoading = false)) {}
                    }
                }
            }
        }
        compose.onNodeWithText("Church Service").assertIsDisplayed()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.getExternalFilesDir(null), "chu-31-read-states.png").outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }

    /**
     * Exercises screen-owned status copy and existing event-row artwork without adding a product screen.
     * @param state Current fixture read snapshot.
     * @param retry Caller-owned retry callback invoked only by the fixture button.
     */
    @Composable
    private fun EventFixture(state: UiState<List<String>>, retry: () -> Unit) {
        CenaReadContent(
            state.toReadPresentation(List<String>::isEmpty),
            loading = { FixtureMessage("Loading events", loading = true) },
            error = { error ->
                Column(Modifier.padding(CenaTheme.spacing.s16), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (error == unavailable) "Events unavailable" else "Could not load events",
                        Modifier.cenaReadStatus(), style = CenaTheme.typography.semiBold16)
                    CenaSecondaryButton("Retry", retry)
                }
            },
            empty = { _, status ->
                Column {
                    FixtureMessage("No events")
                    when (status) {
                        SnapshotStatus.Current -> Unit
                        SnapshotStatus.Refreshing -> FixtureMessage("Refreshing events", loading = true)
                        is SnapshotStatus.Failed -> FixtureMessage("Could not refresh events")
                    }
                }
            },
            content = { events, _ ->
                Column {
                    events.forEach { name ->
                        CenaEventListItem(CenaDateLabels("MAY", "25", "Sun"), name,
                            "10:00 AM – 12:00 PM", "11815 118 Ave NW, Edmonton",
                            CenaEventPublication.Published, "Published", {})
                    }
                }
            },
        )
    }

    /**
     * Displays test-only status text on the shared theme.
     * @param label Localized fixture status.
     * @param loading Whether to expose indeterminate progress semantics.
     */
    @Composable
    private fun FixtureMessage(label: String, loading: Boolean = false) {
        Text(label, Modifier.fillMaxWidth().padding(CenaTheme.spacing.s16).cenaReadStatus(loading),
            style = CenaTheme.typography.semiBold16)
    }
}
