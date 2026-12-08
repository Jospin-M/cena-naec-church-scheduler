package org.cenanaec.ui.team

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.launch
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.Position
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.RepositoryError
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.shared.state.TeamRosterStateHolder
import org.cenanaec.ui.components.CenaLoadingSpinner
import org.cenanaec.ui.components.CenaRoleSummaryRow
import org.cenanaec.ui.components.CenaTextField
import org.cenanaec.ui.events.EventMemberPicker
import org.cenanaec.ui.layout.CenaScreen
import org.cenanaec.ui.layout.cenaReadStatus
import org.cenanaec.ui.theme.CenaTheme

/**
 * Manages event positions and their default assignees for newly created events.
 * @param dependencies Team, user and position repositories.
 * @param session Current viewer. The team and leader role gate all management controls.
 */
@OptIn(ExperimentalUuidApi::class)
@Composable
fun CenaManageTeamRoles(dependencies: ClientDependencies, session: FakeNavigationSession) {
    if (!session.canManage()) return

    val teamId = session.teamId
    val scope = rememberCoroutineScope()
    val rosterHolder = remember(dependencies, teamId, scope) { TeamRosterStateHolder(dependencies, teamId, scope) }
    DisposableEffect(rosterHolder) { onDispose { rosterHolder.close() } }
    val roster by rosterHolder.state.collectAsState()
    val positions by remember(dependencies, teamId) { dependencies.positions.observePositions(teamId) }
        .collectAsState(initial = null)
    val positionList = (positions as? RepositoryResult.Success)?.value.orEmpty()
    val members = roster.data.orEmpty().map { it.profile }
    val memberNames = members.associate { it.id to it.displayName }
    var defaultUserId by remember { mutableStateOf<String?>(null) }
    var choosingDefault by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    var confirmingRemoval by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val currentPosition = positionList.firstOrNull { it.id == editingId }

    CenaScreen(
        windowInsets = WindowInsets(0, 0, 0, 0),
        footer = {
            OutlinedButton(
                onClick = {
                    name = ""
                    defaultUserId = null
                    error = null
                    confirmingRemoval = false
                    adding = true
                    editingId = Uuid.random().toString()
                },
                enabled = !saving && positions is RepositoryResult.Success,
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 40.dp)
                    .heightIn(min = 52.dp),
                shape = CenaTheme.shapes.r4,
                border = BorderStroke(1.dp, Color(0xFFFFB6BD)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.Red),
            ) { Text("+ Add Role", style = CenaTheme.typography.semiBold16) }
        },
    ) {
        Text(
            "Choose default assignees for new events. You can change them on each event.",
            Modifier.padding(20.dp), color = Color(0xFF555863), style = CenaTheme.typography.regular14,
        )
        HorizontalDivider(color = CenaTheme.colors.divider)
        if (roster.error != null || positions is RepositoryResult.Failure) {
            Text("Could not load all role information", Modifier.padding(20.dp).cenaReadStatus())
        } else if ((roster.isLoading && roster.data == null) || positions == null) {
            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                CenaLoadingSpinner(Modifier.semantics { contentDescription = "Loading roles" })
            }
        }
        for (position in positionList.sortedBy { it.name }) {
            val defaultLabel = position.defaultUserId?.let { memberNames[it] ?: "Unavailable member" } ?: "Unassigned"
            CenaRoleSummaryRow(position.name, defaultLabel, {
                name = position.name
                defaultUserId = position.defaultUserId
                error = null
                confirmingRemoval = false
                adding = false
                editingId = position.id
            })
        }
    }

    if (choosingDefault) {
        EventMemberPicker("Default assignee", members, onDismiss = { choosingDefault = false }) {
            defaultUserId = it
            choosingDefault = false
        }
    } else editingId?.let { id ->
        AlertDialog(
            onDismissRequest = { if (!saving) editingId = null },
            title = { Text(if (adding) "Add Role" else "Edit Role") },
            text = {
                Column {
                    if (confirmingRemoval) {
                        Text("Remove this role from the team?")
                    } else {
                        CenaTextField(name, { name = it }, "Role name", enabled = !saving)
                        Text("Default assignee", Modifier.padding(top = 12.dp), style = CenaTheme.typography.regular13)
                        OutlinedButton(
                            onClick = { choosingDefault = true },
                            enabled = !saving && roster.data != null && roster.error == null,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(defaultUserId?.let { memberNames[it] ?: "Unavailable member" } ?: "Unassigned")
                        }
                    }
                    error?.let { Text(it, Modifier.padding(top = 8.dp).cenaReadStatus()) }
                }
            },
            dismissButton = {
                Row {
                    if (currentPosition != null && !confirmingRemoval) {
                        TextButton({
                            confirmingRemoval = true
                            error = null
                        }, enabled = !saving) { Text("Remove") }
                    }
                    TextButton({
                        if (confirmingRemoval) {
                            confirmingRemoval = false
                            error = null
                        } else editingId = null
                    }, enabled = !saving) { Text("Cancel") }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (!saving && session.canManage() && (adding || currentPosition != null)) {
                            saving = true
                            scope.launch {
                                try {
                                    val result = if (confirmingRemoval) dependencies.positions.removePosition(id)
                                    else dependencies.positions.savePosition(
                                        currentPosition?.copy(name = name.trim(), defaultUserId = defaultUserId)
                                            ?: Position(id, teamId, name.trim(), defaultUserId = defaultUserId),
                                    )
                                    when (result) {
                                        is RepositoryResult.Success -> {
                                            editingId = null
                                            confirmingRemoval = false
                                        }
                                        is RepositoryResult.Failure -> error = when (result.error) {
                                            RepositoryError.CONFLICT -> "This role is in use and could not be removed"
                                            else -> "Could not save the role. Try again."
                                        }
                                    }
                                } finally {
                                    saving = false
                                }
                            }
                        }
                    },
                    enabled = !saving && (adding || currentPosition != null) &&
                        (confirmingRemoval || name.isNotBlank()),
                ) { Text(if (confirmingRemoval) "Remove" else "Save") }
            },
        )
    }
}
