package com.amurcanov.tgwsproxy

import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationSettingsSection(
    prefs: NotificationPreferences,
    onChange: (NotificationPreferences) -> Unit,
) {
    val context = LocalContext.current
    var modeExpanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = modeExpanded,
        onExpandedChange = { modeExpanded = it },
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
    ) {
        OutlinedTextField(
            value = when (prefs.displayMode) {
                NotificationDisplayMode.NORMAL -> stringResource(R.string.notification_mode_normal)
                NotificationDisplayMode.COMPACT -> stringResource(R.string.notification_mode_compact)
                NotificationDisplayMode.MINIMAL -> stringResource(R.string.notification_mode_minimal)
            },
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(R.string.notification_display_mode_label)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = modeExpanded) },
            modifier = Modifier
                .menuAnchor()
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = modeExpanded, onDismissRequest = { modeExpanded = false }) {
            NotificationDisplayMode.entries.forEach { mode ->
                DropdownMenuItem(
                    text = {
                        Text(
                            when (mode) {
                                NotificationDisplayMode.NORMAL -> stringResource(R.string.notification_mode_normal)
                                NotificationDisplayMode.COMPACT -> stringResource(R.string.notification_mode_compact)
                                NotificationDisplayMode.MINIMAL -> stringResource(R.string.notification_mode_minimal)
                            },
                        )
                    },
                    onClick = {
                        onChange(prefs.copy(displayMode = mode))
                        modeExpanded = false
                    },
                )
            }
        }
    }
    SettingsToggleLine(stringResource(R.string.metrics_show_in_app), prefs.showMetricsInApp, onCheckedChange = {
        onChange(prefs.copy(showMetricsInApp = it))
    })
    SettingsToggleLine(stringResource(R.string.metrics_show_in_notification), prefs.showMetricsInNotification, onCheckedChange = {
        onChange(prefs.copy(showMetricsInNotification = it))
    })
    SettingsToggleLine(stringResource(R.string.notification_actions_enabled), prefs.notificationActionsEnabled, onCheckedChange = {
        onChange(prefs.copy(notificationActionsEnabled = it))
    })
    OutlinedButton(
        onClick = { NotificationPreferences.openSystemNotificationSettings(context) },
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 12.dp).heightIn(min = 48.dp),
        shape = RegstarUiTokens.geometry.buttonShape,
    ) {
        Text(stringResource(R.string.open_android_notification_settings))
    }
}
