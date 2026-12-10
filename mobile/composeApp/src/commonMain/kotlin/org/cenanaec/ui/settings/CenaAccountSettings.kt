package org.cenanaec.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.cenanaec.shared.model.User
import org.cenanaec.shared.repository.RepositoryResult
import org.cenanaec.shared.repository.UserRepository
import org.cenanaec.ui.components.CenaTextField
import org.cenanaec.ui.components.CenaLoadingSpinner
import org.cenanaec.ui.layout.CenaScreen
import org.cenanaec.ui.layout.CenaLazyScreen
import org.cenanaec.ui.resources.Res
import org.cenanaec.ui.resources.chu27_settings_account
import org.cenanaec.ui.resources.chu48_chevron
import org.cenanaec.ui.theme.CenaTheme
import org.jetbrains.compose.resources.painterResource

/**
 * Observes the active local profile and presents editable name and contact fields.
 * @param users Profile repository for observation and persistence.
 * @param userId Identity of the current profile.
 * @param onBack Returns to Settings.
 */
@Composable
internal fun CenaAccountSettings(users: UserRepository, userId: String, onBack: () -> Unit) {
    val observation = remember(users, userId) { users.observeUser(userId) }
    val result by observation.collectAsState(initial = null)
    when (val profile = result) {
        is RepositoryResult.Success -> AccountForm(users, profile.value, onBack)
        null -> CenaLazyScreen(topBar = { CenaSettingsHeader("Account Settings", onBack, 48.dp) }) {
            item {
                Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                    CenaLoadingSpinner(
                        Modifier.semantics { contentDescription = "Loading account information" },
                        delayMillis = 0,
                    )
                }
            }
        }
        else -> CenaScreen(topBar = { CenaSettingsHeader("Account Settings", onBack, 48.dp) }) {
            Text("Unable to load your profile.", Modifier.padding(18.dp))
        }
    }
}

/**
 * Edits a profile snapshot and writes trimmed contact values on explicit save.
 * Failed writes preserve the draft. Leaving the screen cancels its coroutine scope.
 * @param users Profile write boundary.
 * @param profile Current repository snapshot.
 * @param onBack Returns to Settings without applying unsaved edits.
 */
