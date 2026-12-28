package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens

@Composable
internal fun AppSettingsSections(
    notificationPrefs: NotificationPreferences,
    onNotificationPrefsChange: (NotificationPreferences) -> Unit,
    autostartEnabled: Boolean,
    onAutostartEnabledChange: (Boolean) -> Unit,
    appearance: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        CollapsibleSettingsSection(
            titleRes = R.string.section_appearance,
            initiallyExpanded = false,
            content = appearance,
        )
        CollapsibleSettingsSection(
            titleRes = R.string.section_notifications,
            initiallyExpanded = false,
        ) {
            Text(
                text = stringResource(R.string.section_notifications_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = RegstarUiTokens.geometry.sm),
            )
            NotificationSettingsSection(notificationPrefs, onNotificationPrefsChange)
        }
        CollapsibleSettingsSection(titleRes = R.string.quick_tile_section_title, initiallyExpanded = false) {
            QuickSettingsTileSettingsSection()
        }
        CollapsibleSettingsSection(titleRes = R.string.widget_section_title, initiallyExpanded = false) {
            WidgetSettingsSection()
        }
        CollapsibleSettingsSection(
            titleRes = R.string.section_autostart,
            initiallyExpanded = false,
        ) {
            AutostartSettingsSection(
                enabled = autostartEnabled,
                onEnabledChange = onAutostartEnabledChange,
            )
        }
    }
}
