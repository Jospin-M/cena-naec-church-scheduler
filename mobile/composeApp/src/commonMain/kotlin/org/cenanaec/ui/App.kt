package org.cenanaec.ui

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.runtime.collectAsState

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.state.HomeStateHolder
import org.cenanaec.shared.state.ScheduleStateHolder
import org.cenanaec.ui.home.CenaHome
import org.cenanaec.ui.events.CenaEvents
import org.cenanaec.ui.events.CenaEventDetails
import org.cenanaec.ui.events.CenaEventEditor
import org.cenanaec.ui.schedule.CenaSchedule
import org.cenanaec.ui.team.CenaTeamRoster
import org.cenanaec.ui.team.CenaManageTeam
import org.cenanaec.ui.team.CenaManageTeamRoles
import org.cenanaec.ui.layout.*
import org.cenanaec.ui.settings.CenaAccountSettings
import org.cenanaec.ui.settings.CenaContactSupportScreen
import org.cenanaec.ui.settings.CenaLanguageSettings
import org.cenanaec.ui.settings.CenaNotificationPreferences
import org.cenanaec.ui.settings.CenaNotificationsSettings
import org.cenanaec.ui.settings.CenaSettings
import org.cenanaec.ui.settings.CenaSettingsHeader
import org.cenanaec.ui.settings.CenaSettingsStore
import org.cenanaec.ui.theme.CenaTheme
import org.cenanaec.ui.navigation.CenaNavigationEntry
import org.cenanaec.ui.navigation.CenaNavigationHost
import org.cenanaec.ui.navigation.CenaNavigationLabels
import org.cenanaec.ui.navigation.CenaNavigationState
import org.cenanaec.ui.navigation.CenaDestination
import org.cenanaec.ui.navigation.CenaLeaderAction
import org.cenanaec.ui.navigation.CenaRoute
import org.cenanaec.ui.navigation.CenaSettingsDestination
import org.cenanaec.ui.navigation.rememberCenaNavigationState

/**
 * Launches the shared Home screen with the supplied local session and guarded navigation.
 * @param dependencies Platform-owned session bindings; recomposition never constructs or resets them.
 * @param session Active fake user and team, defaulting to the demo member.
 * @param settingsStore Optional device-local persistence, owned by the platform host.
 * @param sendSupport Optional support handoff. Returns whether it accepted the message.
 * @param onSignOut Releases the signed-in session when supplied by the authentication host.
 * @param systemBack Optional platform handler. It receives whether the current tab has a nested
 * entry and a callback to pop that entry. At tab roots the platform handles Back normally.
 */
