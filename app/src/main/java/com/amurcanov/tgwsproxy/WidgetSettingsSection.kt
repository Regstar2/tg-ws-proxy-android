package com.amurcanov.tgwsproxy

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import kotlinx.coroutines.delay

@Composable
internal fun WidgetSettingsSection() {
    val context = LocalContext.current
    val clients = remember(context) { installedWidgetClients(context) }
    val store = remember(context) { WidgetInstanceStore(context) }
    var mode by rememberSaveable { mutableStateOf(WidgetMode.APPLY) }
    var selected by rememberSaveable { mutableStateOf("") }
    var pending by rememberSaveable { mutableStateOf<String?>(null) }
    var fallback by rememberSaveable { mutableStateOf(false) }
    val g = RegstarUiTokens.geometry
    val colors = MaterialTheme.colorScheme

    LaunchedEffect(pending) {
        val token = pending ?: return@LaunchedEffect
        repeat(30) {
            if (!store.isPending(token)) { pending = null; return@LaunchedEffect }
            delay(500)
        }
        // Some launchers do not signal dismissal. Release the UI without invalidating
        // a slow confirmation: its token still identifies only the originally chosen client.
        fallback = store.isPending(token)
        pending = null
    }
    Column(verticalArrangement = Arrangement.spacedBy(g.sm)) {
        Text(stringResource(R.string.widget_description), style = MaterialTheme.typography.bodyMedium)
        WidgetModePicker(mode, onSelect = { mode = it; fallback = false }, enabled = pending == null)
        if (mode == WidgetMode.APPLY) {
            Text(stringResource(R.string.widget_choose_client), style = MaterialTheme.typography.titleSmall)
            Column(Modifier.selectableGroup()) {
                (listOf("" to stringResource(R.string.widget_auto)) + clients.toList()).forEach { (key, label) ->
                    SettingsChoiceLine(label, selected == key, { selected = key; fallback = false }, enabled = pending == null)
                }
            }
        }
        OutlinedButton(
            enabled = pending == null,
            modifier = Modifier.fillMaxWidth().heightIn(min = g.minTouch),
            shape = g.buttonShape,
            border = BorderStroke(g.stroke, if (pending == null) colors.outline else colors.outlineVariant),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent, contentColor = colors.onSurface),
            onClick = {
                pending = TelegramHomeWidget.requestPin(context, selected, mode)
                fallback = pending == null
            },
        ) { Text(stringResource(R.string.widget_pin)) }
        if (pending != null) Text(stringResource(R.string.widget_pin_pending))
        else if (fallback) Text(stringResource(R.string.widget_pin_manual_status))
    }
}

@Composable
internal fun WidgetModePicker(mode: WidgetMode, onSelect: (WidgetMode) -> Unit, enabled: Boolean = true) {
    Column(Modifier.fillMaxWidth().selectableGroup()) {
        Text(stringResource(R.string.widget_mode_title), style = MaterialTheme.typography.titleSmall)
        SettingsChoiceLine(stringResource(R.string.widget_mode_apply), mode == WidgetMode.APPLY,
            { onSelect(WidgetMode.APPLY) }, enabled = enabled)
        SettingsChoiceLine(stringResource(R.string.widget_mode_toggle), mode == WidgetMode.TOGGLE,
            { onSelect(WidgetMode.TOGGLE) }, enabled = enabled)
    }
}
