package com.amurcanov.tgwsproxy.diagnostics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.CircularProgressIndicator
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.amurcanov.tgwsproxy.R
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import com.amurcanov.tgwsproxy.ui.theme.regstarTouchTarget
import com.amurcanov.tgwsproxy.RouteDisplayNames
import com.amurcanov.tgwsproxy.RouteFailureReason
import com.amurcanov.tgwsproxy.WorkerHealthStateLabels
import com.amurcanov.tgwsproxy.worker.WorkerFailoverUiMapper
import com.amurcanov.tgwsproxy.worker.WorkerHealthUiMapper
import com.amurcanov.tgwsproxy.worker.WorkerSelectionUiMapper
import com.amurcanov.tgwsproxy.worker.WorkerPoolUiState
import com.amurcanov.tgwsproxy.worker.WorkerSelectionStrategy
import com.amurcanov.tgwsproxy.routeprobe.RouteProbeStatus
import com.amurcanov.tgwsproxy.routeprobe.RouteProbeErrorCode
import com.amurcanov.tgwsproxy.routeprobe.RouteProbeTarget
import java.text.DateFormat
import java.util.Date

/** Use as the Scaffold bottom bar so scrolling diagnostics never render underneath the action. */
@Composable
internal fun DiagnosticsCheckAllBar(
    isChecking: Boolean,
    onCheckAll: () -> Unit,
) {
    val g = RegstarUiTokens.geometry
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.background, contentColor = colors.onBackground) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                )
                .imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HorizontalDivider(color = colors.outlineVariant)
            Box(
                Modifier.widthIn(max = 640.dp).fillMaxWidth()
                    .padding(horizontal = g.lg, vertical = g.md),
            ) {
                Button(
                    shape = g.buttonShape,
                    onClick = onCheckAll,
                    enabled = !isChecking,
                    modifier = Modifier.fillMaxWidth().regstarTouchTarget(),
                ) {
                    Text(stringResource(R.string.diagnostics_check_all), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DiagnosticsScreen(
    state: DiagnosticsScreenState,
    onCheckDirect: () -> Unit,
    onCheckWorker: () -> Unit,
    onCheckCloudflare: () -> Unit,
    onCheckNetwork: () -> Unit,
    onCheckTelegram: () -> Unit,
    onCopyReport: () -> Unit,
    onShareReport: () -> Unit,
    workerPoolHealth: WorkerPoolHealthSummaryUi? = null,
    isCheckingWorkerHealth: Boolean = false,
    onCheckAllWorkers: (() -> Unit)? = null,
    workerPoolUiState: WorkerPoolUiState? = null,
    onOpenWorkerPool: (() -> Unit)? = null,
    workerFailoverSummary: WorkerFailoverSummaryUi? = null,
    workerSelectionSummary: WorkerSelectionSummaryUi? = null,
    modifier: Modifier = Modifier,
) {
    val g = RegstarUiTokens.geometry
    val overview = state.probeOverview()
    var technicalExpanded by rememberSaveable { mutableStateOf(false) }
    var reportExpanded by rememberSaveable { mutableStateOf(false) }
    var individualChecksExpanded by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(g.sm),
    ) {
        // Show progress and results before optional controls; the primary action lives in the footer.
        if (state.isChecking) {
            Row(
                modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(g.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(g.iconSize), color = MaterialTheme.colorScheme.primary)
                Text(state.checkingLabel ?: stringResource(R.string.diagnostics_checking), style = MaterialTheme.typography.bodyMedium)
            }
        }
        when (overview.phase) {
            ProbeSummaryPhase.ERROR -> Text(
                stringResource(R.string.diagnostics_error), color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            ProbeSummaryPhase.IDLE, ProbeSummaryPhase.EMPTY -> Text(
                stringResource(if (overview.phase == ProbeSummaryPhase.IDLE) R.string.diagnostics_empty_title else R.string.diag6_empty),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            ProbeSummaryPhase.RESULTS -> Text(
                stringResource(R.string.audit_diagnostics_passed_count, overview.passed, overview.rows.size),
                style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            ProbeSummaryPhase.RUNNING -> Unit
        }
        state.lastRunAtMs?.let { at ->
            val time = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(at))
            Text(stringResource(R.string.diagnostics_last_run, time), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (overview.rows.isNotEmpty()) {
            RegstarProbeCard {
                Column(modifier = Modifier.padding(horizontal = g.md, vertical = g.xs)) {
                    overview.rows.forEachIndexed { index, result ->
                        key(result.target) {
                            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            RouteProbeResultCard(result)
                        }
                    }
                }
            }
        }
        state.routeEvidence()?.let { evidence ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(g.xs)) {
                DiagnosticMetricLine(stringResource(R.string.route_runtime_selected_route), diagnosticRouteLabel(evidence.selected, selected = true))
                DiagnosticMetricLine(stringResource(R.string.route_runtime_active_route), diagnosticRouteLabel(evidence.active, selected = false))
            }
        }
        state.frontendDiagnostics?.let { front ->
            val codes = listOf(front.lastErrorCode, front.mtProtoLastErrorCode)
                .filterNot { it.isBlank() || it.equals("NONE", true) || it.equals("UNKNOWN", true) }.distinct()
            for (code in codes) {
                DiagnosticMetricLine(stringResource(R.string.audit_diagnostics_last_error),
                    stringResource(RegstarDiagnosticLabels.lastError(code)), valueColor = MaterialTheme.colorScheme.error)
            }
        }

        DiagnosticDisclosure(stringResource(R.string.audit_diagnostics_individual_checks), individualChecksExpanded, accentTitle = true) {
            individualChecksExpanded = !individualChecksExpanded
        }
        if (individualChecksExpanded) {
            DiagnosticCheckStack {
                DiagnosticCheckButton(R.string.diagnostics_check_direct, !state.isChecking, onCheckDirect)
                DiagnosticCheckButton(R.string.diagnostics_check_worker, !state.isChecking, onCheckWorker)
                DiagnosticCheckButton(R.string.diagnostics_check_cloudflare, !state.isChecking, onCheckCloudflare)
                DiagnosticCheckButton(R.string.diagnostics_check_network, !state.isChecking, onCheckNetwork)
                DiagnosticCheckButton(R.string.diagnostics_check_telegram, !state.isChecking, onCheckTelegram)
            }
        }

        DiagnosticDisclosure(stringResource(R.string.diagnostic_report_title), reportExpanded, accentTitle = true) { reportExpanded = !reportExpanded }
        if (reportExpanded || state.isGeneratingReport) {
            DiagnosticReportActionsCard(
                isGenerating = state.isGeneratingReport,
                persistentLogsEnabled = state.persistentLogsEnabled,
                persistentLogsSizeLabel = state.persistentLogsSizeLabel,
                onCopyReport = onCopyReport,
                onShareReport = onShareReport,
            )
        }

        if (state.frontendDiagnostics != null || state.runtimeRoute != null || workerPoolUiState != null ||
            workerPoolHealth != null || workerFailoverSummary != null || workerSelectionSummary != null
        ) {
            DiagnosticDisclosure(stringResource(R.string.diag6_technical), technicalExpanded, accentTitle = true) { technicalExpanded = !technicalExpanded }
            if (technicalExpanded) {
                state.frontendDiagnostics?.let { snapshot ->
                    FrontendDiagnosticsSections(snapshot)
                }

                state.runtimeRoute?.let { runtime ->
                    RuntimeRouteReadOnlyBlock(runtime)
                }

                workerPoolUiState?.takeIf { it.poolEnabled && it.summary.totalCount > 0 }?.let { poolState ->
                    WorkerPoolDiagnosticsSummaryBlock(
                        uiState = poolState,
                        isChecking = isCheckingWorkerHealth,
                        onCheckAllWorkers = onCheckAllWorkers,
                        onOpenWorkerPool = onOpenWorkerPool,
                    )
                } ?: run {
                    workerPoolHealth?.takeIf { it.workersCount > 0 }?.let { summary ->
                        WorkerPoolHealthSummaryBlock(
                            summary = summary,
                            isChecking = isCheckingWorkerHealth,
                            onCheckAllWorkers = onCheckAllWorkers,
                        )
                    }

                    workerFailoverSummary?.takeIf { it.enabledWorkersCount > 0 }?.let { summary ->
                        WorkerFailoverSummaryBlock(summary = summary)
                    }

                    workerSelectionSummary?.takeIf {
                        it.candidateCount > 0 || it.strategy != WorkerSelectionStrategy.MANUAL
                    }?.let { summary ->
                        WorkerSelectionSummaryBlock(summary = summary)
                    }
                }
            }
        }

    }
}

@Composable
private fun DiagnosticCheckStack(content: @Composable () -> Unit) {
    val g = RegstarUiTokens.geometry
    Layout(content = content, modifier = Modifier.fillMaxWidth()) { buttons, constraints ->
        val width = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            maxOf(constraints.minWidth, buttons.maxOfOrNull { it.maxIntrinsicWidth(Constraints.Infinity) } ?: 0)
        }
        // Match the tallest wrapped label at this width and font scale, without clipping any label.
        val height = maxOf(g.minTouch.roundToPx(), buttons.maxOfOrNull { it.minIntrinsicHeight(width) } ?: 0)
        val gap = g.sm.roundToPx()
        val placeables = buttons.map { it.measure(Constraints.fixed(width, height)) }
        val stackHeight = placeables.sumOf { it.height } + gap * (placeables.size - 1).coerceAtLeast(0)
        layout(width, stackHeight.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            var top = 0
            placeables.forEach {
                it.placeRelative(0, top)
                top += it.height + gap
            }
        }
    }
}

@Composable
private fun DiagnosticCheckButton(label: Int, enabled: Boolean, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = RegstarUiTokens.geometry.buttonShape,
        colors = diagnosticOutlinedColors(),
        modifier = Modifier.fillMaxWidth().regstarTouchTarget(),
    ) {
        Text(stringResource(label), modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Start)
    }
}

@Composable
private fun diagnosticOutlinedColors() =
    ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RegstarDiagnosticActionGroup(actions: @Composable (Modifier) -> Unit) {
    val geometry = RegstarUiTokens.geometry
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stack = maxWidth < 340.dp || LocalDensity.current.fontScale >= 1.5f
        val buttonModifier = (if (stack) Modifier.fillMaxWidth() else Modifier).regstarTouchTarget()
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(geometry.sm),
            verticalArrangement = Arrangement.spacedBy(geometry.sm),
        ) {
            actions(buttonModifier)
        }
    }
}

@Composable
private fun DiagnosticMetricLine(label: String, value: String) {
    val geometry = RegstarUiTokens.geometry
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stack = maxWidth < 300.dp || LocalDensity.current.fontScale >= 1.35f
        val labelText: @Composable (Modifier) -> Unit = { labelModifier ->
            Text(
                label,
                modifier = labelModifier,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val valueText: @Composable (Modifier) -> Unit = { valueModifier ->
            Text(value, modifier = valueModifier, style = MaterialTheme.typography.bodyLarge)
        }
        if (stack) {
            Column(verticalArrangement = Arrangement.spacedBy(geometry.xs)) {
                labelText(Modifier.fillMaxWidth())
                valueText(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(geometry.md),
            ) {
                labelText(Modifier.weight(0.45f))
                valueText(Modifier.weight(0.55f))
            }
        }
    }
}

@Composable
private fun FrontendDiagnosticsSections(snapshot: FrontendDiagnosticsSnapshot) {
    DiagnosticsInfoCard(R.string.diagnostics_socks5_frontend_title) {
        DiagnosticMetricLine(stringResource(R.string.diagnostics_frontend_kind), "SOCKS5")
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_maturity),
            stringResource(R.string.diagnostics_value_stable),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_default_frontend),
            stringResource(R.string.diagnostics_value_no),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_listener_status),
            stringResource(RegstarDiagnosticLabels.listener(snapshot.socks5ListenerStatus)),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_current_route_support),
            supportStatusLabel(snapshot.socks5RouteSupport),
        )
        DiagnosticMetricLine(
            stringResource(R.string.route_runtime_selected_route),
            diagnosticRouteLabel(snapshot.socks5SelectedRoute, selected = true),
        )
        DiagnosticMetricLine(
            stringResource(R.string.route_runtime_active_route),
            diagnosticRouteLabel(snapshot.socks5ActiveRoute, selected = false),
        )
    }

    DiagnosticsInfoCard(R.string.diagnostics_mtproto_frontend_title) {
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_frontend_kind),
            stringResource(R.string.proxy_frontend_mtproto_title),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_mode_enabled),
            booleanLabel(snapshot.mtProtoEnabled),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_listen_address),
            "${snapshot.mtProtoHost}:${snapshot.mtProtoPort}",
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_secret_status),
            secretStatusLabel(snapshot.mtProtoSecretStatus),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_secret_fingerprint),
            diagnosticValue(snapshot.mtProtoSecretFingerprint),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_listener_status),
            stringResource(RegstarDiagnosticLabels.listener(snapshot.mtProtoListenerStatus)),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_outbound_support),
            stringResource(RegstarDiagnosticLabels.outbound(snapshot.mtProtoOutboundStatus)),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_route_integration),
            supportStatusLabel(snapshot.mtProtoRouteSupport),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_selected_backend),
            diagnosticRouteLabel(snapshot.mtProtoSelectedBackend, selected = true),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_actual_backend),
            diagnosticRouteLabel(snapshot.mtProtoActualBackend, selected = false),
        )
        DiagnosticMetricLine(
            stringResource(R.string.audit_diagnostics_last_error),
            stringResource(RegstarDiagnosticLabels.lastError(snapshot.mtProtoLastErrorCode)),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_fake_tls),
            booleanLabel(snapshot.mtProtoFakeTlsEnabled),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_masking_passthrough),
            booleanLabel(snapshot.mtProtoMaskingPassthrough),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_fake_tls_accepted),
            snapshot.mtProtoFakeTlsAccepted.toString(),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_fake_tls_rejected),
            snapshot.mtProtoFakeTlsRejected.toString(),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_fake_tls_redirected),
            snapshot.mtProtoFakeTlsRedirected.toString(),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_fake_tls_probes),
            snapshot.mtProtoFakeTlsProbe.toString(),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_fake_tls_passthrough),
            snapshot.mtProtoFakeTlsPassthrough.toString(),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_fake_tls_last_error),
            diagnosticValue(snapshot.mtProtoFakeTlsLastError),
        )
    }

    DiagnosticsInfoCard(R.string.diagnostics_route_backend_title) {
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_configured_frontend),
            stringResource(RegstarDiagnosticLabels.frontend(snapshot.configuredFrontendKind)),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_runtime_frontend),
            stringResource(RegstarDiagnosticLabels.frontend(snapshot.runtimeFrontendKind)),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_route_integration),
            supportStatusLabel(snapshot.runtimeRouteSupport),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_selected_backend),
            diagnosticRouteLabel(snapshot.selectedBackend, selected = true),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_actual_backend),
            diagnosticRouteLabel(snapshot.actualBackend, selected = false),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_fallback_used),
            snapshot.fallbackUsed?.let { booleanLabel(it) }
                ?: stringResource(R.string.diagnostics_value_unknown),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_route_reason),
            diagnosticReasonLabel(snapshot.routeReason),
        )
    }

    DiagnosticsInfoCard(R.string.diagnostics_worker_future_pool_title) {
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_pool_enabled),
            booleanLabel(snapshot.workerPoolEnabled),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_workers_configured),
            snapshot.workerPoolWorkersCount.toString(),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_workers_enabled),
            snapshot.workerPoolEnabledWorkersCount.toString(),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_selected_worker),
            diagnosticValue(snapshot.workerPoolSelectedWorkerName),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_mtproto_worker_integration),
            supportStatusLabel(snapshot.mtProtoWorkerPoolSupport),
        )
    }

    DiagnosticsInfoCard(R.string.diagnostics_runtime_truth_title) {
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_runtime_frontend),
            stringResource(RegstarDiagnosticLabels.frontend(snapshot.runtimeFrontendKind)),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_listener_status),
            if (snapshot.runtimeFrontendKind == "MTPROTO") {
                stringResource(RegstarDiagnosticLabels.listener(snapshot.mtProtoListenerStatus))
            } else {
                stringResource(RegstarDiagnosticLabels.listener(snapshot.socks5ListenerStatus))
            },
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_selected_backend),
            diagnosticRouteLabel(snapshot.selectedBackend, selected = true),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_actual_backend),
            diagnosticRouteLabel(snapshot.actualBackend, selected = false),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_fallback_used),
            snapshot.fallbackUsed?.let { booleanLabel(it) }
                ?: stringResource(R.string.diagnostics_value_unknown),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_route_reason),
            diagnosticReasonLabel(snapshot.routeReason),
        )
        DiagnosticMetricLine(
            stringResource(R.string.audit_diagnostics_last_error),
            stringResource(RegstarDiagnosticLabels.lastError(snapshot.lastErrorCode)),
        )
    }

    DiagnosticsInfoCard(R.string.diagnostics_comparison_title) {
        Text(
            stringResource(R.string.proxy_frontend_socks5_title),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_maturity),
            stringResource(R.string.diagnostics_value_stable),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_default_frontend),
            stringResource(R.string.diagnostics_value_no),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_current_route_support),
            supportStatusLabel(snapshot.socks5RouteSupport),
        )
        Text(
            stringResource(R.string.proxy_frontend_mtproto_title),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(top = 8.dp),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_default_frontend),
            stringResource(R.string.diagnostics_value_yes),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_telegram_link_support),
            supportStatusLabel(snapshot.mtProtoProxyLinkSupport),
        )
        DiagnosticMetricLine(
            stringResource(R.string.diagnostics_current_route_support),
            supportStatusLabel(snapshot.mtProtoRouteSupport),
        )
    }
}

