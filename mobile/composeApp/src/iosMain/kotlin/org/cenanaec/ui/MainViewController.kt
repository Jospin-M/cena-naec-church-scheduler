package org.cenanaec.ui

import androidx.compose.ui.window.ComposeUIViewController
import org.cenanaec.shared.auth.EntraConfiguration
import org.cenanaec.shared.auth.SignInBrowser
import org.cenanaec.shared.auth.BrowserProof
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.cache.iosSchedulingCache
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
fun MainViewController(browser: IosSignInBrowser) = NSProcessInfo.processInfo.environment.let { environment ->
    val baseUrl = (environment["CENA_API_BASE_URL"] as? String)?.takeIf(String::isNotBlank)
    val configuration = (environment["CENA_ENTRA_CLIENT_ID"] as? String)
        ?.takeIf(String::isNotBlank)?.let(::EntraConfiguration)
    val schedulingCache = configuration?.let { iosSchedulingCache() }
    val dependencies = if (configuration == null) {
        baseUrl?.let { ClientDependencies.remote(it) } ?: ClientDependencies.appDemo()
    } else null
    val session = FakeNavigationSession(
        environment["CENA_API_USER_ID"] as? String ?: "member-1",
        environment["CENA_API_TEAM_ID"] as? String ?: "worship",
        (environment["CENA_API_ROLE"] as? String)?.let { TeamRole.valueOf(it) } ?: TeamRole.MEMBER,
    )
    val defaults = NSUserDefaults.standardUserDefaults
    val signInBrowser = object : SignInBrowser {
        /** Maps the system-generated proof into the shared authorization flow. */
        override fun proof() = browser.proof().let { BrowserProof(it.verifier, it.challenge, it.state) }

        /** Delivers the browser result using the native callback interface. */
        override fun open(url: String, complete: (String?) -> Unit) =
            browser.open(url, object : IosBrowserCallback {
                /** Resumes sign-in with the callback URI, or reports cancellation. */
                override fun complete(uri: String?) = complete.invoke(uri)
            })

        /** Abandons the current authentication session. */
        override fun cancel() = browser.cancel()
    }
    val settings = object : CenaSettingsStore {
        /** Reads a user-scoped string from the app defaults. */
        override fun read(key: String): String? = defaults.stringForKey("cena.settings.$key")

        /** Stores a user-scoped string in the app defaults. */
        override fun write(key: String, value: String) {
            defaults.setObject(value, forKey = "cena.settings.$key")
        }
    }
    ComposeUIViewController {
        if (configuration != null) {
            AuthenticatedApp(configuration, baseUrl.orEmpty(), signInBrowser, settings, schedulingCache = schedulingCache)
        } else {
            App(checkNotNull(dependencies), session, settingsStore = settings)
        }
    }
}

/** Values generated in Swift using the platform cryptographic APIs. */
class IosBrowserProof(val verifier: String, val challenge: String, val state: String)

/** Completion bridge for the native browser session. */
interface IosBrowserCallback {
    /** Supplies the redirect URI or signals cancellation. */
    fun complete(uri: String?)
}

/** Swift adapter for the system authentication session. */
interface IosSignInBrowser {
    /** Produces fresh random PKCE credentials and request state. */
    fun proof(): IosBrowserProof

    /** Starts sign-in and delivers exactly one browser result. */
    fun open(url: String, callback: IosBrowserCallback)

    /** Abandons the active request. */
    fun cancel()
}
