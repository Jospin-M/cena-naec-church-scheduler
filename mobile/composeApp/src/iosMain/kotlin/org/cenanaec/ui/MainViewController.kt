package org.cenanaec.ui

import androidx.compose.ui.window.ComposeUIViewController
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.ui.settings.CenaSettingsStore
import platform.Foundation.NSUserDefaults

/**
 * Creates the iOS composition root and its controller-lifetime demo dependency graph.
 *
 * The graph is allocated once before composition, so recomposition does not reset local
 * data. Recreating this controller creates a new in-memory session. The no-argument
 * entry point preserves the existing SwiftUI bridge; no global container is registered.
 *
 * @return A controller hosting App with its own graph; screens own their holder scopes.
 */
fun MainViewController() = ClientDependencies.appDemo().let { dependencies ->
    val defaults = NSUserDefaults.standardUserDefaults
    val settings = object : CenaSettingsStore {
        /** Reads a user-scoped string from the app defaults. */
        override fun read(key: String): String? = defaults.stringForKey("cena.settings.$key")

        /** Stores a user-scoped string in the app defaults. */
        override fun write(key: String, value: String) {
            defaults.setObject(value, forKey = "cena.settings.$key")
        }
    }
    ComposeUIViewController { App(dependencies, settingsStore = settings) }
}
