package org.cenanaec.android

import android.app.Application
import org.cenanaec.shared.di.ClientDependencies
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.navigation.FakeNavigationSession

/**
 * Android process owner of the scheduling API dependency graph.
 *
 * The graph is shared across activity recreation. The debug build defaults to the emulator
 * host, while an empty configured origin selects the in-memory demo.
 */
class CenaNaecApplication : Application() {
    /** Session bindings shared by activities in this application process. */
    val dependencies: ClientDependencies by lazy {
        getString(R.string.cena_api_base_url).takeIf(String::isNotBlank)?.let { ClientDependencies.remote(it) }
            ?: ClientDependencies.appDemo()
    }

    /** Local development identity used by the unauthenticated scheduling API. */
    val session: FakeNavigationSession by lazy {
        FakeNavigationSession(getString(R.string.cena_api_user_id), getString(R.string.cena_api_team_id),
            TeamRole.valueOf(getString(R.string.cena_api_role)))
    }
}
