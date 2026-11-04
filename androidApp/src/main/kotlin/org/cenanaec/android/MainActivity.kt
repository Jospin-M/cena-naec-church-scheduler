package org.cenanaec.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import org.cenanaec.ui.App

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
        val dependencies = (application as CenaNaecApplication).dependencies
        setContent {
            App(dependencies) { enabled, onBack ->
                BackHandler(enabled = enabled, onBack = onBack)
            }
        }
    }
}
