package org.cenanaec.ui.team

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.state.*
import org.cenanaec.ui.components.*
import org.cenanaec.ui.layout.*
import org.cenanaec.ui.resources.*
import org.cenanaec.ui.theme.CenaTheme
import org.jetbrains.compose.resources.painterResource

/**
 * Displays a read-only roster for the active team with a name filter and stable list keys.
 * @param dependencies Existing local graph.
 * @param teamId Active team whose profiles are observed until the screen leaves composition.
 */
@Composable
fun CenaTeamRoster(dependencies: ClientDependencies, teamId: String) {
    val scope = rememberCoroutineScope()
    val holder = remember(dependencies, teamId, scope) { TeamRosterStateHolder(dependencies, teamId, scope) }
    DisposableEffect(holder) { onDispose { holder.close() } }
    val read by holder.state.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    val search: @Composable () -> Unit = { RosterSearch(query) { query = it } }

    CenaReadContent(
        read.toReadPresentation(),
        loading = {
            CenaScreen(topBar = search) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CenaLoadingSpinner(Modifier.semantics { contentDescription = "Loading team roster" })
                }
            }
        },
        error = {
            CenaScreen(topBar = search, contentPadding = PaddingValues(horizontal = 16.dp)) {
                Text("Could not load team roster", Modifier.cenaReadStatus())
                CenaSecondaryButton("Retry", { holder.refresh() })
            }
        },
        content = { people, status ->
            val visible = people.filter { it.profile.displayName.contains(query.trim(), ignoreCase = true) }
            val (leaders, members) = visible.partition { it.role == TeamRole.LEADER }
            CenaLazyScreen(topBar = search) {
                if (status is SnapshotStatus.Failed) {
                    item("error") {
                        Column(Modifier.padding(horizontal = 16.dp)) {
                            Text("Could not refresh team roster", Modifier.cenaReadStatus())
                            CenaSecondaryButton("Retry", { holder.refresh() })
                        }
                    }
                }
                item("leaders") { RosterHeading("Team Leaders", 8.dp) }
                items(leaders, key = { "person:${it.profile.id}" }) { person ->
                    CenaRosterLeaderListItem(person.profile.displayName, "Team Leader",
                        rosterPortrait(teamId, person.profile.id), Modifier.fillMaxWidth())
                }
                item("members") { RosterHeading("Team Members (${members.size})", 4.dp) }
                items(members, key = { "person:${it.profile.id}" }) { person ->
                    CenaRosterMemberListItem(person.profile.displayName,
                        rosterPortrait(teamId, person.profile.id), Modifier.fillMaxWidth())
                }
                if (visible.isEmpty()) {
                    item("empty") {
                        Text(if (query.isBlank()) "No team members" else "No matching team members",
                            Modifier.padding(16.dp).cenaReadStatus())
                    }
                }
            }
        },
    )
}

/**
 * Renders the draft's 44dp search field with the original search icon and a persistent spoken label.
 * @param query Current member-name filter.
 * @param onQueryChange Updates the filter immediately.
 */
@Composable
private fun RosterSearch(query: String, onQueryChange: (String) -> Unit) {
    BasicTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 36.dp, bottom = 30.dp)
            .semantics { contentDescription = "Search team members" },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        textStyle = CenaTheme.typography.regular15.copy(color = CenaTheme.colors.rosterText),
        cursorBrush = SolidColor(CenaTheme.colors.teamActive),
        decorationBox = { input ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp)
                    .border(1.2.dp, CenaTheme.colors.divider, CenaTheme.shapes.r8).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(painterResource(Res.drawable.chu34_roster_0), null, Modifier.size(18.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Search team members", color = Color(0xFF8A8A8A),
                        style = CenaTheme.typography.regular15)
                    input()
                }
            }
        },
    )
}

/**
 * Shows a source section heading with its measured inset.
 * @param label Section title, including the filtered member count when applicable.
 * @param bottomPadding Gap below the heading.
 */
@Composable
private fun RosterHeading(label: String, bottomPadding: androidx.compose.ui.unit.Dp) {
    Text(label, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = bottomPadding)
        .semantics { heading() }, color = CenaTheme.colors.rosterText, style = CenaTheme.typography.semiBold15)
}

/**
 * Uses the bundled draft portrait for each demo profile and a neutral fill when none is available.
 * @param teamId Active team identity, used to limit the demo artwork to its team.
 * @param userId Profile ID.
 * @return Painter sized and clipped by the shared roster row.
 */
@Composable
private fun rosterPortrait(teamId: String, userId: String): Painter {
    val resource = if (teamId == "worship") when (userId) {
        "leader-1" -> Res.drawable.chu34_roster_1
        "leader-2" -> Res.drawable.chu34_roster_2
        "member-1" -> Res.drawable.chu34_roster_3
        "member-2" -> Res.drawable.chu34_roster_4
        "member-3" -> Res.drawable.chu34_roster_5
        "member-4" -> Res.drawable.chu34_roster_6
        "member-5" -> Res.drawable.chu34_roster_7
        "member-6" -> Res.drawable.chu34_roster_8
        else -> null
    } else null
    return if (resource != null) painterResource(resource) else ColorPainter(CenaTheme.colors.divider)
}
