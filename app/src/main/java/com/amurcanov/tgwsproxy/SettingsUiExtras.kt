package com.amurcanov.tgwsproxy

import com.amurcanov.tgwsproxy.ui.theme.regstarTouchTarget
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens

@Composable
fun RuntimeLogsDialog(
    colors: ColorScheme,
    logs: List<String>,
    logsEnabled: Boolean,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onSave: () -> Unit,
) {
    val g = RegstarUiTokens.geometry
    val scroll = rememberScrollState()
    LaunchedEffect(logs.size) {
        if (logs.isNotEmpty()) {
            scroll.animateScrollTo(scroll.maxValue)
        }
    }
    RegstarSupportDialog(
        colors = colors,
        title = stringResource(R.string.logs_dialog_title),
        onDismissRequest = onDismiss,
        scroll = scroll,
        subtitle = {
            if (!logsEnabled) {
                Text(
                    stringResource(R.string.logs_disabled),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
            }
        },
        actions = {
            SettingsSecondaryActionPair(
                firstLabel = stringResource(R.string.copy_logs),
                secondLabel = stringResource(R.string.save_logs),
                onFirstClick = onCopy,
                onSecondClick = onSave,
            )
        },
        pinnedAction = { target ->
            TextButton(
                shape = g.buttonShape,
                onClick = onDismiss,
                modifier = target,
                colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurface),
            ) {
                Text(stringResource(R.string.info_close))
            }
        },
        pinHeader = true,
        footer = SupportFooter.RuntimeLogs,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(g.controlRadius),
            color = colors.background,
            contentColor = colors.onBackground,
            border = BorderStroke(g.stroke, colors.outlineVariant),
        ) {
            Column(
                Modifier.fillMaxWidth().padding(g.md),
                verticalArrangement = Arrangement.spacedBy(g.xs),
            ) {
                if (logs.isEmpty()) {
                    Text(
                        stringResource(R.string.logs_empty_state),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                } else {
                    logs.forEach { line ->
                        Text(
                            formatLogLine(line),
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace,
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RuntimeLogSettingsCard(
    logsEnabled: Boolean,
    folderSelected: Boolean,
    status: String,
    isSaving: Boolean,
    onLogsEnabledChange: (Boolean) -> Unit,
    onChooseFolder: () -> Unit,
    onOpen: () -> Unit,
    onSave: () -> Unit,
) {
    val g = RegstarUiTokens.geometry
    val colors = MaterialTheme.colorScheme
    SettingsSectionCard(titleRes = R.string.logs_dialog_title) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(g.sm)) {
            SettingsToggleLine(
                label = stringResource(R.string.logs_enabled_title),
                checked = logsEnabled,
                onCheckedChange = onLogsEnabledChange,
                hint = stringResource(if (logsEnabled) R.string.logs_enabled_hint_on else R.string.logs_enabled_hint_off),
            )
            Text(
                stringResource(R.string.settings_hint_logs),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            HorizontalDivider(color = colors.outlineVariant)
            SettingsNavigationRow(
                title = stringResource(R.string.report_folder_button),
                subtitle = stringResource(
                    if (folderSelected) R.string.report_folder_selected else R.string.report_folder_not_selected,
                ),
                onClick = onChooseFolder,
            )
            if (status.isNotBlank()) {
                Text(status, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            SettingsSecondaryActionPair(
                firstLabel = stringResource(R.string.logs_show_runtime),
                secondLabel = stringResource(if (isSaving) R.string.saving_logs else R.string.save_logs),
                onFirstClick = onOpen,
                onSecondClick = onSave,
                secondEnabled = !isSaving,
            )
        }
    }
}

@Composable
internal fun PersistentLogSettingsActions(onExport: () -> Unit, onRequestClear: () -> Unit) {
    SettingsSecondaryActionPair(
        firstLabel = stringResource(R.string.persistent_logs_export),
        secondLabel = stringResource(R.string.persistent_logs_clear),
        onFirstClick = onExport,
        onSecondClick = onRequestClear,
        secondContentColor = MaterialTheme.colorScheme.error,
    )
}

@Composable
fun CompactDiagnosticsSection(
    lastStatus: String,
    isRunning: Boolean,
    isDiagRunning: Boolean,
    onProbeAll: () -> Unit,
    onProbeDirect: () -> Unit,
    onProbeWorker: () -> Unit,
    onProbeCf: () -> Unit,
    onProbeTcp: () -> Unit,
) {
    val geometry = RegstarUiTokens.geometry
    if (lastStatus.isNotBlank()) {
        Text(
            stringResource(R.string.diag_last_result, lastStatus),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = geometry.sm),
        )
    }
    FilledTonalButton(
        shape = RegstarUiTokens.geometry.buttonShape,
        onClick = onProbeAll,
        enabled = !isRunning && !isDiagRunning,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = geometry.sm)
            .regstarTouchTarget(),
    ) {
        Text(stringResource(R.string.diag_probe_all))
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stack = maxWidth < 320.dp || LocalDensity.current.fontScale >= 1.35f
        val compactButton: @Composable (Modifier, Int, () -> Unit) -> Unit = { buttonModifier, titleRes, action ->
            OutlinedButton(
                shape = geometry.buttonShape,
                onClick = action,
                enabled = !isRunning && !isDiagRunning,
                modifier = buttonModifier.regstarTouchTarget(),
            ) {
                Text(stringResource(titleRes))
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(geometry.sm)) {
            if (stack) {
                compactButton(Modifier.fillMaxWidth(), R.string.diag_short_direct, onProbeDirect)
                compactButton(Modifier.fillMaxWidth(), R.string.diag_short_worker, onProbeWorker)
                compactButton(Modifier.fillMaxWidth(), R.string.diag_short_cf, onProbeCf)
                compactButton(Modifier.fillMaxWidth(), R.string.diag_short_tcp, onProbeTcp)
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(geometry.sm),
                ) {
                    compactButton(Modifier.weight(1f), R.string.diag_short_direct, onProbeDirect)
                    compactButton(Modifier.weight(1f), R.string.diag_short_worker, onProbeWorker)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(geometry.sm),
                ) {
                    compactButton(Modifier.weight(1f), R.string.diag_short_cf, onProbeCf)
                    compactButton(Modifier.weight(1f), R.string.diag_short_tcp, onProbeTcp)
                }
            }
        }
    }
}
