package org.cenanaec.ui

import androidx.compose.ui.window.ComposeUIViewController
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.ui.settings.CenaSettingsStore
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSProcessInfo

/**
 * Creates the iOS composition root and its controller-lifetime dependency graph.
 *
 * The graph is allocated once before composition, so recomposition does not reset local
 * data. A configured API origin selects remote storage and keeps the SwiftUI bridge unchanged.
 *
 * @return A controller hosting App with its own graph; screens own their holder scopes.
 */
fun MainViewController() = NSProcessInfo.processInfo.environment.let { environment ->
    val baseUrl = (environment["CENA_API_BASE_URL"] as? String)?.takeIf(String::isNotBlank)
    val dependencies = baseUrl?.let { ClientDependencies.remote(it) } ?: ClientDependencies.appDemo()
    val session = FakeNavigationSession(
        environment["CENA_API_USER_ID"] as? String ?: "member-1",
        environment["CENA_API_TEAM_ID"] as? String ?: "worship",
        (environment["CENA_API_ROLE"] as? String)?.let { TeamRole.valueOf(it) } ?: TeamRole.MEMBER,
    )
    val defaults = NSUserDefaults.standardUserDefaults
    val settings = object : CenaSettingsStore {
        /** Reads a user-scoped string from the app defaults. */
        override fun read(key: String): String? = defaults.stringForKey("cena.settings.$key")

        /** Stores a user-scoped string in the app defaults. */
        override fun write(key: String, value: String) {
            defaults.setObject(value, forKey = "cena.settings.$key")
        }
    }
    ComposeUIViewController { App(dependencies, session, settingsStore = settings) }
}
