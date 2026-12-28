package org.cenanaec.ui.layout

import org.cenanaec.shared.repository.RepositoryError
import org.cenanaec.shared.state.UiError
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * Gives scheduling errors an actionable message while keeping request details private.
 * @param fallback Contextual message for failures without a more specific user action.
 * @return The message to display next to the failed read or write.
 */
internal fun UiError?.message(fallback: String): String = when ((this as? UiError.Repository)?.error) {
    RepositoryError.SIGN_IN_REQUIRED -> "Sign in again to continue."
    RepositoryError.FORBIDDEN -> "You no longer have access to this scheduling information."
    RepositoryError.NOT_FOUND -> "This scheduling item is no longer available."
    RepositoryError.INVALID_INPUT, RepositoryError.INVALID_REFERENCE -> "Check your selection and try again."
    RepositoryError.CONFLICT -> "The schedule changed. Refresh it and try again."
    RepositoryError.OFFLINE -> "You’re offline. Reconnect and try again."
    RepositoryError.TIMEOUT -> "The server took too long to respond. Refresh before trying again."
    RepositoryError.SERVER_ERROR -> "The scheduling service is temporarily unavailable."
    RepositoryError.INVALID_RESPONSE -> "The scheduling service returned an unexpected response."
    else -> fallback
}

/**
 * Reports the time of the oldest snapshot informing a read-only screen.
 * @param updatedAt Last successful server refresh for the snapshot.
 * @return The cached-read label and a timestamp in UTC.
 */
internal fun staleScheduleMessage(updatedAt: Instant): String =
    "Saved schedule · updated ${updatedAt.toLocalDateTime(TimeZone.UTC).toString().take(16).replace('T', ' ')} UTC"
