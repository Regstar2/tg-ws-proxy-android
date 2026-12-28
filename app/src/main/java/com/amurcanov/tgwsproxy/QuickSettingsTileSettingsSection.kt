package com.amurcanov.tgwsproxy

import android.app.StatusBarManager
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens

internal enum class QuickSettingsAddOutcome {
    ADDED, ALREADY_ADDED, NOT_ADDED, MANUAL,
}

internal fun quickSettingsAddOutcome(result: Int): QuickSettingsAddOutcome = when (result) {
    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> QuickSettingsAddOutcome.ADDED
    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> QuickSettingsAddOutcome.ALREADY_ADDED
    StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> QuickSettingsAddOutcome.NOT_ADDED
    else -> QuickSettingsAddOutcome.MANUAL
}

// Android exposes user-confirmed addition, but no public tile removal API for apps.
internal class QuickSettingsTileActions {
    private var generation = 0L

    fun add(
        canRequestAdd: Boolean,
        onMessage: (Int?) -> Unit,
        requestPlatform: ((QuickSettingsAddOutcome) -> Unit) -> Unit,
    ) {
        val request = ++generation
        if (!canRequestAdd) {
            onMessage(R.string.quick_tile_manual_add)
            return
        }
        onMessage(null)
        requestPlatform { outcome ->
            if (request == generation) {
                onMessage(when (outcome) {
                    QuickSettingsAddOutcome.ADDED -> R.string.quick_tile_added
                    QuickSettingsAddOutcome.ALREADY_ADDED -> R.string.quick_tile_already_added
                    QuickSettingsAddOutcome.NOT_ADDED -> R.string.quick_tile_not_added
                    QuickSettingsAddOutcome.MANUAL -> R.string.quick_tile_manual_add
                })
            }
        }
    }

    fun remove(onMessage: (Int?) -> Unit) {
        generation++
        onMessage(R.string.quick_tile_manual_remove)
    }
}

private fun requestNewQuickSettingsTile(context: Context, onResult: (QuickSettingsAddOutcome) -> Unit) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        onResult(QuickSettingsAddOutcome.MANUAL)
        return
    }
    try {
        val statusBar = context.getSystemService(StatusBarManager::class.java)
        if (statusBar == null) {
            onResult(QuickSettingsAddOutcome.MANUAL)
            return
        }
        statusBar.requestAddTileService(
            ProxyTileComponents.currentComponent(context),
            context.getString(R.string.quick_tile_title),
            Icon.createWithResource(context, R.drawable.ic_quick_settings_tile),
            context.mainExecutor,
        ) { result -> onResult(quickSettingsAddOutcome(result)) }
    } catch (_: RuntimeException) {
        onResult(QuickSettingsAddOutcome.MANUAL)
    }
}

@Composable
internal fun QuickSettingsTileSettingsSection(
    canRequestAdd: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
    requestAdd: (Context, (QuickSettingsAddOutcome) -> Unit) -> Unit = ::requestNewQuickSettingsTile,
) {
    val context = LocalContext.current
    val g = RegstarUiTokens.geometry
    val actions = remember { QuickSettingsTileActions() }
    var message by remember { mutableStateOf<Int?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(g.sm)) {
        OutlinedButton(
            onClick = {
                actions.add(canRequestAdd, { message = it }) { complete ->
                    requestAdd(context, complete)
                }
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = g.minTouch),
            shape = g.buttonShape,
        ) { Text(stringResource(R.string.quick_tile_add_action)) }
        OutlinedButton(
            onClick = { actions.remove { message = it } },
            modifier = Modifier.fillMaxWidth().heightIn(min = g.minTouch),
            shape = g.buttonShape,
        ) { Text(stringResource(R.string.quick_tile_remove_action)) }

        message?.let {
            Text(
                stringResource(it),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
}
