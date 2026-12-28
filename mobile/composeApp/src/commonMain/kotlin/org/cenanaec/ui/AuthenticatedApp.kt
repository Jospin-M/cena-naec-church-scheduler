package org.cenanaec.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.cenanaec.shared.auth.*
import org.cenanaec.shared.di.dependencies
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.shared.repository.cache.SchedulingCacheDao
import org.cenanaec.shared.repository.remote.*
import org.cenanaec.ui.settings.CenaSettingsStore
import org.cenanaec.ui.theme.CenaTheme
import kotlin.coroutines.resume

private class SignedIn(
    val scheduling: AuthenticatedScheduling,
    val account: SchedulingAccount,
    val expiresIn: Long,
)

/**
 * Hosts Entra sign-in and account forms, then opens an isolated authenticated scheduling session.
 *
 * @param configuration Public registration for the current tenant.
 * @param apiBaseUrl Scheduling service used after token validation.
 * @param browser Platform browser for hosted account actions and sign-in fallback.
 * @param settingsStore Optional local settings persistence for signed-in users.
 * @param systemBack Platform back handler for the current form or authenticated screen.
 * @param schedulingCache App-local cache opened by the platform host.
 */
@Composable
fun AuthenticatedApp(
    configuration: EntraConfiguration,
    apiBaseUrl: String,
    browser: SignInBrowser,
    settingsStore: CenaSettingsStore?,
    systemBack: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
    schedulingCache: SchedulingCacheDao? = null,
) {
    val auth = remember(configuration) { EntraSignIn(configuration) }
    val scope = rememberCoroutineScope()
    var signedIn by remember { mutableStateOf<SignedIn?>(null) }
    var chosenTeam by remember(signedIn) { mutableStateOf<SchedulingTeam?>(null) }
    var email by remember { mutableStateOf("") }
    var screen by remember { mutableStateOf(AuthenticationScreen.SignIn) }
    var accountStep by remember { mutableStateOf<AccountStep?>(null) }
    var busy by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }

    DisposableEffect(auth, browser) {
        onDispose {
            browser.cancel()
            auth.close()
        }
    }
    val current = signedIn
    DisposableEffect(current) { onDispose { current?.scheduling?.close() } }
    LaunchedEffect(current) {
        if (current != null) {
            delay(current.expiresIn.coerceAtMost(Long.MAX_VALUE / 1000) * 1000)
            current.scheduling.clearCache()
            signedIn = null
            notice = "Your session expired. Sign in again."
        }
    }
    LaunchedEffect(current) {
        if (current != null) {
            current.scheduling.reauthentication.first { it }
            current.scheduling.clearCache()
            signedIn = null
            notice = "Your session is no longer valid. Sign in again."
        }
    }

    val finish: suspend (SignInResult) -> Unit = { result ->
        when (result) {
            is SignInResult.Success -> {
                val connection = AuthenticatedScheduling(apiBaseUrl, result.token.value)
                try {
                    val response = connection.account()
                    if (response is RepositoryResult.Success) {
                        signedIn = SignedIn(connection, response.value, result.token.expiresIn)
                        email = ""
                        screen = AuthenticationScreen.SignIn
                        accountStep = null
                    } else {
                        notice = "The scheduling API could not load your account."
                    }
                } finally {
                    if (signedIn?.scheduling !== connection) connection.close()
                }
            }
            SignInResult.InvalidCredentials -> notice = "Check your email and password."
            else -> notice = "Sign-in could not be completed. Try again."
        }
    }
    val hosted: suspend (Boolean, String?) -> Unit = { createAccount, hint ->
        val proof = browser.proof()
        val callback = browser.awaitCallback(auth.authorizationUrl(proof, createAccount, hint))
        if (callback != null) finish(auth.complete(callback, proof))
    }
    val applyAccountStep: suspend (AccountStep) -> Unit = { next ->
        when (next) {
            is AccountStep.EmailCode -> {
                accountStep = next
                screen = AuthenticationScreen.Verification
            }
            is AccountStep.NewPassword -> {
                accountStep = next
                screen = AuthenticationScreen.NewPassword
            }
            AccountStep.Complete -> {
                notice = if (accountStep is AccountStep.NewPassword) {
                    "Password updated. Sign in with your new password."
                } else "Account created. Sign in to continue."
                accountStep = null
                screen = AuthenticationScreen.SignIn
            }
            AccountStep.UseBrowser -> {
                val signingUp = screen == AuthenticationScreen.SignUp ||
                    (accountStep as? AccountStep.EmailCode)?.flow == AccountFlow.SignUp
                notice = if (signingUp) "Complete registration in the browser." else "Choose Forgot password in the browser."
                hosted(signingUp, email)
            }
            is AccountStep.Retry -> notice = next.message
            is AccountStep.Restart -> {
                screen = when (val previous = accountStep) {
                    is AccountStep.EmailCode -> if (previous.flow == AccountFlow.SignUp) AuthenticationScreen.SignUp else AuthenticationScreen.Recovery
                    is AccountStep.NewPassword -> AuthenticationScreen.Recovery
                    else -> screen
                }
                accountStep = null
                notice = next.message
            }
        }
    }
    val navigate: (AuthenticationScreen, String) -> Unit = { destination, address ->
        screen = destination
        email = address
        accountStep = null
        notice = null
    }
    val start: (AuthenticationRequest) -> Unit = { request ->
        if (!busy) {
            busy = true
            notice = null
            scope.launch {
                try {
                    when (request) {
                        is AuthenticationRequest.SignIn -> {
                            email = request.email
                            val result = auth.password(request.email, request.password)
                            if (result == SignInResult.BrowserRequired) hosted(false, request.email) else finish(result)
                        }
                        is AuthenticationRequest.SignUp -> {
                            email = request.email
                            applyAccountStep(auth.accountActions.signUp(request.email, request.password,
                                request.firstName, request.lastName, request.phone))
                        }
                        is AuthenticationRequest.Recovery -> {
                            email = request.email
                            applyAccountStep(auth.accountActions.recover(request.email))
                        }
                        is AuthenticationRequest.Verify -> (accountStep as? AccountStep.EmailCode)?.let {
                            applyAccountStep(auth.accountActions.verify(it, request.code))
                        }
                        is AuthenticationRequest.Reset -> (accountStep as? AccountStep.NewPassword)?.let {
                            applyAccountStep(auth.accountActions.reset(it, request.password))
                        }
                        AuthenticationRequest.Google -> hosted(false, null)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    notice = "This request couldn’t be completed. Check your connection and try again."
                } finally {
                    busy = false
                }
            }
        }
    }
    if (current == null) {
        systemBack(screen != AuthenticationScreen.SignIn && !busy) { navigate(AuthenticationScreen.SignIn, email) }
        AuthenticationForm(screen, email, busy, notice, navigate, start)
    } else {
        val signOut: () -> Unit = {
            scope.launch {
                current.scheduling.clearCache()
                if (signedIn === current) signedIn = null
            }
        }
        val team = chosenTeam ?: current.account.teams.singleOrNull()
        if (team != null) {
            key(team.id) {
                val session = FakeNavigationSession(team.memberId ?: current.account.userId, team.id,
                    if (team.canManage) TeamRole.LEADER else TeamRole.MEMBER)
                val dependencies = remember(current, team, schedulingCache) {
                    schedulingCache?.let { current.scheduling.useCache(it, current.account.userId, team) }
                    current.scheduling.dependencies(team)
                }
                App(dependencies, session, settingsStore = settingsStore,
                    onSignOut = signOut, systemBack = systemBack)
            }
        } else {
            SignInLayout {
                if (current.account.teams.isEmpty()) {
                    Text("You don’t have access to a scheduling team yet.")
                } else {
                    Text("Choose a team", style = MaterialTheme.typography.headlineMedium)
                    current.account.teams.forEach { item ->
                        OutlinedButton({ chosenTeam = item }, Modifier.fillMaxWidth()) { Text(item.name) }
                    }
                }
                TextButton(signOut) { Text("Sign out") }
            }
        }
    }
}

/**
 * Suspends while the platform browser owns the user interaction.
 * @param url Hosted Entra authorization URL with request-bound PKCE state.
 * @return The callback on completion, or null if the user cancels.
 */
private suspend fun SignInBrowser.awaitCallback(url: String): String? =
    suspendCancellableCoroutine { pending ->
        pending.invokeOnCancellation { cancel() }
        open(url) { if (pending.isActive) pending.resume(it) }
    }

/**
 * Applies the app theme to the signed-in team chooser and supports scrolling.
 * @param content Team choices or the account's no-membership message.
 */
@Composable
private fun SignInLayout(content: @Composable ColumnScope.() -> Unit) {
    CenaTheme {
        Surface(Modifier.fillMaxSize()) {
            Column(
                Modifier.safeDrawingPadding().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = content,
            )
        }
    }
}
