package com.amurcanov.tgwsproxy

import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

@Composable
internal fun AutostartSettingsSection(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
) {
    SettingsToggleLine(
        label = stringResource(R.string.autostart_on_boot_title),
        hint = stringResource(R.string.autostart_on_boot_hint),
        checked = enabled,
        onCheckedChange = onEnabledChange,
    )

    if (Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true)) {
        val context = LocalContext.current
        Text(
            text = stringResource(R.string.xiaomi_background_autostart_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
        TextButton(
            shape = RegstarUiTokens.geometry.buttonShape,
            onClick = {
                val autostartSettings = Intent("miui.intent.action.OP_AUTO_START")
                    .setPackage("com.miui.securitycenter")
                runCatching { context.startActivity(autostartSettings) }
                    .recoverCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_SETTINGS)) }
            },
        ) {
            Text(stringResource(R.string.xiaomi_background_autostart_settings))
        }
    }
}
