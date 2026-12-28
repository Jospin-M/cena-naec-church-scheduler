package org.cenanaec.android

import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import org.cenanaec.ui.App
import org.cenanaec.ui.AuthenticatedApp
import org.cenanaec.shared.auth.EntraConfiguration
import org.cenanaec.shared.repository.cache.androidSchedulingCache
import org.cenanaec.ui.settings.CenaSettingsStore

/** Android UI host using the graph owned by the Application rather than an Activity-local store. */
class MainActivity : ComponentActivity() {
    private val signInBrowser = AndroidSignInBrowser(this)
    private var returnedFromBrowser = false
    /**
     * Installs the shared Compose root with the existing process-owned dependencies.
     *
     * @param savedInstanceState Previously saved Activity state, if Android is recreating the host.
     * Activity recreation reuses the Application graph; UI holders still belong to their screen scopes.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val application = application as CenaNaecApplication
        val preferences = getSharedPreferences("cena_settings", MODE_PRIVATE)
        val settings = object : CenaSettingsStore {
            /** Reads one user-scoped value from Android preferences. */
            override fun read(key: String): String? = preferences.getString(key, null)

            /** Updates the in-memory value and schedules the Android disk write. */
            override fun write(key: String, value: String) {
                preferences.edit().putString(key, value).apply()
            }
        }
        val configuration = getString(R.string.cena_entra_client_id).takeIf(String::isNotBlank)?.let(::EntraConfiguration)
        val schedulingCache = configuration?.let { androidSchedulingCache(application) }
        setContent {
            val back: @Composable (Boolean, () -> Unit) -> Unit = { enabled, onBack ->
                BackHandler(enabled = enabled, onBack = onBack)
            }
            if (configuration != null) {
                AuthenticatedApp(configuration, getString(R.string.cena_api_base_url), signInBrowser, settings, back,
                    schedulingCache)
            } else {
                App(application.dependencies, application.session, settingsStore = settings, systemBack = back)
            }
        }
    }

    /** Completes an active transaction when the browser redirects to the app. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == Intent.ACTION_VIEW) intent.dataString?.let(signInBrowser::complete)
    }

    /** Records that the app yielded the foreground while the browser was active. */
    override fun onPause() {
        returnedFromBrowser = signInBrowser.pending
        super.onPause()
    }

    /** Clears a cancelled browser transaction when the user returns without a callback. */
    override fun onResume() {
        super.onResume()
        if (returnedFromBrowser) signInBrowser.cancel()
        returnedFromBrowser = false
    }
}
