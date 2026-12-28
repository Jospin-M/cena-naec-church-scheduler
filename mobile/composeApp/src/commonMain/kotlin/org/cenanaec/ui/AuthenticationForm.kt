package org.cenanaec.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.cenanaec.ui.components.CenaPasswordField
import org.cenanaec.ui.components.CenaPrimaryButton
import org.cenanaec.ui.components.CenaTextField
import org.cenanaec.ui.resources.*
import org.cenanaec.ui.theme.CenaTheme
import org.jetbrains.compose.resources.painterResource

/** Visible authentication screens, including provider verification and password-change steps. */
enum class AuthenticationScreen(
    internal val title: String,
    internal val action: String,
    internal val hasEmail: Boolean = false,
    internal val hasPassword: Boolean = false,
    internal val hasBackBar: Boolean = false,
) {
    SignIn("Welcome back", "Sign In", hasEmail = true, hasPassword = true),
    SignUp("Create your account", "Create account", hasEmail = true, hasPassword = true),
    Recovery("Reset your password", "Send reset code", hasEmail = true, hasBackBar = true),
    Verification("Verify your email", "Verify code", hasBackBar = true),
    NewPassword("Choose a new password", "Reset password", hasPassword = true, hasBackBar = true),
}

/** Validated form submissions. Credential-bearing requests use ordinary classes to avoid printing values. */
sealed interface AuthenticationRequest {
    class SignIn(val email: String, val password: String) : AuthenticationRequest
    class SignUp(val firstName: String, val lastName: String, val email: String, val phone: String, val password: String) :
        AuthenticationRequest
    class Recovery(val email: String) : AuthenticationRequest
    class Verify(val code: String) : AuthenticationRequest
    class Reset(val password: String) : AuthenticationRequest
    data object Google : AuthenticationRequest
}

private val AuthLink = Color(0xFFD80621)
private val AuthInk = Color(0xFF252630)

/**
 * Renders the mobile authentication screens from Figma and submits validated input.
 * Credentials stay in composition memory and are cleared on submission or navigation.
 *
 * @param screen Active screen to present.
 * @param initialEmail Email retained during navigation, without any credentials.
 * @param busy Whether a request is in progress, disabling edits and repeat submissions.
 * @param notice Sanitized status from the caller, announced to accessibility services.
 * @param onNavigate Receives the destination and current non-secret email.
 * @param onSubmit Receives a validated form action. Networking is owned by the caller.
 */
