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
