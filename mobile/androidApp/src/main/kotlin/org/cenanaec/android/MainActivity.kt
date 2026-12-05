package org.cenanaec.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import org.cenanaec.ui.App
import org.cenanaec.ui.settings.CenaSettingsStore

/** Android UI host using the graph owned by the Application rather than an Activity-local store. */
class MainActivity : ComponentActivity() {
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
        setContent {
            App(application.dependencies, application.session, settingsStore = settings) { enabled, onBack ->
                BackHandler(enabled = enabled, onBack = onBack)
            }
        }
    }
}