@Composable
fun AuthenticationForm(
    screen: AuthenticationScreen,
    initialEmail: String,
    busy: Boolean,
    notice: String?,
    onNavigate: (AuthenticationScreen, String) -> Unit,
    onSubmit: (AuthenticationRequest) -> Unit,
) {
    key(screen) {
        var email by remember(initialEmail) { mutableStateOf(initialEmail) }
        var firstName by remember { mutableStateOf("") }
        var lastName by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var international by remember { mutableStateOf(false) }
        var password by remember { mutableStateOf("") }
        var confirmation by remember { mutableStateOf("") }
        var code by remember { mutableStateOf("") }
        var visible by remember { mutableStateOf(false) }
        var confirmVisible by remember { mutableStateOf(false) }
        var validation by remember { mutableStateOf<String?>(null) }
        val focus = LocalFocusManager.current

        val submit: () -> Unit = {
            val address = email.trim()
            val digits = phone.filter(Char::isDigit)
            val normalizedPhone = if (phone.isBlank()) "" else if (international) "+$digits" else "+1$digits"
            val validEmail = address.substringBefore('@').isNotEmpty() &&
                address.substringAfter('@', "").contains('.') && address.none(Char::isWhitespace)
            validation = when {
                screen == AuthenticationScreen.SignUp && (firstName.isBlank() || lastName.isBlank()) ->
                    "Enter your first and last name."
                screen.hasEmail && !validEmail -> "Enter a valid email address."
                screen == AuthenticationScreen.SignUp && phone.isNotBlank() &&
                    (if (international) digits.length !in 7..15 else digits.length != 10) ->
                    "Enter a valid phone number."
                screen.hasPassword && password.isEmpty() -> "Enter your password."
                screen == AuthenticationScreen.NewPassword && password != confirmation -> "The passwords don’t match."
                screen == AuthenticationScreen.Verification && code.isBlank() -> "Enter the verification code."
                else -> null
            }
            if (validation == null) {
                val request = when (screen) {
                    AuthenticationScreen.SignIn -> AuthenticationRequest.SignIn(address, password)
                    AuthenticationScreen.SignUp ->
                        AuthenticationRequest.SignUp(firstName.trim(), lastName.trim(), address, normalizedPhone, password)
                    AuthenticationScreen.Recovery -> AuthenticationRequest.Recovery(address)
                    AuthenticationScreen.Verification -> AuthenticationRequest.Verify(code.trim())
                    AuthenticationScreen.NewPassword -> AuthenticationRequest.Reset(password)
                }
                password = ""
                confirmation = ""
                visible = false
                confirmVisible = false
                code = ""
                focus.clearFocus()
                onSubmit(request)
            }
        }

        CenaTheme {
            Surface(Modifier.fillMaxSize(), color = CenaTheme.colors.screen) {
                Box(Modifier.safeDrawingPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
                    val scroll = rememberScrollState()
                    Column(
                        Modifier.widthIn(max = 440.dp).fillMaxWidth().fillMaxHeight().verticalScroll(scroll)
                            .padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (screen.hasBackBar) {
                            Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = { onNavigate(AuthenticationScreen.SignIn, email.trim()) },
                                    enabled = !busy,
                                    modifier = Modifier.offset(x = (-24).dp),
                                ) {
                                    Image(painterResource(Res.drawable.auth_back), "Back to sign in", Modifier.size(10.dp, 18.dp))
                                }
                            }
                            Spacer(Modifier.height(21.dp))
                        }
                        if (screen.hasBackBar) {
                            Image(painterResource(Res.drawable.auth_recovery_logo), "CENA NAEC", Modifier.size(155.dp, 54.dp))
                        } else {
                            Image(painterResource(Res.drawable.auth_logo), "CENA NAEC", Modifier.size(182.dp, 66.dp))
                        }
                        Spacer(Modifier.height(if (screen == AuthenticationScreen.SignUp) 16.dp else if (screen.hasBackBar) 18.dp else 20.dp))
                        Text(
                            screen.title,
                            style = if (screen == AuthenticationScreen.SignIn) CenaTheme.typography.signInHeading else CenaTheme.typography.authHeading,
                            textAlign = TextAlign.Center,
                        )
                        when (screen) {
                            AuthenticationScreen.SignIn -> {
                                Spacer(Modifier.height(7.dp))
                                Text("Sign in to your account", style = CenaTheme.typography.regular15p5491304397583)
                                Spacer(Modifier.height(45.dp))
                            }
                            AuthenticationScreen.SignUp -> Spacer(Modifier.height(45.dp))
                            else -> {
                                Spacer(Modifier.height(16.dp))
                                val detail = when (screen) {
                                    AuthenticationScreen.Recovery -> "Enter your email address and we’ll send you a code to reset your password."
                                    AuthenticationScreen.Verification -> "Enter the verification code sent to your email address."
                                    else -> "Enter and confirm your new password."
                                }
                                Text(detail, Modifier.fillMaxWidth(), style = CenaTheme.typography.regular15Line21)
                                Spacer(Modifier.height(40.dp))
                            }
                        }

                        if (screen == AuthenticationScreen.SignUp) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CenaTextField(firstName, { firstName = it }, "First name", Modifier.weight(1f), enabled = !busy)
                                CenaTextField(lastName, { lastName = it }, "Last name", Modifier.weight(1f), enabled = !busy)
                            }
                            Spacer(Modifier.height(16.dp))
                        }
                        if (screen.hasEmail) {
                            CenaTextField(
                                email, { email = it }, "Email address", Modifier.fillMaxWidth(), enabled = !busy,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                minHeight = if (screen == AuthenticationScreen.Recovery) 50.dp else 48.dp,
                            )
                        }
                        if (screen == AuthenticationScreen.SignUp) {
                            Spacer(Modifier.height(16.dp))
                            CenaTextField(
                                phone, { phone = it }, "Phone number", Modifier.fillMaxWidth(), enabled = !busy,
                                placeholder = if (international) "+00 000 000 000" else "(780) 555-0196",
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                leadingIcon = { CountryCode(international, !busy) { international = it } },
                            )
                        }
                        if (screen.hasPassword) {
                            if (screen != AuthenticationScreen.NewPassword) {
                                Spacer(Modifier.height(if (screen == AuthenticationScreen.SignIn) 14.dp else 16.dp))
                            }
                            CenaPasswordField(
                                password, { password = it },
                                if (screen == AuthenticationScreen.NewPassword) "New password" else "Password",
                                visible, { visible = it }, "Show password", "Hide password",
                                Modifier.fillMaxWidth(), enabled = !busy,
                            )
                        }
                        if (screen == AuthenticationScreen.NewPassword) {
                            Spacer(Modifier.height(16.dp))
                            CenaPasswordField(
                                confirmation, { confirmation = it }, "Confirm password", confirmVisible, { confirmVisible = it },
                                "Show confirmed password", "Hide confirmed password", Modifier.fillMaxWidth(), enabled = !busy,
                            )
                        }
                        if (screen == AuthenticationScreen.Verification) {
                            CenaTextField(
                                code, { code = it }, "Verification code", Modifier.fillMaxWidth(),
                                enabled = !busy, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            )
                        }
                        if (screen == AuthenticationScreen.SignIn) {
                            Text(
                                "Forgot password?",
                                Modifier.align(Alignment.End)
                                    .clickable(enabled = !busy, role = Role.Button) {
                                        onNavigate(AuthenticationScreen.Recovery, email.trim())
                                    }
                                    .padding(vertical = 12.dp, horizontal = 2.dp),
                                style = CenaTheme.typography.medium15p036521911621094, color = AuthInk,
                            )
                            Spacer(Modifier.height(16.dp))
                        } else Spacer(Modifier.height(24.dp))
                        CenaPrimaryButton(
                            screen.action,
                            submit, Modifier.fillMaxWidth(), enabled = !busy,
                            minHeight = when (screen) {
                                AuthenticationScreen.SignUp -> 48.dp
                                AuthenticationScreen.Recovery -> 50.dp
                                else -> CenaTheme.dimensions.authButtonHeight
                            },
                        )
                        if (screen == AuthenticationScreen.SignIn) {
                            GoogleAlternative(!busy) {
                                password = ""
                                visible = false
                                focus.clearFocus()
                                onSubmit(AuthenticationRequest.Google)
                            }
                        }
                        if (screen == AuthenticationScreen.SignIn || screen == AuthenticationScreen.SignUp) {
                            val signingIn = screen == AuthenticationScreen.SignIn
                            Spacer(Modifier.height(if (signingIn) 20.dp else 16.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    if (signingIn) "Don't have an account?" else "Already have an account?",
                                    style = if (signingIn) CenaTheme.typography.regular15p378260612487793 else CenaTheme.typography.regular14,
                                    color = if (signingIn) AuthInk else Color(0xFF555555),
                                )
                                Text(
                                    if (signingIn) "Sign up" else "Sign in",
                                    Modifier.clickable(enabled = !busy, role = Role.Button) {
                                        onNavigate(if (signingIn) AuthenticationScreen.SignUp else AuthenticationScreen.SignIn, email.trim())
                                    }.padding(horizontal = 5.dp, vertical = 12.dp),
                                    color = AuthLink,
                                    style = if (signingIn) CenaTheme.typography.semiBold15p720000267028809 else CenaTheme.typography.semiBold14,
                                )
                            }
                        }
                        if (busy) {
                            Spacer(Modifier.height(12.dp))
                            CircularProgressIndicator(Modifier.size(24.dp))
                        }
                        (validation ?: notice)?.let {
                            Text(
                                it, Modifier.fillMaxWidth().padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                                color = AuthInk, style = CenaTheme.typography.regular14,
                            )
                        }
                        Spacer(Modifier.height(24.dp))
                    }
                }
            }
        }
    }
}

