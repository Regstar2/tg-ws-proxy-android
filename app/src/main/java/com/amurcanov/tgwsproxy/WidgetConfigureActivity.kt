package com.amurcanov.tgwsproxy

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTheme
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens

class WidgetConfigureActivity : ComponentActivity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(RESULT_CANCELED, result)
        val ids = TelegramHomeWidget.boundIds(this)
        if (id !in ids) { finish(); return }
        val store = WidgetInstanceStore(this)
        val clients = installedWidgetClients(this)
        val startingClient = store.selections(ids)[id].orEmpty()
        val startingCaption = store.caption(id).orEmpty()
        val themeMode = getSharedPreferences(PROXY_PREFS_NAME, Context.MODE_PRIVATE).getString("theme_mode", "System")
        setContent {
            RegstarUiTheme(dark = when (themeMode) {
                "Light" -> false
                "Dark" -> true
                else -> isSystemInDarkTheme()
            }) {
                WidgetEditorContent(
                    clients = clients,
                    initialClient = startingClient,
                    initialCaption = startingCaption,
                    initialMode = store.mode(id),
                    onCancel = ::finish,
                    onSave = { client, caption, mode ->
                        when {
                            mode == WidgetMode.APPLY && client.isNotEmpty() && client != startingClient && client !in installedWidgetClients(this) ->
                                R.string.widget_no_client
                            !store.configure(id, client, caption, TelegramHomeWidget.boundIds(this), mode) ->
                                R.string.widget_bind_failed
                            else -> {
                                TelegramHomeWidget.refreshAll(this)
                                setResult(RESULT_OK, result)
                                finish()
                                null
                            }
                        }
                    },
                )
            }
        }
    }
}

@Composable
internal fun WidgetEditorContent(
    clients: Map<String, String>,
    initialClient: String,
    initialCaption: String,
    onCancel: () -> Unit,
    initialMode: WidgetMode = WidgetMode.APPLY,
    onSave: (String, String, WidgetMode) -> Int?,
) {
    val context = LocalContext.current
    val g = RegstarUiTokens.geometry
    val colors = MaterialTheme.colorScheme
    val iconSize = with(LocalDensity.current) { g.space40.roundToPx() }.coerceAtLeast(1)
    val icon = remember(context, iconSize) {
        context.applicationInfo.loadIcon(context.packageManager).toBitmap(iconSize, iconSize).asImageBitmap()
    }
    var mode by rememberSaveable { mutableStateOf(initialMode) }
    var selected by rememberSaveable { mutableStateOf(initialClient) }
    var caption by rememberSaveable { mutableStateOf(WidgetCaptionPolicy.limitInput(initialCaption)) }
    var error by rememberSaveable { mutableStateOf<Int?>(null) }
    val clientName = if (mode == WidgetMode.TOGGLE) stringResource(R.string.widget_proxy_caption)
        else widgetClientName(context, selected, clients)
    val displayCaption = WidgetCaptionPolicy.display(caption, clientName)
    val choices = listOf("" to stringResource(R.string.widget_auto)) + clients.toList() +
        listOfNotNull(initialClient.takeIf { it.isNotEmpty() && it !in clients }
            ?.let { it to stringResource(R.string.widget_client_missing) })
    Scaffold(
        containerColor = colors.background,
        topBar = {
            RegstarSupportTopBar(
                title = stringResource(R.string.widget_editor_title),
                backLabel = stringResource(android.R.string.cancel),
                onBack = onCancel,
            )
        },
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier.widthIn(max = 520.dp).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(g.lg),
                verticalArrangement = Arrangement.spacedBy(g.lg),
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = g.shapes.large,
                    color = colors.surface,
                    border = BorderStroke(g.stroke, colors.outlineVariant),
                ) {
                    Row(
                        Modifier.padding(g.lg),
                        horizontalArrangement = Arrangement.spacedBy(g.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Image(icon, contentDescription = null, modifier = Modifier.size(g.space40))
                        Column(verticalArrangement = Arrangement.spacedBy(g.xs)) {
                            Text(stringResource(R.string.widget_caption_preview), style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant)
                            Text(displayCaption, style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.testTag("widgetEditor.preview"))
                        }
                    }
                }
                Column {
                    OutlinedTextField(
                        modifier = Modifier.fillMaxWidth().testTag("widgetEditor.caption"),
                        value = caption,
                        onValueChange = { caption = WidgetCaptionPolicy.limitInput(it); error = null },
                        label = { Text(stringResource(R.string.widget_caption_field)) },
                        placeholder = { Text(clientName) },
                        supportingText = { Text(stringResource(R.string.widget_caption_help, WidgetCaptionPolicy.LIMIT)) },
                        shape = g.buttonShape,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    )
                    if (caption.isNotEmpty()) {
                        TextButton(onClick = { caption = ""; error = null }, modifier = Modifier.heightIn(min = g.minTouch)) {
                            Text(stringResource(R.string.widget_caption_reset))
                        }
                    }
                }
                WidgetModePicker(mode, onSelect = { mode = it; error = null })
                if (mode == WidgetMode.APPLY) Column(Modifier.fillMaxWidth().selectableGroup()) {
                    Text(stringResource(R.string.widget_choose_client), style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(bottom = g.sm))
                    for ((key, label) in choices) {
                        SettingsChoiceLine(label, selected == key, { selected = key; error = null })
                    }
                }
                error?.let { Text(stringResource(it), color = colors.error, style = MaterialTheme.typography.bodyMedium) }
                Button(
                    onClick = { error = onSave(selected, WidgetCaptionPolicy.normalize(caption).orEmpty(), mode) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = g.minTouch).testTag("widgetEditor.save"),
                    shape = g.buttonShape,
                ) {
                    Text(stringResource(R.string.widget_caption_save))
                }
            }
        }
    }
}
