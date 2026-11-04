package org.cenanaec.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.ui.home.CenaHome
import org.cenanaec.ui.events.CenaEvents
import org.cenanaec.ui.events.CenaEventDetails
import org.cenanaec.ui.events.CenaCreateEvent
import org.cenanaec.ui.schedule.CenaSchedule
import org.cenanaec.ui.team.CenaTeamRoster
import org.cenanaec.ui.layout.*
import org.cenanaec.ui.theme.CenaTheme
import org.cenanaec.ui.navigation.CenaNavigationEntry
import org.cenanaec.ui.navigation.CenaNavigationHost
import org.cenanaec.ui.navigation.CenaNavigationLabels
import org.cenanaec.ui.navigation.CenaNavigationState
import org.cenanaec.ui.navigation.CenaDestination
import org.cenanaec.ui.navigation.CenaLeaderAction
import org.cenanaec.ui.navigation.CenaRoute
import org.cenanaec.ui.navigation.rememberCenaNavigationState

/**
 * Launches the shared Home screen with the supplied local session and guarded navigation.
 * Unimplemented destinations render only their heading; their product screens are separate issues.
 * @param dependencies Platform-owned session bindings; recomposition never constructs or resets them.
 * @param session Active fake user and team, defaulting to the demo member.
 * @param systemBack Optional platform handler. It receives whether the current tab has a nested
 * entry and a callback to pop that entry. At tab roots the platform handles Back normally.
 */
@Composable
fun App(
    dependencies: ClientDependencies,
    session: FakeNavigationSession = FakeNavigationSession("member-1", "worship"),
    systemBack: @Composable (enabled: Boolean, onBack: () -> Unit) -> Unit = { _, _ -> },
) {
    val navigation = rememberCenaNavigationState(session)
    systemBack(navigation.canGoBack) { navigation.back() }
    val labels = CenaNavigationLabels("Home", "Schedule", "Events", "Team", "Settings")
    App(dependencies, navigation, labels) { entry ->
        when (val route = entry.route) {
            is CenaRoute.Root -> if (route.destination == CenaDestination.Home) {
                CenaHome(dependencies, navigation.session, { navigation.openEvent(it) },
                    { navigation.selectTab(CenaDestination.Schedule) })
            } else if (route.destination == CenaDestination.Schedule) {
                CenaSchedule(dependencies, navigation.session) { navigation.openEvent(it) }
            } else if (route.destination == CenaDestination.Events) {
                val entryId = entry.id
                CenaEvents(
                    dependencies, navigation.session,
                    onDetails = { navigation.openEvent(it) },
                    newEvent = {
                        if (navigation.currentEntry.id == entryId) {
                            navigation.open(CenaLeaderAction.NewEvent)
                        }
                    },
                )
            } else if (route.destination == CenaDestination.Team) {
                CenaTeamRoster(dependencies, navigation.session.teamId)
            } else {
                CenaScreen(contentPadding = CenaScreenPadding.Home) {
                    Text(route.destination.name, style = CenaTheme.typography.homeGreeting)
                }
            }
            is CenaRoute.EventDetails -> CenaEventDetails(
                dependencies, navigation.session, route.event.id,
                onEdit = {
                    if (navigation.currentEntry.id == entry.id) {
                        navigation.open(CenaLeaderAction.EditEvent)
                    }
                },
                onBack = { navigation.back() },
            )
            is CenaRoute.EventEditor -> if (route.event == null) {
                CenaCreateEvent(dependencies, navigation.session) {
                    if (navigation.currentEntry.id == entry.id) navigation.cancelEdit()
                }
            } else {
                CenaScreen(topBar = {
                    CenaBackAppBar(
                        CenaBarAction("Back", { navigation.cancelEdit() }),
                        CenaBackBarStyle.EventDetails,
                        title = "Edit Event",
                    )
                }) {}
            }
            else -> Unit
        }
    }
}

/**
 * Installs the shared role-aware host with explicitly owned fake navigation and product screens.
 *
 * This entry point reuses the platform-owned repository graph and approved theme. Product issues
 * supply the typed screen content; no role-picker screen, auth flow or placeholder routes are invented.
 * Screens own their state holders/coroutine scopes and use the navigation owner's guarded callbacks.
 *
 * @param dependencies Existing platform/session graph; never rebuilt during navigation.
 * @param navigation UI-thread-owned fake member/leader state, retained by the caller.
 * @param labels Caller-localized names for the five all-role tabs.
 * @param content Product screen for each current route; must not mutate repositories during composition.
 */
@Composable
fun App(
    dependencies: ClientDependencies,
    navigation: CenaNavigationState,
    labels: CenaNavigationLabels,
    content: @Composable (CenaNavigationEntry) -> Unit,
) {
    CompositionLocalProvider(LocalClientDependencies provides dependencies) {
        CenaTheme {
            Surface(Modifier.fillMaxSize()) {
                CenaNavigationHost(navigation, labels, content = content)
            }
        }
    }
}
