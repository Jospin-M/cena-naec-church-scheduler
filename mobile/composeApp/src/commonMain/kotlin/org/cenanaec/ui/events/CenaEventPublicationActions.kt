package org.cenanaec.ui.events

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
 * Shows event management actions for a leader. Deletion requires confirmation.
 * Leaving the screen cancels an in-flight request.
 * @param event Event snapshot observed by the details screen.
 * @param repository Shared event store.
 * @param enabled Whether the event snapshot is current enough to act on.
 * @param canDelete Whether the event start is still upcoming.
 * @param onDeleted Returns to the originating screen after successful deletion.
 */
@Composable
internal fun CenaEventPublicationActions(
    event: Event, repository: EventRepository, enabled: Boolean, canDelete: Boolean, onDeleted: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var saving by remember(event.id) { mutableStateOf(false) }
    var failure by remember(event.id) { mutableStateOf<String?>(null) }
    var confirmDelete by remember(event.id) { mutableStateOf(false) }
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
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PublicationButton("Publish", true, enabled && draft && !saving, updatePublication)
            PublicationButton("Unpublish", false, enabled && event.status == EventStatus.PUBLISHED && !saving, updatePublication)
            if (canDelete) {
                Button(
                    onClick = { confirmDelete = true },
                    enabled = enabled && !saving,
                    modifier = Modifier.widthIn(min = 94.dp).heightIn(min = 46.dp),
                    shape = CenaTheme.shapes.r4,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CenaTheme.colors.screen, contentColor = CenaTheme.colors.secondaryText,
                    ),
                    border = BorderStroke(1.5.dp, CenaTheme.colors.divider),
                ) { Text("Delete", style = CenaTheme.typography.semiBold15) }
            }
        }
        failure?.let { Text(it, Modifier.cenaReadStatus(), style = CenaTheme.typography.regular14) }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete event?") },
            text = { Text("This permanently deletes the event, its assignments, and event availability.") },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
            confirmButton = {
                TextButton(
                    enabled = enabled && canDelete && !saving,
                    onClick = {
                        confirmDelete = false
                        saving = true
                        failure = null
                        scope.launch {
                            try {
                                when (repository.removeEvent(event.id)) {
                                    is RepositoryResult.Success -> onDeleted()
                                    is RepositoryResult.Failure -> failure = "Could not delete this event"
                                }
                            } finally {
                                saving = false
                            }
                        }
                    },
                ) { Text("Delete") }
            },
        )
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
