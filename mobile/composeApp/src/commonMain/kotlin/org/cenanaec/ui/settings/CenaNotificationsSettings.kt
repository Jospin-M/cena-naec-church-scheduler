package org.cenanaec.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.cenanaec.ui.components.CenaNotificationPreferenceRow
import org.cenanaec.ui.resources.Res
import org.cenanaec.ui.resources.chu27_notification_switch_on
import org.cenanaec.ui.theme.CenaTheme
import org.jetbrains.compose.resources.painterResource

/**
 * Stores the user's notification choices, enabled by default as shown in the Settings design.
 *
 * @property scheduleReminders Enables reminders about upcoming assignments.
 * @property assignmentChanges Enables notifications about assignment changes.
 * @property eventUpdates Enables notifications about event changes and cancellations.
 * @property teamInvitations Enables notifications about team invitations.
 */
data class CenaNotificationPreferences(
    val scheduleReminders: Boolean = true,
    val assignmentChanges: Boolean = true,
    val eventUpdates: Boolean = true,
    val teamInvitations: Boolean = true,
)

/**
 * Displays the four notification preferences with independently operable switches.
 * The caller owns persistence and supplies the current state on recomposition.
 *
 * @param preferences Current notification choices.
 * @param onPreferencesChange Receives a snapshot with the changed preference.
 * @param onBack Returns to the Settings screen.
 */
@Composable
fun CenaNotificationsSettings(
    preferences: CenaNotificationPreferences,
    onPreferencesChange: (CenaNotificationPreferences) -> Unit,
    onBack: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(CenaTheme.colors.screen).windowInsetsPadding(WindowInsets.safeDrawing)) {
        CenaSettingsHeader("Notifications", onBack)
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(top = CenaTheme.spacing.s8),
        ) {
            NotificationOption("Schedule reminders", "Receive reminders for upcoming assignments", preferences.scheduleReminders) {
                onPreferencesChange(preferences.copy(scheduleReminders = it))
            }
            NotificationOption("Assignment changes", "Get notified when your assignment changes", preferences.assignmentChanges) {
                onPreferencesChange(preferences.copy(assignmentChanges = it))
            }
            NotificationOption("Event updates", "Get notified about event changes or cancellations", preferences.eventUpdates) {
                onPreferencesChange(preferences.copy(eventUpdates = it))
            }
            NotificationOption("Team invitations", "Get notified about new team invitations", preferences.teamInvitations) {
                onPreferencesChange(preferences.copy(teamInvitations = it))
            }
        }
    }
}

/**
 * Gives the entire notification row one accessible switch target with the source enabled artwork.
 * The disabled preference uses the same control geometry with a neutral track and a leading thumb.
 *
 * @param title Preference name read by accessibility services.
 * @param description Explanatory text displayed below the title.
 * @param checked Current checked state.
 * @param onCheckedChange Receives the opposite state when the row is activated.
 */
@Composable
private fun NotificationOption(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    CenaNotificationPreferenceRow(
        title,
        description,
        Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
    ) {
        if (checked) {
            Image(painterResource(Res.drawable.chu27_notification_switch_on), null, Modifier.fillMaxSize())
        } else {
            Box(
                Modifier.fillMaxSize().background(CenaTheme.colors.mutedText, CircleShape)
                    .padding(horizontal = CenaTheme.spacing.s2),
                contentAlignment = Alignment.CenterStart,
            ) {
                Box(Modifier.size(18.dp).background(CenaTheme.colors.screen, CircleShape))
            }
        }
    }
}