@Composable
private fun DiagnosticsInfoCard(
    titleRes: Int,
    content: @Composable () -> Unit,
) {
    RegstarProbeCard {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(RegstarUiTokens.geometry.xs),
        ) {
            Text(
                stringResource(titleRes),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            content()
        }
    }
}

@Composable
private fun supportStatusLabel(status: DiagnosticSupportStatus): String =
    stringResource(RegstarDiagnosticLabels.support(status))

@Composable
private fun diagnosticRouteLabel(raw: String, selected: Boolean): String {
    val route = raw.trim().lowercase()
    return stringResource(
        if (route.isBlank() || route == "none") {
            if (selected) R.string.audit_diagnostics_route_not_selected else R.string.metrics_no_active_route
        } else {
            RouteDisplayNames.routeLabelRes(route)
        },
    )
}

@Composable
private fun diagnosticReasonLabel(raw: String): String {
    val reason = raw.trim().lowercase()
    return when (reason) {
        "", "none" -> stringResource(R.string.diagnostics_value_none)
        "awaiting_connection" -> stringResource(R.string.audit_diagnostics_awaiting_connection)
        "connected" -> stringResource(R.string.audit_diagnostics_reason_connected)
        "connection_closed" -> stringResource(R.string.audit_diagnostics_reason_closed)
        "ws_unavailable", "ws_blacklisted", "direct_disabled_by_policy", "direct_ws_cooldown",
        "restricted_mode", "primary_routes_exhausted", "tcp_failed", "dc_not_configured",
        "worker_failed" -> RouteFailureReason.label(LocalContext.current, reason)
        else -> stringResource(R.string.diagnostics_value_unknown)
    }
}

