package org.cenanaec.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.cenanaec.shared.auth.*
import org.cenanaec.shared.model.TeamRole
import org.cenanaec.shared.navigation.FakeNavigationSession
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.shared.repository.remote.*
import org.cenanaec.ui.components.CenaPasswordField
import org.cenanaec.ui.components.CenaTextField
import org.cenanaec.ui.settings.CenaSettingsStore
import org.cenanaec.ui.theme.CenaTheme

private class SignedIn(
    val scheduling: AuthenticatedScheduling,
    val account: SchedulingAccount,
    val expiresIn: Long,
)

/** Hosts the sign-in form and replaces it with an isolated API-backed app after sign-in. */
@Composable
fun AuthenticatedApp(
    configuration: EntraConfiguration,
    apiBaseUrl: String,
    browser: SignInBrowser,
    settingsStore: CenaSettingsStore?,
    systemBack: @Composable (Boolean, () -> Unit) -> Unit = { _, _ -> },
) {
    val auth = remember(configuration) { EntraSignIn(configuration) }
    val scope = rememberCoroutineScope()
    var signedIn by remember { mutableStateOf<SignedIn?>(null) }
    var chosenTeam by remember(signedIn) { mutableStateOf<SchedulingTeam?>(null) }
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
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
            signedIn = null
            notice = "Your session expired. Sign in again."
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
    val start: (Boolean) -> Unit = { useBrowser ->
        if (!busy) {
            busy = true
            notice = null
            val submittedPassword = password
            password = ""
            visible = false
            scope.launch {
                try {
                    val result = if (useBrowser) SignInResult.BrowserRequired else auth.password(email.trim(), submittedPassword)
                    if (result != SignInResult.BrowserRequired) {
                        finish(result)
                    } else {
                        val proof = browser.proof()
                        browser.open(auth.authorizationUrl(proof)) { callback ->
                            scope.launch {
                                try {
                                    if (callback != null) finish(auth.complete(callback, proof))
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    notice = "Sign-in could not be completed. Try again."
                                } finally {
                                    busy = false
                                }
                            }
                        }
                        return@launch
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    notice = "Sign-in could not be completed. Check your connection and try again."
                }
                busy = false
            }
        }
    }
    if (current == null) {
        SignInLayout {
            Text("Sign in", style = MaterialTheme.typography.headlineMedium)
            CenaTextField(email, { email = it }, "Email", Modifier.fillMaxWidth(), enabled = !busy,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            CenaPasswordField(password, { password = it }, "Password", visible, { visible = it },
                "Show password", "Hide password", Modifier.fillMaxWidth(), enabled = !busy)
            Button({ start(false) }, Modifier.fillMaxWidth(), enabled = !busy && email.isNotBlank() && password.isNotEmpty()) {
                Text("Sign in")
            }
            OutlinedButton({ start(true) }, Modifier.fillMaxWidth(), enabled = !busy) { Text("Continue with Google") }
            if (busy) CircularProgressIndicator()
            notice?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    } else {
        val team = chosenTeam ?: current.account.teams.singleOrNull()
        if (team != null) {
            key(team.id) {
                val session = FakeNavigationSession(team.memberId ?: current.account.userId, team.id,
                    if (team.canManage) TeamRole.LEADER else TeamRole.MEMBER)
                val dependencies = remember(current, team) { current.scheduling.dependencies(team) }
                App(dependencies, session, settingsStore = settingsStore,
                    onSignOut = { signedIn = null }, systemBack = systemBack)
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
                TextButton({ signedIn = null }) { Text("Sign out") }
            }
        }
    }
}

/** Applies the app theme and keeps the form reachable when the keyboard occupies the viewport. */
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
