package org.cenanaec.ui.team

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.Position
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.RepositoryError
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.shared.state.TeamRosterStateHolder
import org.cenanaec.ui.components.CenaRoleSummaryRow
import org.cenanaec.ui.components.CenaTextField
import org.cenanaec.ui.layout.CenaScreen
import org.cenanaec.ui.layout.cenaReadStatus
import org.cenanaec.ui.theme.CenaTheme

/**
 * Shows permission roles and event positions in the Roles tab. The built-in roles show
 * their current roster. Leaders can add, rename or remove event positions. Position
 * counts include distinct assigned members across the team's events.
 * @param dependencies Team, user, event and position repositories.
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
    val assignees by remember(dependencies, teamId) { observePositionAssignees(dependencies, teamId) }
        .collectAsState(initial = null)
    val positionList = (positions as? RepositoryResult.Success)?.value.orEmpty()
    val assignedUsers = (assignees as? RepositoryResult.Success)?.value.orEmpty()
    var permissionRole by remember { mutableStateOf<TeamRole?>(null) }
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
            "Roles can be assigned to team members when creating or editing events.",
            Modifier.padding(20.dp), color = Color(0xFF555863), style = CenaTheme.typography.regular14,
        )
        HorizontalDivider(color = CenaTheme.colors.divider)
        if (roster.error != null || positions is RepositoryResult.Failure || assignees is RepositoryResult.Failure) {
            Text("Could not load all role information", Modifier.padding(20.dp).cenaReadStatus())
        } else if (roster.isLoading || positions == null || assignees == null) {
            Text("Loading roles", Modifier.padding(20.dp).cenaReadStatus())
        }
        roster.data?.let { people ->
            for (role in listOf(TeamRole.LEADER, TeamRole.MEMBER)) {
                val label = if (role == TeamRole.LEADER) "Team Leader" else "Team Member"
                CenaRoleSummaryRow(label, roleMemberCount(people.count { it.role == role }), { permissionRole = role })
            }
        }
        for (position in positionList.sortedBy { it.name }) {
            val count = if (assignees is RepositoryResult.Success) {
                roleMemberCount(assignedUsers[position.id].orEmpty().size)
            } else "—"
            CenaRoleSummaryRow(position.name, count, {
                name = position.name
                error = null
                confirmingRemoval = false
                adding = false
                editingId = position.id
            })
        }
    }

    permissionRole?.let { role ->
        AlertDialog(
            onDismissRequest = { permissionRole = null },
            title = { Text(if (role == TeamRole.LEADER) "Team Leader" else "Team Member") },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    val members = roster.data.orEmpty().filter { it.role == role }
                    if (members.isEmpty()) Text("No members")
                    members.forEach { Text(it.profile.displayName, Modifier.padding(vertical = 6.dp)) }
                }
            },
            confirmButton = { TextButton({ permissionRole = null }) { Text("Done") } },
        )
    }

    editingId?.let { id ->
        AlertDialog(
            onDismissRequest = { if (!saving) editingId = null },
            title = { Text(if (adding) "Add Role" else "Edit Role") },
            text = {
                Column {
                    if (confirmingRemoval) {
                        Text("Remove this role from the team?")
                    } else {
                        CenaTextField(name, { name = it }, "Role name", enabled = !saving)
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
                                        currentPosition?.copy(name = name.trim()) ?: Position(id, teamId, name.trim()),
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

/**
 * Counts each user once per event position, including users assigned on multiple dates.
 * Event-list changes replace the slot subscriptions. The caller owns collection and cancellation.
 * @param dependencies Event and assignment repositories.
 * @param teamId Owning team whose events are observed.
 * @return Position IDs mapped to distinct assigned user IDs, or a typed read failure.
 */
@OptIn(ExperimentalCoroutinesApi::class)
private fun observePositionAssignees(
    dependencies: ClientDependencies, teamId: String,
): Flow<RepositoryResult<Map<String, Set<String>>>> =
    dependencies.events.observeEvents(teamId).flatMapLatest { events ->
        when (events) {
            is RepositoryResult.Failure -> flowOf(events)
            is RepositoryResult.Success -> {
                if (events.value.isEmpty()) flowOf(RepositoryResult.Success(emptyMap()))
                else combine(events.value.map { dependencies.assignments.observeAssignments(it.id) }) { results ->
                    results.filterIsInstance<RepositoryResult.Failure>().firstOrNull() ?: RepositoryResult.Success(
                        results.flatMap { (it as RepositoryResult.Success).value }
                            .filter { it.userId != null }
                            .groupBy({ it.positionId }, { requireNotNull(it.userId) })
                            .mapValues { (_, users) -> users.toSet() },
                    )
                }
            }
        }
    }

/**
 * Formats the role count with the singular form for one member.
 * @param count Distinct member count.
 * @return English label shown at the end of a role row.
 */
private fun roleMemberCount(count: Int): String = if (count == 1) "1 member" else "$count members"
