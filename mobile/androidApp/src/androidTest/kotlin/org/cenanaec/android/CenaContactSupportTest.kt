package org.cenanaec.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.cenanaec.ui.settings.CenaContactSupportScreen
import org.cenanaec.ui.theme.CenaTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Exercises the support form's validation and its response to delivery outcomes. */
class CenaContactSupportTest {
    @get:Rule val compose = createComposeRule()

    /** Requires a valid draft, preserves it after rejection, and clears it after acceptance. */
    @Test
    fun supportFormValidatesAndCanRetryARejectedDraft() {
        val submitted = mutableListOf<Pair<String, String>>()
        compose.setContent {
            CenaTheme {
                CenaContactSupportScreen(onBack = {}, onSend = { subject, message ->
                    submitted.add(subject to message)
                    submitted.size == 2
                })
            }
        }

        compose.onNodeWithText("Send Message").performClick()
        compose.onNodeWithText("Select a subject.").assertIsDisplayed()
        compose.onNodeWithContentDescription("Subject").performClick()
        compose.onNodeWithText("Technical issue").performClick()
        compose.onNodeWithText("Send Message").performClick()
        compose.onNodeWithText("Enter a message.").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, submitted.size) }

        compose.onNodeWithContentDescription("Message").performTextInput("  Need help  ")
        compose.onNodeWithText("Send Message").performClick()
        compose.onNodeWithText("Couldn't send your message. Please try again.").assertIsDisplayed()
        compose.onNodeWithText("Send Message").performClick()
        compose.onNodeWithText("Your message was sent.").assertIsDisplayed()
        compose.onNodeWithText("Select a topic").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(List(2) { "Technical issue" to "Need help" }, submitted)
        }
    }
}