@Composable
fun App(
    dependencies: ClientDependencies,
    session: FakeNavigationSession = FakeNavigationSession("member-1", "worship"),
    settingsStore: CenaSettingsStore? = null,
    sendSupport: (String, String) -> Boolean = { _, _ -> false },
    onSignOut: (() -> Unit)? = null,
    systemBack: @Composable (enabled: Boolean, onBack: () -> Unit) -> Unit = { _, _ -> },
) {
    val navigation = rememberCenaNavigationState(session)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { dependencies.refreshScheduling?.invoke() }
    val scope = rememberCoroutineScope()
    val home = remember(dependencies, session, scope) { HomeStateHolder(dependencies, session, scope) }
    val memberSchedule = remember(dependencies, session, scope) {
        if (session.canManage()) null else ScheduleStateHolder(dependencies, session, scope)
    }
    val leaderSchedule = remember(dependencies, session, scope) {
        if (session.canManage()) dependencies.events(session.teamId, scope) else null
    }
    DisposableEffect(home, memberSchedule, leaderSchedule) {
        onDispose {
            home.close()
            memberSchedule?.close()
            leaderSchedule?.close()
        }
    }
    val languageKey = "language:${session.userId}"
    val notificationsKey = "notifications:${session.userId}"
    var language by rememberSaveable(languageKey) { mutableStateOf(settingsStore?.read(languageKey) ?: "en") }
    var notificationFlags by rememberSaveable(notificationsKey) {
        mutableStateOf(settingsStore?.read(notificationsKey)?.toIntOrNull() ?: 15)
    }
    var showSignOutUnavailable by rememberSaveable(session.userId) { mutableStateOf(false) }
    systemBack(navigation.canGoBack) { navigation.back() }
    val labels = CenaNavigationLabels("Home", "Schedule", "Team", "Settings")
    App(dependencies, navigation, labels) { entry ->
        when (val route = entry.route) {
            is CenaRoute.Root -> if (route.destination == CenaDestination.Home) {
                LaunchedEffect(home) {
                    dependencies.refreshScheduling?.invoke()
                    if (home.state.value.data?.next?.event?.startsAt?.let { it < dependencies.environment.now() } == true) {
                        home.refresh()
                    }
                }
                CenaHome(home, { navigation.openEvent(it) },
                    { navigation.selectTab(CenaDestination.Schedule) }, useServerResponse = dependencies.securedTeam != null)
            } else if (route.destination == CenaDestination.Schedule && leaderSchedule != null) {
                LaunchedEffect(leaderSchedule) { dependencies.refreshScheduling?.invoke() }
                val entryId = entry.id
                CenaEvents(
                    dependencies, navigation.session, leaderSchedule,
                    onDetails = { navigation.openEvent(it) },
                    newEvent = {
                        if (navigation.currentEntry.id == entryId) {
                            navigation.open(CenaLeaderAction.NewEvent)
                        }
                    },
                )
            } else if (route.destination == CenaDestination.Schedule) {
                val schedule = checkNotNull(memberSchedule)
                LaunchedEffect(schedule) {
                    dependencies.refreshScheduling?.invoke()
                    if (schedule.state.value.data?.upcoming?.firstOrNull()?.event?.startsAt
                            ?.let { it < dependencies.environment.now() } == true
                    ) {
                        schedule.refresh()
                    }
                }
                val staleSince by dependencies.staleSchedulingSince.collectAsState(null)
                CenaSchedule(schedule, refreshScheduling = dependencies.refreshScheduling, staleSince = staleSince) {
                    navigation.openEvent(it)
                }
            } else if (route.destination == CenaDestination.Team) {
                CenaTeamRoster(dependencies, navigation.session.teamId)
            } else {
                val manageTeam: (() -> Unit)? = if (navigation.isAvailable(CenaLeaderAction.ManageTeam)) {
                    { if (navigation.currentEntry.id == entry.id) navigation.open(CenaLeaderAction.ManageTeam) }
                } else null
                CenaSettings(
                    language = if (language == "fr") "Français" else "English",
                    onOpen = { if (navigation.currentEntry.id == entry.id) navigation.openSettings(it) },
                    onManageTeam = manageTeam,
                    onSignOut = onSignOut ?: { showSignOutUnavailable = true },
                )
                if (showSignOutUnavailable) {
                    AlertDialog(
                        onDismissRequest = { showSignOutUnavailable = false },
                        title = { Text("Sign Out") },
                        text = { Text("This demo uses a local session. Sign out is unavailable.") },
                        confirmButton = {
                            TextButton(onClick = { showSignOutUnavailable = false }) { Text("OK") }
                        },
                    )
                }
            }
            is CenaRoute.Settings -> {
                val onBack: () -> Unit = { if (navigation.currentEntry.id == entry.id) navigation.back() }
                when (route.destination) {
                    CenaSettingsDestination.Account -> CenaAccountSettings(dependencies.users, session.userId, onBack)
                    CenaSettingsDestination.Calendars -> CenaScreen(
                        contentPadding = CenaScreenPadding.Home,
                        topBar = { CenaSettingsHeader("Connected Calendars", onBack) },
                    ) {
                        Text("Calendar connections are unavailable in this build.", style = CenaTheme.typography.regular15)
                    }
                    CenaSettingsDestination.Notifications -> CenaNotificationsSettings(
                        CenaNotificationPreferences(
                            scheduleReminders = notificationFlags and 1 != 0,
                            assignmentChanges = notificationFlags and 2 != 0,
                            eventUpdates = notificationFlags and 4 != 0,
                            teamInvitations = notificationFlags and 8 != 0,
                        ),
                        onPreferencesChange = { preferences ->
                            notificationFlags = listOf(
                                preferences.scheduleReminders, preferences.assignmentChanges,
                                preferences.eventUpdates, preferences.teamInvitations,
                            ).foldIndexed(0) { index, flags, enabled ->
                                if (enabled) flags or (1 shl index) else flags
                            }
                            settingsStore?.write(notificationsKey, notificationFlags.toString())
                        },
                        onBack = onBack,
                    )
                    CenaSettingsDestination.Language -> CenaLanguageSettings(language, {
                        language = it
                        settingsStore?.write(languageKey, it)
                    }, onBack)
                    CenaSettingsDestination.Support -> CenaContactSupportScreen(onBack, sendSupport)
                }
            }
            is CenaRoute.EventDetails -> CenaEventDetails(
                dependencies, navigation.session, route.event.id,
                onEdit = { event ->
                    if (navigation.currentEntry.id == entry.id) {
                        navigation.open(CenaLeaderAction.EditEvent, event)
                    }
                },
                onBack = { navigation.back() },
            )
            is CenaRoute.EventEditor -> CenaEventEditor(
                dependencies, navigation.session, route.event,
                onClose = { if (navigation.currentEntry.id == entry.id) navigation.cancelEdit() },
                onSaved = { event -> if (navigation.currentEntry.id == entry.id) navigation.finishEventSave(event) },
            )
            CenaRoute.ManageTeam, CenaRoute.ManageRoles -> CenaManageTeam(
                dependencies, navigation.session,
                onBack = { if (navigation.currentEntry.id == entry.id) navigation.back() },
                rolesSelected = route == CenaRoute.ManageRoles,
                onSelectRoles = {
                    if (navigation.currentEntry.id == entry.id) navigation.open(CenaLeaderAction.ManageRoles)
                },
                onSelectMembers = {
                    if (route == CenaRoute.ManageRoles && navigation.currentEntry.id == entry.id) navigation.back()
                },
            ) {
                CenaManageTeamRoles(dependencies, navigation.session)
            }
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
 * @param labels Caller-localized names for the four shared tabs.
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