@Composable
private fun booleanLabel(value: Boolean): String {
    return stringResource(
        if (value) R.string.diagnostics_value_yes else R.string.diagnostics_value_no,
    )
}

@Composable
private fun diagnosticValue(value: String): String {
    return value.ifBlank { stringResource(R.string.diagnostics_value_none) }
}

@Composable
private fun secretStatusLabel(status: String): String {
    return stringResource(
        when (status) {
            "CONFIGURED_MASKED" -> R.string.diagnostics_secret_configured_masked
            "INVALID" -> R.string.diagnostics_secret_invalid
            else -> R.string.diagnostics_secret_not_configured
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DiagnosticReportActionsCard(
    isGenerating: Boolean,
    persistentLogsEnabled: Boolean,
    persistentLogsSizeLabel: String,
    onCopyReport: () -> Unit,
    onShareReport: () -> Unit,
) {
    RegstarProbeCard {
        Column(
            modifier = Modifier.padding(RegstarUiTokens.geometry.cardPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(R.string.diagnostic_report_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (isGenerating) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(16.dp)
                            .padding(end = 4.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        stringResource(R.string.diagnostic_report_generating),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            RegstarDiagnosticActionGroup { buttonModifier ->
                FilledTonalButton(
                    shape = RegstarUiTokens.geometry.buttonShape,
                    onClick = onCopyReport,
                    enabled = !isGenerating,
                    modifier = buttonModifier,
                ) {
                    Text(stringResource(R.string.diagnostic_report_copy))
                }
                OutlinedButton(
                    shape = RegstarUiTokens.geometry.buttonShape,
                    onClick = onShareReport,
                    enabled = !isGenerating,
                    colors = diagnosticOutlinedColors(),
                    modifier = buttonModifier,
                ) {
                    Text(stringResource(R.string.diagnostic_report_share))
                }
            }
            Text(
                stringResource(
                    if (persistentLogsEnabled) {
                        R.string.persistent_logs_enabled
                    } else {
                        R.string.persistent_logs_disabled
                    },
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (persistentLogsSizeLabel.isNotBlank()) {
                Text(
                    stringResource(R.string.persistent_logs_size, persistentLogsSizeLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!persistentLogsEnabled) {
                Text(
                    stringResource(R.string.persistent_logs_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun WorkerPoolDiagnosticsSummaryBlock(
    uiState: WorkerPoolUiState,
    isChecking: Boolean,
    onCheckAllWorkers: (() -> Unit)?,
    onOpenWorkerPool: (() -> Unit)?,
) {
    val summary = uiState.summary
    RegstarProbeCard {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                stringResource(R.string.worker_health_summary_title),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                stringResource(R.string.worker_chunk_relay_scope),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                stringResource(R.string.worker_pool_strategy_current),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                stringResource(uiState.strategy.labelRes),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
            )
            Text(
                stringResource(R.string.worker_pool_selected_worker),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(summary.selectedWorkerName, style = MaterialTheme.typography.bodySmall)
            Text(
                stringResource(R.string.worker_pool_runtime_worker),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(summary.runtimeWorkerName, style = MaterialTheme.typography.bodySmall)
            Text(
                stringResource(R.string.worker_health_summary_healthy, summary.healthyCount),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp),
            )
            Text(
                stringResource(R.string.worker_health_summary_degraded, summary.degradedCount),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                stringResource(R.string.worker_health_summary_dead, summary.deadCount),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                stringResource(R.string.worker_health_summary_disabled, summary.disabledCount),
                style = MaterialTheme.typography.bodySmall,
            )
            summary.lastCheckTimeLabel?.let { checked ->
                Text(
                    stringResource(R.string.worker_health_summary_last_check, checked),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            summary.lastFailoverReasonLabel?.let { reason ->
                Text(
                    stringResource(R.string.worker_pool_last_failover_reason),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Text(reason, style = MaterialTheme.typography.bodySmall)
            }
            onCheckAllWorkers?.let { action ->
                OutlinedButton(
                    shape = RegstarUiTokens.geometry.buttonShape,
                    onClick = action,
                    colors = diagnosticOutlinedColors(),
                    enabled = !isChecking && summary.enabledCount > 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(16.dp)
                                .padding(end = 8.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        if (isChecking) {
                            stringResource(R.string.worker_health_checking)
                        } else {
                            stringResource(R.string.worker_pool_check_all_workers)
                        },
                    )
                }
            }
            onOpenWorkerPool?.let { open ->
                TextButton(
                    shape = RegstarUiTokens.geometry.buttonShape,
                    onClick = open,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.worker_pool_open))
                }
            }
        }
    }
}

@Composable
private fun WorkerPoolHealthSummaryBlock(
    summary: WorkerPoolHealthSummaryUi,
    isChecking: Boolean,
    onCheckAllWorkers: (() -> Unit)?,
) {
    RegstarProbeCard {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                stringResource(R.string.worker_health_summary_title),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                stringResource(R.string.worker_health_summary_count, summary.workersCount),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                stringResource(R.string.worker_health_summary_healthy, summary.healthyCount),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                stringResource(R.string.worker_health_summary_degraded, summary.degradedCount),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                stringResource(R.string.worker_health_summary_dead, summary.deadCount),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                stringResource(R.string.worker_health_summary_disabled, summary.disabledCount),
                style = MaterialTheme.typography.bodySmall,
            )
            summary.selectedWorkerState?.let { workerState ->
                Text(
                    stringResource(
                        R.string.worker_health_summary_selected_state,
                        stringResource(WorkerHealthUiMapper.stateLabelRes(workerState)),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            summary.lastHealthCheckAtMs?.let { at ->
                val formatted = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                    .format(Date(at))
                Text(
                    stringResource(R.string.worker_health_summary_last_check, formatted),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            onCheckAllWorkers?.let { action ->
                OutlinedButton(
                    shape = RegstarUiTokens.geometry.buttonShape,
                    onClick = action,
                    colors = diagnosticOutlinedColors(),
                    enabled = !isChecking && summary.workersCount > summary.disabledCount,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .size(16.dp)
                                .padding(end = 8.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        if (isChecking) {
                            stringResource(R.string.worker_health_checking)
                        } else {
                            stringResource(R.string.worker_health_check_all)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun WorkerFailoverSummaryBlock(summary: WorkerFailoverSummaryUi) {
    val context = LocalContext.current
    RegstarProbeCard {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                stringResource(R.string.worker_failover_title),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                stringResource(R.string.worker_failover_summary_enabled, summary.enabledWorkersCount),
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                stringResource(R.string.worker_failover_summary_candidates, summary.candidateCount),
                style = MaterialTheme.typography.bodySmall,
            )
            if (summary.selectedWorkerName.isNotBlank()) {
                DiagnosticMetricLine(
                    stringResource(R.string.worker_failover_selected_worker),
                    summary.selectedWorkerName,
                )
            }
            if (summary.runtimeWorkerName.isNotBlank()) {
                DiagnosticMetricLine(
                    stringResource(R.string.worker_failover_runtime_worker),
                    summary.runtimeWorkerName,
                )
            }
            if (summary.lastSuccessfulWorkerName.isNotBlank()) {
                DiagnosticMetricLine(
                    stringResource(R.string.worker_failover_last_successful_worker),
                    summary.lastSuccessfulWorkerName,
                )
            }
            if (summary.lastFailedWorkerName.isNotBlank()) {
                DiagnosticMetricLine(
                    stringResource(R.string.worker_failover_last_failed_worker),
                    summary.lastFailedWorkerName,
                )
            }
            if (summary.failoverReason.isNotBlank()) {
                DiagnosticMetricLine(
                    stringResource(R.string.worker_failover_reason),
                    WorkerFailoverUiMapper.reasonLabel(context, summary.failoverReason),
                )
            }
            if (summary.attemptCount > 0) {
                DiagnosticMetricLine(
                    stringResource(R.string.worker_failover_attempts),
                    summary.attemptCount.toString(),
                )
            }
        }
    }
}

@Composable
private fun WorkerSelectionSummaryBlock(summary: WorkerSelectionSummaryUi) {
    val context = LocalContext.current
    RegstarProbeCard {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                stringResource(R.string.worker_selection_strategy_title),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            DiagnosticMetricLine(
                stringResource(R.string.worker_selection_current_strategy),
                stringResource(WorkerSelectionUiMapper.strategyLabelRes(summary.strategy)),
            )
            DiagnosticMetricLine(
                stringResource(R.string.worker_selection_last_reason),
                WorkerSelectionUiMapper.reasonLabel(context, summary.selectionReason),
            )
            DiagnosticMetricLine(
                stringResource(R.string.worker_selection_candidate_count),
                summary.candidateCount.toString(),
            )
            if (summary.runtimeWorkerName.isNotBlank()) {
                DiagnosticMetricLine(
                    stringResource(R.string.worker_selection_runtime_worker),
                    summary.runtimeWorkerName,
                )
            }
            if (summary.candidateNames.isNotEmpty()) {
                Text(
                    stringResource(R.string.worker_selection_candidate_order),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(top = 6.dp),
                )
                summary.candidateNames.forEachIndexed { index, name ->
                    Text(
                        "${index + 1}. $name",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun RuntimeRouteReadOnlyBlock(runtime: RuntimeRouteUiModel) {
    val context = LocalContext.current
    RegstarProbeCard {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                stringResource(R.string.diagnostics_runtime_title),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            DiagnosticMetricLine(
                stringResource(R.string.route_runtime_configured_mode),
                RouteDisplayNames.modeLabel(context, runtime.configuredMode),
            )
            DiagnosticMetricLine(
                stringResource(R.string.route_runtime_selected_route),
                diagnosticRouteLabel(runtime.selectedRoute, selected = true),
            )
            DiagnosticMetricLine(
                stringResource(R.string.route_runtime_active_route),
                diagnosticRouteLabel(runtime.activeRoute, selected = false),
            )
            DiagnosticMetricLine(
                stringResource(R.string.route_runtime_last_success),
                RouteDisplayNames.routeLabel(context, runtime.lastSuccessfulRoute),
            )
            DiagnosticMetricLine(
                stringResource(R.string.route_runtime_last_failure),
                RouteDisplayNames.routeLabel(context, runtime.lastFailedRoute),
            )
            DiagnosticMetricLine(
                stringResource(R.string.route_runtime_fallback_reason),
                RouteFailureReason.label(context, runtime.fallbackReason),
            )
            if (runtime.currentWorkerName.isNotBlank()) {
                DiagnosticMetricLine(
                    stringResource(R.string.route_runtime_current_worker),
                    runtime.currentWorkerName,
                )
                runtime.currentWorkerState?.let { state ->
                    DiagnosticMetricLine(
                        stringResource(R.string.route_runtime_worker_state),
                        WorkerHealthStateLabels.label(context, state),
                    )
                }
            }
            if (runtime.selectedWorkerName.isNotBlank()) {
                DiagnosticMetricLine(
                    stringResource(R.string.worker_failover_selected_worker),
                    runtime.selectedWorkerName,
                )
            }
            if (runtime.runtimeWorkerName.isNotBlank()) {
                DiagnosticMetricLine(
                    stringResource(R.string.worker_failover_runtime_worker),
                    runtime.runtimeWorkerName,
                )
            }
            if (runtime.workerFailoverReason.isNotBlank() || runtime.workerFailoverActive) {
                DiagnosticMetricLine(
                    stringResource(R.string.worker_failover_active),
                    stringResource(
                        if (runtime.workerFailoverActive) {
                            R.string.worker_failover_enabled
                        } else {
                            R.string.worker_failover_inactive
                        },
                    ),
                )
                if (runtime.workerFailoverReason.isNotBlank()) {
                    DiagnosticMetricLine(
                        stringResource(R.string.worker_failover_reason),
                        WorkerFailoverUiMapper.reasonLabel(context, runtime.workerFailoverReason),
                    )
                }
            }
        }
    }
}

@Composable
private fun RouteProbeResultCard(model: RouteProbeUiModel) {
    val context = LocalContext.current
    val g = RegstarUiTokens.geometry
    var expanded by rememberSaveable(model.target.name) { mutableStateOf(false) }
    val statusColor = when (model.status) {
        RouteProbeStatus.OK -> MaterialTheme.colorScheme.primary
        RouteProbeStatus.FAIL, RouteProbeStatus.TIMEOUT -> MaterialTheme.colorScheme.error
        RouteProbeStatus.PARTIAL -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(Modifier.fillMaxWidth().padding(vertical = g.sm), verticalArrangement = Arrangement.spacedBy(g.xs)) {
        DiagnosticMetricLine(stringResource(RouteProbeUiMapper.targetLabelRes(model.target)),
            stringResource(RouteProbeUiMapper.statusLabelRes(model.status)), valueColor = statusColor)
        if (model.errorCode != RouteProbeErrorCode.NONE) {
            Text(stringResource(RouteProbeUiMapper.errorCodeLabelRes(model.errorCode)),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
        // Do not hide a failed stage behind an expander even when the overall result is partial.
        model.steps.filter { it.status == RouteProbeStatus.FAIL || it.status == RouteProbeStatus.TIMEOUT ||
            it.errorCode != RouteProbeErrorCode.NONE }.forEach { step ->
            val stage = stringResource(RouteProbeUiMapper.stepLabelRes(step.step))
            val reason = stringResource(if (step.errorCode == RouteProbeErrorCode.NONE) RouteProbeUiMapper.statusLabelRes(step.status)
                else RouteProbeUiMapper.errorCodeLabelRes(step.errorCode))
            Text("$stage: $reason", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        if (model.shortDetails.isNotBlank()) {
            Text(model.shortDetails, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (model.target == RouteProbeTarget.WORKER_WEBSOCKET) {
            Text(stringResource(R.string.worker_chunk_relay_scope), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (model.target == RouteProbeTarget.TELEGRAM_REACHABILITY && model.status == RouteProbeStatus.UNSUPPORTED) {
            Text(stringResource(R.string.diagnostics_telegram_unsupported_hint), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (model.latencyMs != null || model.lastCheckedAtMs != null || model.steps.isNotEmpty()) {
            DiagnosticDisclosure(stringResource(R.string.diagnostics_details), expanded, flat = true) { expanded = !expanded }
            if (expanded) {
                model.latencyMs?.let { ms ->
                    DiagnosticMetricLine(stringResource(R.string.diagnostics_latency), stringResource(R.string.diagnostics_latency_ms, ms))
                }
                model.lastCheckedAtMs?.let { at ->
                    DiagnosticMetricLine(stringResource(R.string.diagnostics_last_checked),
                        DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at)))
                }
                model.steps.forEach { step ->
                    val name = stringResource(RouteProbeUiMapper.stepLabelRes(step.step))
                    val status = stringResource(RouteProbeUiMapper.statusLabelRes(step.status))
                    val timing = if (step.latencyMs > 0) " (" + stringResource(R.string.diagnostics_latency_ms, step.latencyMs) + ")" else ""
                    val error = if (step.errorCode != RouteProbeErrorCode.NONE) ": " + context.getString(RouteProbeUiMapper.errorCodeLabelRes(step.errorCode)) else ""
                    Text("$name: $status$timing$error", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun DiagnosticDisclosure(
    label: String,
    expanded: Boolean,
    flat: Boolean = false,
    accentTitle: Boolean = false,
    onClick: () -> Unit,
) {
    val g = RegstarUiTokens.geometry
    val state = stringResource(if (expanded) R.string.audit_diagnostics_expanded else R.string.audit_diagnostics_collapsed)
    val modifier = Modifier.fillMaxWidth().regstarTouchTarget().semantics { stateDescription = state }
    val row: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
        Text(
            label,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Start,
            color = if (accentTitle) MaterialTheme.colorScheme.primary else Color.Unspecified,
        )
        Icon(
            if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = null,
            modifier = Modifier.size(g.iconSize),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (flat) {
        TextButton(
            onClick = onClick,
            modifier = modifier,
            shape = g.buttonShape,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
            content = row,
        )
    } else {
        OutlinedButton(
            onClick = onClick,
            modifier = modifier,
            shape = g.buttonShape,
            colors = diagnosticOutlinedColors(),
            content = row,
        )
    }
}

@Composable
private fun RegstarProbeCard(content: @Composable () -> Unit) {
    val g = RegstarUiTokens.geometry
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(g.cardRadius),
        color = colors.surface,
        contentColor = colors.onSurface,
        border = BorderStroke(g.stroke, colors.outlineVariant),
        content = content,
    )
}

@Composable
private fun DiagnosticMetricLine(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
) {
    val g = RegstarUiTokens.geometry
    val labelContent: @Composable (Modifier) -> Unit = { modifier ->
        Text(
            label,
            modifier,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val valueContent: @Composable (Modifier) -> Unit = { modifier ->
        Text(
            value,
            modifier,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = valueColor,
        )
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = g.xs)) {
        if (maxWidth < 300.dp || LocalDensity.current.fontScale >= 1.3f) {
            Column(verticalArrangement = Arrangement.spacedBy(g.xs)) {
                labelContent(Modifier)
                valueContent(Modifier)
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(g.md)) {
                labelContent(Modifier.weight(0.45f))
                valueContent(Modifier.weight(0.55f))
            }
        }
    }
}
