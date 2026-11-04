package org.cenanaec.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import org.cenanaec.ui.components.CenaTextField
import org.cenanaec.ui.resources.Res
import org.cenanaec.ui.resources.chu51_support_chevron
import org.cenanaec.ui.theme.CenaTheme
import org.jetbrains.compose.resources.painterResource

private val supportTopics = listOf("Account", "Schedule", "Technical issue", "Other")

/**
 * Displays the subject picker and message editor for a support request.
 *
 * A subject and a nonblank message are required. The screen retains the draft after a rejected
 * request and clears it only when the callback confirms acceptance. The callback runs on the UI
 * thread and must return promptly. The caller owns any persistence or delivery work.
 *
 * @param onBack Returns to Settings and exits the current draft.
 * @param onSend Receives the selected subject and trimmed message. Returns true on acceptance.
 */
@Composable
fun CenaContactSupportScreen(
    onBack: () -> Unit,
    onSend: (subject: String, message: String) -> Boolean,
) {
    var subject by rememberSaveable { mutableStateOf("") }
    var message by rememberSaveable { mutableStateOf("") }
    var feedback by rememberSaveable { mutableStateOf<String?>(null) }
    var sent by rememberSaveable { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val fieldShape = RoundedCornerShape(5.dp)

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        CenaSettingsHeader("Contact Support", onBack, height = 52.dp)
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                "We're here to help! Send us a message and we'll get back to you as soon as we can.",
                color = Color(0xFF303030),
                style = CenaTheme.typography.regular14,
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Subject", color = CenaTheme.colors.inputText, style = CenaTheme.typography.semiBold13)
                Box(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 53.dp)
                            .clip(fieldShape).border(1.dp, CenaTheme.colors.authBorder, fieldShape)
                            .clickable(role = Role.Button) { expanded = true }
                            .semantics { contentDescription = "Subject" }
                            .padding(horizontal = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            subject.ifEmpty { "Select a topic" },
                            color = Color(0xFF202020),
                            style = CenaTheme.typography.semiBold15,
                        )
                        Image(
                            painterResource(Res.drawable.chu51_support_chevron),
                            contentDescription = null,
                            modifier = Modifier.size(width = 14.dp, height = 8.dp),
                        )
                    }
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        supportTopics.forEach { topic ->
                            DropdownMenuItem(
                                text = { Text(topic, style = CenaTheme.typography.regular15) },
                                onClick = {
                                    subject = topic
                                    expanded = false
                                    feedback = null
                                },
                            )
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Message", color = CenaTheme.colors.inputText, style = CenaTheme.typography.semiBold13)
                CenaTextField(
                    value = message,
                    onValueChange = {
                        message = it
                        feedback = null
                    },
                    label = "Message",
                    placeholder = "Type your message here...",
                    singleLine = false,
                    minHeight = 60.dp,
                )
            }
            Button(
                onClick = {
                    sent = false
                    feedback = when {
                        subject.isEmpty() -> "Select a subject."
                        message.isBlank() -> "Enter a message."
                        else -> {
                            focusManager.clearFocus()
                            sent = onSend(subject, message.trim())
                            if (sent) {
                                subject = ""
                                message = ""
                                "Your message was sent."
                            } else {
                                "Couldn't send your message. Please try again."
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = fieldShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFED0000),
                    contentColor = CenaTheme.colors.screen,
                ),
            ) {
                Text("Send Message", style = CenaTheme.typography.bold16)
            }
            feedback?.let {
                Text(
                    it,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = CenaTheme.typography.regular14,
                    color = if (sent) CenaTheme.colors.inputText else MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
