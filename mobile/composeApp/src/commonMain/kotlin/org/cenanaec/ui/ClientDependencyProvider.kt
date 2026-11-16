package org.cenanaec.ui

import androidx.compose.runtime.staticCompositionLocalOf
import org.cenanaec.shared.di.ClientDependencies

/**
 * Composition key for the graph explicitly supplied to App by its platform owner.
 *
 * This is not a global graph: nested composition roots may provide different instances.
 * Consumers obtain repository bindings/factories from the current root and supply their
 * own screen lifecycle scope when creating holders. Reading without a provider fails
 * immediately rather than silently constructing an unrelated repository store.
 */
val LocalClientDependencies = staticCompositionLocalOf<ClientDependencies> {
    error("ClientDependencies must be supplied by the App composition root")
}
