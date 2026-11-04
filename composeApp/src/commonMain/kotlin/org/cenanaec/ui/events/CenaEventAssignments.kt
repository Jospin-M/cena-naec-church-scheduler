package org.cenanaec.ui.events

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.cenanaec.shared.model.Assignment
import org.cenanaec.shared.model.Position
import org.cenanaec.shared.model.User
import org.cenanaec.shared.repository.EventAssignmentSelection
import org.cenanaec.ui.components.CenaAssignmentSelectRow
import org.cenanaec.ui.layout.cenaReadStatus
import org.cenanaec.ui.theme.CenaTheme

/** Serializes pending slot changes using saveable strings. Model IDs are always nonblank. */
internal val eventAssignmentSelectionsSaver = listSaver<List<EventAssignmentSelection>, String>(
    save = { changes ->
        changes.flatMap { listOf(it.positionId, it.slotId.orEmpty(), it.previousUserId.orEmpty(), it.userId.orEmpty()) }
    },
    restore = { values ->
        values.chunked(4).map { (position, slot, previous, member) ->
            EventAssignmentSelection(position, slot.ifEmpty { null }, previous.ifEmpty { null }, member.ifEmpty { null })
        }
    },
)

/**
 * Shows a selector for every existing slot and for each team position without one.
 * Pending changes use the previous assignee from the first edit so concurrent changes
 * can be detected when the form is saved.
 * @param positions Current team positions, or null while loading.
 * @param slots Current event slots, or null while loading.
 * @param members Current team profiles, or null while loading.
 * @param readFailed Whether an assignment source could not be read.
 * @param selections Pending changes owned by the event form.
 * @param onChange Replaces the form's pending selections without writing to storage.
 * @param enabled Whether the editor can accept input.
 */
@Composable
internal fun CenaEventAssignments(
    positions: List<Position>?,
    slots: List<Assignment>?,
    members: List<User>?,
    readFailed: Boolean,
    selections: List<EventAssignmentSelection>,
    onChange: (List<EventAssignmentSelection>) -> Unit,
    enabled: Boolean,
) {
    var picker by remember { mutableStateOf<Pair<String, String?>?>(null) }
    val slotsByPosition = slots.orEmpty().groupBy(Assignment::positionId)
    val memberNames = members.orEmpty().associate { it.id to it.displayName }
    HorizontalDivider(color = CenaTheme.colors.divider)
    Column {
        Text("Assign Members", color = CenaTheme.colors.inputText, style = CenaTheme.typography.bold15)
        when {
            readFailed -> Text("Could not load assignment options", Modifier.cenaReadStatus())
            positions == null || slots == null || members == null -> Text("Loading assignment options")
            positions.isEmpty() -> Text("No positions available")
            else -> positions.sortedBy { it.name }.forEach { position ->
                val positionSlots: List<Assignment?> = slotsByPosition[position.id] ?: listOf(null)
                positionSlots.forEach { slot ->
                    val row = position.id to slot?.id
                    val pending = selections.firstOrNull { it.positionId == row.first && it.slotId == row.second }
                    val userId = if (pending != null) pending.userId else slot?.userId
                    CenaAssignmentSelectRow(
                        position.name,
                        if (userId == null) "Select member" else memberNames[userId] ?: "Unavailable member",
                        onSelectClick = { picker = row },
                        actionLabel = "Select member for ${position.name}",
                        modifier = Modifier.fillMaxWidth(),
                        enabled = enabled,
                    )
                    if (picker == row && enabled) {
                        EventMemberPicker(position.name, members, onDismiss = { picker = null }) { selected ->
                            val previous = if (pending != null) pending.previousUserId else slot?.userId
                            val remaining = selections - listOfNotNull(pending).toSet()
                            onChange(if (previous == selected) remaining else remaining +
                                EventAssignmentSelection(position.id, slot?.id, previous, selected))
                            picker = null
                        }
                    }
                }
            }
        }
        if (positions?.isNotEmpty() == true && !readFailed) {
            Text("Assignments are saved with the event.", Modifier.padding(top = 12.dp),
                color = CenaTheme.colors.assignmentMemberText, style = CenaTheme.typography.regular13)
        }
    }
}

/**
 * Lists the current team members and an option to clear the assignment.
 * @param position Position name shown as the dialog title.
 * @param members Profiles eligible to fill the slot.
 * @param onDismiss Closes the dialog without a change.
 * @param onSelect Sets the selected user ID, or null to leave the slot unassigned.
 */
@Composable
internal fun EventMemberPicker(
    position: String, members: List<User>, onDismiss: () -> Unit, onSelect: (String?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(position) },
        text = {
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                item { EventMemberOption("Unassigned") { onSelect(null) } }
                items(members.sortedBy { it.displayName }, key = { it.id }) { member ->
                    EventMemberOption(member.displayName) { onSelect(member.id) }
                }
            }
        },
        confirmButton = { TextButton(onDismiss) { Text("Cancel") } },
    )
}

/**
 * Renders a full-width accessible option in the member picker.
 * @param label Display name or unassigned label.
 * @param onClick Selects this option and closes the picker.
 */
@Composable
private fun EventMemberOption(label: String, onClick: () -> Unit) {
    Text(label, Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 14.dp),
        style = CenaTheme.typography.regular15)
}
