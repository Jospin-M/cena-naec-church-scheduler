package org.cenanaec.ui.navigation

/**
 * The approved top-level destinations, in visual/traversal order, shared by members and leaders.
 *
 * Destination visibility is not an authorization grant. Screens and the role-aware router own
 * action permissions and content filtering. Stable enum identities keep navigation independent
 * of localized labels; this type does not hold routes, back stacks or authenticated-user state.
 */
enum class CenaDestination { Home, Schedule, Events, Team, Settings }

/**
 * Caller-localized visible labels and accessible names for the five approved destinations.
 *
 * Supply nonblank names suitable for screen readers. Labels never determine destination identity
 * or permissions and do not create navigation state.
 *
 * @param home Home tab name.
 * @param schedule Schedule tab name.
 * @param events Events tab name.
 * @param team Team tab name.
 * @param settings Settings tab name.
 */
data class CenaNavigationLabels(
    val home: String,
    val schedule: String,
    val events: String,
    val team: String,
    val settings: String,
)
