package org.cenanaec.android

import android.app.Application
import org.cenanaec.shared.di.ClientDependencies

/**
 * Android process owner of the Phase 2 dependency graph.
 *
 * Lazy initialization creates the demo store once per Application instance, preserving
 * in-memory changes across activity recreation. Process death still discards fake data;
 * no Activity, UI scope, or state holder is retained by this owner.
 */
class CenaNaecApplication : Application() {
    /** Session bindings shared by activities in this application process. */
    val dependencies: ClientDependencies by lazy { ClientDependencies.appDemo() }
}
