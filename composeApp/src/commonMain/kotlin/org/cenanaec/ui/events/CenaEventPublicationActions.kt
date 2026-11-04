package org.cenanaec.ui.events

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.cenanaec.shared.model.Event
import org.cenanaec.shared.model.EventStatus
import org.cenanaec.shared.repository.EventRepository
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.ui.layout.cenaReadStatus
import org.cenanaec.ui.theme.CenaTheme

/**
 * Shows the publication actions for a leader viewing an event. The available action follows
 * the observed event status. Leaving the screen cancels an in-flight request.
 * @param event Event snapshot observed by the details screen.
 * @param repository Shared event store.
 * @param enabled Whether the event snapshot is current enough to act on.
 */
@Composable
internal fun CenaEventPublicationActions(event: Event, repository: EventRepository, enabled: Boolean) {
    val scope = rememberCoroutineScope()
    var saving by remember(event.id) { mutableStateOf(false) }
    var failure by remember(event.id) { mutableStateOf<String?>(null) }
    val draft = event.status == EventStatus.DRAFT
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp)) {
        val updatePublication: () -> Unit = {
            if (!saving) {
                saving = true
                failure = null
                scope.launch {
                    try {
                        val result = if (draft) repository.publishEvent(event.id) else repository.unpublishEvent(event.id)
                        if (result is RepositoryResult.Failure) {
                            failure = if (draft) "Could not publish this event" else "Could not unpublish this event"
                        }
                    } finally {
                        saving = false
                    }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PublicationButton("Publish", true, enabled && draft && !saving, updatePublication)
            PublicationButton("Unpublish", false, enabled && !draft && !saving, updatePublication)
        }
        failure?.let { Text(it, Modifier.cenaReadStatus(), style = CenaTheme.typography.regular14) }
    }
}

/**
 * Renders the filled Publish or outlined Unpublish treatment from Event Details.
 * @param label Visible action name.
 * @param filled True for the solid Publish variant.
 * @param enabled Whether the action can run.
 * @param onClick Activation callback.
 */
@Composable
private fun PublicationButton(label: String, filled: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val red = Color(0xFFE8272A)
    val inactive = CenaTheme.colors.text.copy(alpha = 0.38f)
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.widthIn(min = if (filled) 110.dp else 120.dp).heightIn(min = 46.dp),
        shape = CenaTheme.shapes.r4,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (filled) red else CenaTheme.colors.screen,
            contentColor = if (filled) Color.White else red,
            disabledContainerColor = if (filled) CenaTheme.colors.text.copy(alpha = 0.12f) else CenaTheme.colors.screen,
            disabledContentColor = inactive,
        ),
        border = if (filled) null else BorderStroke(1.5.dp, if (enabled) red else inactive),
        elevation = null,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(label, style = CenaTheme.typography.semiBold15)
    }
}
