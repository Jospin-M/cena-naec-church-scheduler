package org.cenanaec.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.cenanaec.shared.AppIdentity
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.ui.theme.CenaTheme
import org.cenanaec.ui.navigation.CenaNavigationEntry
import org.cenanaec.ui.navigation.CenaNavigationHost
import org.cenanaec.ui.navigation.CenaNavigationLabels
import org.cenanaec.ui.navigation.CenaNavigationState

/**
 * Provides one explicitly owned dependency graph and the approved light theme to the shared UI.
 *
 * @param dependencies Platform-owned session bindings; recomposition never constructs or resets them.
 * This root does not create state holders or select an authenticated user. Screens own
 * holder scopes and may read the graph through LocalClientDependencies.
 */
@Composable
fun App(dependencies: ClientDependencies) {
    CompositionLocalProvider(LocalClientDependencies provides dependencies) {
        CenaTheme {
            Surface(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier.safeDrawingPadding().padding(CenaTheme.spacing.authGutter),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(AppIdentity.name, style = MaterialTheme.typography.headlineLarge)
                    Text("Church scheduling", style = MaterialTheme.typography.bodyLarge)
                }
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