@Composable
private fun AccountForm(users: UserRepository, profile: User, onBack: () -> Unit) {
    var firstName by rememberSaveable(profile.id) { mutableStateOf(profile.displayName.substringBefore(' ')) }
    var lastName by rememberSaveable(profile.id) { mutableStateOf(profile.displayName.substringAfter(' ', "")) }
    var email by rememberSaveable(profile.id) { mutableStateOf(profile.email.orEmpty()) }
    val initialDigits = profile.phoneNumber.orEmpty().filter(Char::isDigit).take(10)
    var phone by rememberSaveable(profile.id) { mutableStateOf(initialDigits) }
    var regionId by rememberSaveable(profile.id) { mutableStateOf(profile.phoneRegion ?: "CA") }
    var showCountryPicker by rememberSaveable(profile.id) { mutableStateOf(false) }
    val region = cenaDialingRegions.firstOrNull { it.id == regionId }
        ?: cenaDialingRegions.first { it.id == "CA" }
    var feedback by rememberSaveable(profile.id) { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    CenaScreen(
        topBar = { CenaSettingsHeader("Account Settings", onBack, 48.dp) },
        footer = {
            Button(
                onClick = {
                    val name = listOf(firstName.trim(), lastName.trim()).filter(String::isNotEmpty).joinToString(" ")
                    val address = email.trim()
                    if (name.isEmpty() || (address.isNotEmpty() && !address.matches(Regex("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")))) {
                        feedback = "Enter a name and a valid email address."
                    } else if (!saving) {
                        feedback = null
                        saving = true
                        scope.launch {
                            try {
                                val updated = profile.copy(
                                    displayName = name,
                                    email = address.ifEmpty { null },
                                    phoneNumber = if (phone == initialDigits) profile.phoneNumber else phone.ifEmpty { null },
                                    phoneRegion = regionId,
                                )
                                feedback = when (users.saveUser(updated)) {
                                    is RepositoryResult.Success -> null
                                    is RepositoryResult.Failure -> "Unable to save changes. Try again."
                                }
                            } finally {
                                saving = false
                            }
                        }
                    }
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 40.dp)
                    .heightIn(min = 52.dp)
                    .semantics { if (saving) contentDescription = "Saving changes" },
                shape = CenaTheme.shapes.r5,
                colors = ButtonDefaults.buttonColors(
                    containerColor = CenaTheme.colors.settingsActive,
                    disabledContainerColor = CenaTheme.colors.settingsActive.copy(alpha = 0.65f),
                ),
            ) {
                if (saving) {
                    CircularProgressIndicator(Modifier.size(20.dp), color = CenaTheme.colors.screen, strokeWidth = 2.dp)
                } else {
                    Text("Save Changes", style = CenaTheme.typography.semiBold16)
                }
            }
        },
    ) {
        Column(Modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Box(
                    Modifier.size(66.dp).background(CenaTheme.colors.divider, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(painterResource(Res.drawable.chu27_settings_account), null, Modifier.size(28.dp))
                }
                androidx.compose.material3.TextButton(onClick = { feedback = "Photo changes are unavailable in this build." }) {
                    Text("Change photo", color = CenaTheme.colors.settingsActive, style = CenaTheme.typography.semiBold15)
                }
            }
            AccountRow("Name") {
                Column(Modifier.weight(1f)) {
                    Text("First", color = CenaTheme.colors.secondaryText, style = CenaTheme.typography.regular11Line17)
                    CenaTextField(firstName, { firstName = it }, "First name", minHeight = 36.dp, enabled = !saving)
                }
                Column(Modifier.weight(1f)) {
                    Text("Last", color = CenaTheme.colors.secondaryText, style = CenaTheme.typography.regular11Line17)
                    CenaTextField(lastName, { lastName = it }, "Last name", minHeight = 36.dp, enabled = !saving)
                }
            }
            AccountRow("Email Address") {
                CenaTextField(
                    email, { email = it }, "Email address", Modifier.weight(1f), minHeight = 38.dp,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email), enabled = !saving,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Phone number", style = CenaTheme.typography.regular11Line17)
                CenaTextField(
                    phone, { phone = it.filter(Char::isDigit).take(10) }, "Phone number", Modifier.fillMaxWidth(),
                    minHeight = 44.dp,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), enabled = !saving,
                    visualTransformation = if (region.callingCode == "+1") CenaNorthAmericanPhoneFormat else VisualTransformation.None,
                    leadingIcon = {
                        Row(
                            Modifier.heightIn(min = 44.dp).clickable(enabled = !saving, role = Role.Button) {
                                focusManager.clearFocus()
                                showCountryPicker = !showCountryPicker
                            }.semantics { contentDescription = "Country code: ${region.name} ${region.callingCode}" },
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            CenaCountryFlag(region)
                            Image(painterResource(Res.drawable.chu48_chevron), null, Modifier.size(8.dp, 5.dp))
                            Text(region.callingCode, style = CenaTheme.typography.authInput)
                        }
                    },
                )
                if (showCountryPicker) {
                    CenaPhoneCountryPicker(region) {
                        focusManager.clearFocus()
                        regionId = it.id
                        showCountryPicker = false
                    }
                }
            }
            feedback?.let { Text(it, style = CenaTheme.typography.regular15) }
        }
    }
}

/**
 * Aligns the account form label with its editable contact controls.
 * @param label Visible field group label.
 * @param content Editable controls arranged horizontally in the remaining width.
 */
@Composable
private fun AccountRow(label: String, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, Modifier.width(82.dp), style = CenaTheme.typography.regular11Line17)
        content()
    }
}
