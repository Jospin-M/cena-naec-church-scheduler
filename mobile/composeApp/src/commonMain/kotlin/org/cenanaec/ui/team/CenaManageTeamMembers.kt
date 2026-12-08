package org.cenanaec.ui.team

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.TeamMembership
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.RepositoryError
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.shared.state.RosterPerson
import org.cenanaec.shared.state.TeamRosterStateHolder
import org.cenanaec.ui.components.CenaLoadingSpinner
import org.cenanaec.ui.components.CenaTeamMemberRow
import org.cenanaec.ui.components.CenaTextField
import org.cenanaec.ui.layout.cenaReadStatus
import org.cenanaec.ui.theme.CenaTheme

/**
 * Shows the current roster and allows a leader to approve or revoke a pending email.
 * Member role and removal controls act on existing memberships. Leaving this tab
 * cancels pending work and roster observations.
 * @param dependencies Local team and roster repositories.
 * @param session Active leader session for this team.
 */
@Composable
internal fun CenaManageTeamMembers(dependencies: ClientDependencies, session: FakeNavigationSession) {
    val teamId = session.teamId
    val scope = rememberCoroutineScope()
    val rosterHolder = remember(dependencies, teamId, scope) { TeamRosterStateHolder(dependencies, teamId, scope) }
    DisposableEffect(rosterHolder) { onDispose { rosterHolder.close() } }
    val roster by rosterHolder.state.collectAsState()
    val approvals by remember(dependencies, teamId) { dependencies.teams.observeAllowedEmails(teamId) }
        .collectAsState(initial = null)
    var email by rememberSaveable { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var editRole by remember { mutableStateOf<RosterPerson?>(null) }
    var removeMember by remember { mutableStateOf<RosterPerson?>(null) }
    var revokeEmail by remember { mutableStateOf<String?>(null) }
    val canManage = session.canManage(teamId)
    val enabled = canManage && !saving
    val perform: (suspend () -> RepositoryResult<*>, () -> Unit) -> Unit = { operation, onSuccess ->
        if (canManage && !saving) {
            saving = true
            status = null
            scope.launch {
                try {
                    when (val result = operation()) {
                        is RepositoryResult.Success -> onSuccess()
                        is RepositoryResult.Failure -> status = when (result.error) {
                            RepositoryError.INVALID_INPUT -> "Enter a valid email address."
                            RepositoryError.CONFLICT -> "This change conflicts with an existing approval or membership."
                            RepositoryError.NOT_FOUND -> "This entry is no longer available."
                            else -> "Could not save the change. Try again."
                        }
                    }
                } finally {
                    saving = false
                }
            }
        }
    }

    Text("Add email addresses below to approve people to join this team.", color = MemberText,
        style = CenaTheme.typography.regular12)
    Spacer(Modifier.height(4.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        CenaTextField(email, { email = it; status = null }, "Email address", Modifier.weight(1f),
            placeholder = "name@example.com", enabled = enabled, minHeight = 36.dp,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
        val accent = CenaTheme.colors.scheduleActive
        Box(
            Modifier.width(71.dp).heightIn(min = 36.dp).clip(CenaTheme.shapes.r5)
                .background(accent).clickable(enabled = enabled, role = Role.Button) {
                    val address = email
                    perform({ dependencies.teams.allowEmail(teamId, address) }) {
                        email = ""
                        status = "Email added to the allowlist."
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Text("Add", color = Color.White, style = CenaTheme.typography.semiBold15)
        }
    }
    status?.let { Text(it, Modifier.padding(top = 8.dp).cenaReadStatus(), style = CenaTheme.typography.regular12) }
    Spacer(Modifier.height(28.dp))

    val members = roster.data
    if (members != null) {
        Text("TEAM MEMBERS (${members.size})", color = MemberText, style = CenaTheme.typography.bold11)
        Spacer(Modifier.height(4.dp))
        if (members.isEmpty()) Text("No team members", style = CenaTheme.typography.regular13)
        members.forEach { person ->
            val label = person.profile.displayName
            Box(Modifier.fillMaxWidth()) {
                CenaTeamMemberRow(
                    label, if (person.role == TeamRole.LEADER) "Team Leader" else "Team Member",
                    onRoleClick = { editRole = person }, onMoreClick = { removeMember = person },
                    roleActionLabel = "Change role for $label", moreActionLabel = "Manage $label",
                    modifier = Modifier.fillMaxWidth(), enabled = enabled && person.profile.id != session.userId,
                )
                Box(Modifier.align(Alignment.BottomEnd)) {
                    DropdownMenu(
                        expanded = editRole?.profile?.id == person.profile.id,
                        onDismissRequest = { editRole = null },
                    ) {
                        listOf(TeamRole.LEADER to "Team Leader", TeamRole.MEMBER to "Team Member").forEach { (role, title) ->
                            DropdownMenuItem(text = { Text(title) }, enabled = role != editRole?.role, onClick = {
                                val selected = editRole
                                editRole = null
                                if (selected != null) {
                                    val current = TeamMembership(selected.profile.id, teamId, selected.role)
                                    perform({ dependencies.teams.changeMembershipRole(current, current.copy(role = role)) }) {}
                                }
                            })
                        }
                    }
                }
            }
            HorizontalDivider(color = MemberDivider)
            Spacer(Modifier.height(1.dp))
        }
    } else if (roster.error == null) {
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            CenaLoadingSpinner(Modifier.semantics { contentDescription = "Loading team members" })
        }
    }
    if (roster.error != null) {
        Text("Could not load team members", Modifier.cenaReadStatus(), style = CenaTheme.typography.regular13)
    }

    when (val result = approvals) {
        is RepositoryResult.Success -> if (result.value.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Text("APPROVED EMAILS (${result.value.size})", color = MemberText, style = CenaTheme.typography.bold11)
            result.value.forEach { address ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(address, Modifier.weight(1f), style = CenaTheme.typography.regular13)
                    TextButton(onClick = { revokeEmail = address }, enabled = enabled) {
                        Text("Revoke", style = CenaTheme.typography.regular12)
                    }
                }
                HorizontalDivider(color = MemberDivider)
            }
        }
        is RepositoryResult.Failure ->
            Text("Could not load approved emails", Modifier.cenaReadStatus(), style = CenaTheme.typography.regular13)
        null -> Unit
    }

    removeMember?.let { person ->
        ConfirmMemberAction("Remove team member?", person.profile.displayName,
            "Remove", onDismiss = { removeMember = null }) {
            removeMember = null
            perform({ dependencies.teams.removeMembership(teamId, person.profile.id) }) {}
        }
    }
    revokeEmail?.let { address ->
        ConfirmMemberAction("Revoke email approval?", address, "Revoke", onDismiss = { revokeEmail = null }) {
            revokeEmail = null
            perform({ dependencies.teams.removeAllowedEmail(teamId, address) }) {}
        }
    }
}

private val MemberText = Color(0xFF374151)
private val MemberDivider = Color(0xFFF1F2F4)

/**
 * Confirms a membership or allowlist removal before the caller writes.
 * @param title Question describing the removal.
 * @param label Email or display name identifying the affected entry.
 * @param action Label of the destructive action.
 * @param onDismiss Closes without saving.
 * @param onConfirm Performs the caller's validated removal.
 */
@Composable
private fun ConfirmMemberAction(title: String, label: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(label) },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
        confirmButton = { TextButton(onConfirm) { Text(action, style = CenaTheme.typography.regular12) } },
    )
}
