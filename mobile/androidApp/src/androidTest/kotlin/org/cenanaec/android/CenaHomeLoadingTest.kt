package org.cenanaec.android

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.cenanaec.shared.model.User
import org.cenanaec.shared.state.HomeSnapshot
import org.cenanaec.shared.state.UiState
import org.cenanaec.ui.home.CenaHomeContent
import org.cenanaec.ui.theme.CenaTheme
import org.junit.Rule
import org.junit.Test

/** Verifies the inline fallback and retained content on Home. */
class CenaHomeLoadingTest {
    @get:Rule val compose = createComposeRule()

    /** A pending read leaves Home visible, adds an accessible ring, and stops showing it after success. */
    @Test
    fun slowInitialReadShowsOnlyTheInlineIndicator() {
        val state = mutableStateOf(UiState<HomeSnapshot>())
        compose.setContent {
            CenaTheme {
                CenaHomeContent(state.value, {}, {}, {}, windowInsets = WindowInsets(0))
            }
        }
        compose.onNodeWithContentDescription("CENA | NAEC").assertIsDisplayed()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithContentDescription("Loading assignments").assertIsDisplayed()
        compose.onNodeWithText("Loading assignments").assertDoesNotExist()
        compose.runOnIdle {
            state.value = UiState(HomeSnapshot(User("member-1", "Daniel"), null, emptyList()), isLoading = false)
        }
        compose.onNodeWithContentDescription("Loading assignments").assertDoesNotExist()
        compose.onNodeWithText("No upcoming assignments").assertIsDisplayed()
        compose.runOnIdle { state.value = state.value.copy(isLoading = true) }
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("No upcoming assignments").assertIsDisplayed()
        compose.onNodeWithText("Refreshing assignments").assertDoesNotExist()
        compose.onNodeWithContentDescription("Loading assignments").assertDoesNotExist()
    }
}