/**
 * Renders the separator and the original multicolor Google asset at the specified size.
 * @param enabled Whether the browser action is available.
 * @param onClick Opens the tenant's hosted provider picker.
 */
@Composable
private fun GoogleAlternative(enabled: Boolean, onClick: () -> Unit) {
    Spacer(Modifier.height(24.dp))
    Row(
        Modifier.fillMaxWidth().heightIn(min = 30.7565.dp),
        horizontalArrangement = Arrangement.spacedBy(18.7957.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HorizontalDivider(Modifier.weight(1f), thickness = 1.196.dp, color = Color(0xFFE8EAF0))
        Text("or", style = CenaTheme.typography.authButton, color = Color(0xFF111111))
        HorizontalDivider(Modifier.weight(1f), thickness = 1.196.dp, color = Color(0xFFE8EAF0))
    }
    Spacer(Modifier.height(18.dp))
    OutlinedButton(
        onClick, Modifier.fillMaxWidth().heightIn(min = 52.97.dp), enabled = enabled,
        shape = CenaTheme.shapes.r5p126087188720703, border = BorderStroke(1.196.dp, CenaTheme.colors.divider),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF080808)),
    ) {
        Image(painterResource(Res.drawable.auth_google), null, Modifier.size(23.9217.dp))
        Spacer(Modifier.width(17.087.dp))
        Text("Continue with Google", style = CenaTheme.typography.semiBold15p890869140625)
    }
}

/**
 * Shows the default Canadian prefix from Figma with an option for a full international number.
 * @param international Whether the field accepts a full country code.
 * @param enabled Whether number format may change during the current request.
 * @param onSelect Updates the number format without retaining a second phone field.
 */
@Composable
private fun CountryCode(international: Boolean, enabled: Boolean, onSelect: (Boolean) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Row(
            Modifier.heightIn(min = 32.dp).clickable(enabled = enabled, role = Role.Button) { expanded = true },
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!international) Image(painterResource(Res.drawable.auth_signup_flag), null, Modifier.size(24.dp, 16.dp))
            Text(if (international) "+" else "+1", style = CenaTheme.typography.authInput)
            Image(painterResource(Res.drawable.auth_country_chevron), "Phone number format", Modifier.size(12.dp))
            Spacer(Modifier.width(2.dp))
            Box(Modifier.height(32.dp).width(1.dp).background(Color(0xFFD1D5DB)))
        }
        DropdownMenu(expanded, { expanded = false }) {
            DropdownMenuItem(text = { Text("Canada (+1)") }, onClick = { onSelect(false); expanded = false })
            DropdownMenuItem(text = { Text("International number") }, onClick = { onSelect(true); expanded = false })
        }
    }
}
