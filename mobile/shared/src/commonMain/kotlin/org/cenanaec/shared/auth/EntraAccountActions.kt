package org.cenanaec.shared.auth

import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/** Native account flows that use an out-of-band email code. */
enum class AccountFlow(internal val path: String, internal val challenges: String) {
    SignUp("signup/v1.0", "oob password redirect"),
    Recovery("resetpassword/v1.0", "oob redirect"),
}

/** Reported steps contain no provider diagnostic strings and keep opaque tokens in memory only. */
sealed interface AccountStep {
    class EmailCode internal constructor(val flow: AccountFlow, internal val token: String) : AccountStep
    class NewPassword internal constructor(internal val token: String) : AccountStep
    data object Complete : AccountStep
    data object UseBrowser : AccountStep
    class Retry(val message: String) : AccountStep
    class Restart(val message: String) : AccountStep
}

/** Uses the configured Entra tenant's native sign-up and self-service password reset endpoints. */
class EntraAccountActions internal constructor(
    private val submit: suspend (String, List<Pair<String, String>>) -> JsonObject,
) {
    /**
     * Submits the sign-up form and requests email verification.
     *
     * @param email Customer sign-in address.
     * @param password Initial account credential, sent only to Entra.
     * @param firstName Given name in the customer profile.
     * @param lastName Surname in the customer profile.
     * @param phone Optional phone number in international format.
     * @return The email-code step, a browser fallback, or an actionable failure.
     */
    suspend fun signUp(email: String, password: String, firstName: String, lastName: String, phone: String): AccountStep {
        val attributes = buildJsonObject {
            put("displayName", "$firstName $lastName")
            put("givenName", firstName)
            put("surname", lastName)
            if (phone.isNotBlank()) put("mobilePhone", phone)
        }
        return start(AccountFlow.SignUp, email, listOf("password" to password, "attributes" to attributes.toString()))
    }

    /**
     * Requests a recovery code for a password account.
     * @param email Sign-in address to verify through Entra.
     * @return The code entry step or an actionable failure.
     */
    suspend fun recover(email: String): AccountStep = start(AccountFlow.Recovery, email)

    /**
     * Starts a flow and requests the supported email challenge before showing a code field.
     * @param flow Account endpoint family and permitted challenges.
     * @param email Customer address.
     * @param form Additional sign-up fields, empty for recovery.
     * @return Next screen state based on Entra's response.
     */
    private suspend fun start(
        flow: AccountFlow,
        email: String,
        form: List<Pair<String, String>> = emptyList(),
    ): AccountStep {
        val initial = submit("${flow.path}/start", listOf("username" to email, "challenge_type" to flow.challenges) + form)
        val firstToken = initial.continuation() ?: return initial.failure()
        val challenge = submit("${flow.path}/challenge",
            listOf("continuation_token" to firstToken, "challenge_type" to flow.challenges))
        val token = challenge.continuation()
        return if (challenge.field("challenge_type") == "oob" && token != null) {
            AccountStep.EmailCode(flow, token)
        } else challenge.failure()
    }

    /**
     * Verifies the one-time code with the continuation issued for this screen.
     * @param step Active provider challenge, valid only for this flow.
     * @param code Code entered by the customer.
     * @return Sign-up completion, the new-password step, or retry/restart instructions.
     */
    suspend fun verify(step: AccountStep.EmailCode, code: String): AccountStep {
        val response = submit("${step.flow.path}/continue",
            listOf("continuation_token" to step.token, "grant_type" to "oob", "oob" to code))
        val continuation = response.continuation() ?: return response.failure()
        return if (step.flow == AccountFlow.Recovery) AccountStep.NewPassword(continuation) else AccountStep.Complete
    }

    /**
     * Sends the new credential and reports completion only after the tenant confirms it.
     *
     * Polling follows Entra's interval and cancels when the caller leaves or the time limit elapses.
     * @param step Recovery continuation following verified email ownership.
     * @param password New credential confirmed by the customer.
     * @return Completion, a retryable password error, or an indeterminate result requiring restart.
     */
    suspend fun reset(step: AccountStep.NewPassword, password: String): AccountStep {
        val submitted = submit("${AccountFlow.Recovery.path}/submit",
            listOf("continuation_token" to step.token, "new_password" to password))
        val token = submitted.continuation() ?: return submitted.failure()
        val seconds = submitted.field("poll_interval")?.toLongOrNull()?.coerceAtLeast(1) ?: 2
        // Never poll faster than the provider allows, or wait longer than the overall deadline.
        val interval = seconds.coerceAtMost(61) * 1_000
        return withTimeoutOrNull(60_000) {
            var result = pollReset(token, interval)
            while (result == null) result = pollReset(token, interval)
            result
        } ?: AccountStep.Restart("Password reset couldn’t be confirmed. Try signing in with your new password.")
    }

    /**
     * Waits before checking a submitted password change.
     * @param token Continuation issued by the reset submission.
     * @param interval Provider's minimum interval in milliseconds.
     * @return A terminal result, or null while the provider is processing the change.
     */
    private suspend fun pollReset(token: String, interval: Long): AccountStep? {
        delay(interval)
        val response = submit("${AccountFlow.Recovery.path}/poll_completion", listOf("continuation_token" to token))
        return when (response.field("status")) {
            "succeeded" -> AccountStep.Complete
            "not_started", "in_progress" -> null
            else -> response.failure()
        }
    }

    /** @return A continuation usable only on a successful, non-redirect response. */
    private fun JsonObject.continuation(): String? = field("continuation_token")
        ?.takeIf { it.isNotBlank() && field("error") == null && field("challenge_type") != "redirect" }

    /** Maps provider codes to stable, non-sensitive messages without revealing recovery account existence. */
    private fun JsonObject.failure(): AccountStep = when {
        field("challenge_type") == "redirect" -> AccountStep.UseBrowser
        field("suberror") == "invalid_oob_value" -> AccountStep.Retry("Check the verification code and try again.")
        field("error") in setOf("password_is_invalid", "password_too_weak", "password_banned") ->
            AccountStep.Retry("Choose a different password that meets the account requirements.")
        else -> AccountStep.Restart("This request couldn’t be completed. Check the details and try again.")
    }

    /**
     * @param name Provider JSON field name.
     * @return Scalar text when available.
     */
    private fun JsonObject.field(name: String): String? = (get(name) as? JsonPrimitive)?.contentOrNull
}
