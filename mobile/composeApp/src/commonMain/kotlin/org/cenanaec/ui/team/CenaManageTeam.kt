package org.cenanaec.ui.team

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.ui.layout.*
import org.cenanaec.ui.theme.CenaTheme

/**
 * Shows the leader's Manage Team tabs. Members scrolls within the shell, and Roles owns
 * its bounded content and footer. Controlled tabs can follow the app's navigation stack.
 * @param dependencies Session-scoped roster and team repositories.
 * @param session Active leader and team.
 * @param onBack Returns to the prior route.
 * @param rolesSelected Controlled tab selection, or null to use local state.
 * @param onSelectRoles Optional navigation callback when opening Roles.
 * @param onSelectMembers Optional navigation callback when returning to Members.
 * @param roles Content rendered in the Roles tab.
 */
@Composable
fun CenaManageTeam(
    dependencies: ClientDependencies,
    session: FakeNavigationSession,
    onBack: () -> Unit,
    rolesSelected: Boolean? = null,
    onSelectRoles: (() -> Unit)? = null,
    onSelectMembers: (() -> Unit)? = null,
    roles: @Composable () -> Unit = {},
) {
    if (!session.canManage(session.teamId)) return
    var localRoles by rememberSaveable { mutableStateOf(false) }
    val showRoles = rolesSelected ?: localRoles
    val header: @Composable () -> Unit = {
        CenaBackAppBar(
            CenaBarAction("Back", onBack),
            CenaBackBarStyle.EventDetails,
            title = "Manage Team",
        )
        ManageTeamTabs(showRoles, { selectRoles ->
            localRoles = selectRoles
            if (selectRoles) onSelectRoles?.invoke() else onSelectMembers?.invoke()
        })
    }
    if (showRoles) {
        Column(Modifier.fillMaxSize().background(CenaTheme.colors.screen).windowInsetsPadding(WindowInsets.safeDrawing)) {
            header()
            Box(Modifier.weight(1f).fillMaxWidth()) { roles() }
        }
    } else {
        CenaScreen(topBar = header, contentPadding = PaddingValues(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 20.dp)) {
            CenaManageTeamMembers(dependencies, session)
        }
    }
}

/**
 * Shows the two source tabs with selection semantics and an underline on the active tab.
 * @param rolesSelected True when Roles is active.
 * @param onSelect Receives true for Roles and false for Members.
 */
@Composable
private fun ManageTeamTabs(rolesSelected: Boolean, onSelect: (Boolean) -> Unit) {
    val accent = CenaTheme.colors.scheduleActive
    Box(Modifier.fillMaxWidth()) {
        HorizontalDivider(Modifier.align(Alignment.BottomCenter), color = CenaTheme.colors.divider)
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            listOf("Team Members", "Roles").forEachIndexed { index, label ->
                val isRoles = index == 1
                val selected = isRoles == rolesSelected
                Box(
                    Modifier.weight(1f).height(if (rolesSelected) 44.dp else 48.dp)
                        .selectable(selected, role = Role.Tab) { if (!selected) onSelect(isRoles) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, color = if (selected) accent else CenaTheme.colors.secondaryText,
                        style = if (selected) CenaTheme.typography.semiBold15 else CenaTheme.typography.medium15)
                    if (selected) {
                        val width = if (rolesSelected) Modifier.width(112.dp) else Modifier.fillMaxWidth()
                        Box(width.height(2.dp).align(Alignment.BottomCenter).background(accent))
                    }
                }
            }
        }
    }
}
