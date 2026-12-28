package com.amurcanov.tgwsproxy

import androidx.compose.ui.draw.clip
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

enum class RoutesSettingsPage {
    OVERVIEW,
    WIFI,
    MOBILE,
    ADVANCED,
}

@Composable
fun RoutesSettingsScreen(
    page: RoutesSettingsPage,
    onPageChange: (RoutesSettingsPage) -> Unit,
    currentProfile: NetworkProfile,
    connectionMode: ConnectionMode,
    isProxyRunning: Boolean,
    wifiPolicy: NetworkRoutePolicy,
    mobilePolicy: NetworkRoutePolicy,
    hasSavedWifiPolicy: Boolean,
    hasSavedMobilePolicy: Boolean,
    policySnapshot: RoutePolicyDiagnosticsSnapshot,
    reconfigureStatus: ReconfigureStatus,
    routeProbeReport: EffectiveRouteProbeReport?,
    isRouteProbeRunning: Boolean,
    onConnectionModeChange: (ConnectionMode) -> Unit,
    onApplyRecommendedPreset: () -> Unit,
    onWifiPolicyChange: (NetworkRoutePolicy) -> Unit,
    onMobilePolicyChange: (NetworkRoutePolicy) -> Unit,
    onResetWifiPolicy: () -> Unit,
    onResetMobilePolicy: () -> Unit,
    onCopyPolicyDiagnostics: () -> Unit,
    onRunRouteProbe: () -> Unit,
    onCopyRouteProbeReport: () -> Unit,
    workerConfigured: Boolean = false,
    awgConfigured: Boolean = false,
    modifier: Modifier = Modifier,
) {
    when (page) {
        RoutesSettingsPage.OVERVIEW, RoutesSettingsPage.WIFI, RoutesSettingsPage.MOBILE -> {
            OrderedRoutesSettings(
                wifiPolicy = wifiPolicy,
                mobilePolicy = mobilePolicy,
                onWifiPolicyChange = onWifiPolicyChange,
                onMobilePolicyChange = onMobilePolicyChange,
                onResetWifiPolicy = onResetWifiPolicy,
                onResetMobilePolicy = onResetMobilePolicy,
                reconfigureStatus = reconfigureStatus,
                workerConfigured = workerConfigured,
                awgConfigured = awgConfigured,
            )
        }
        RoutesSettingsPage.ADVANCED -> {
            Column(modifier = modifier.fillMaxWidth()) {
                RouteAdvancedDiagnostics(
                    policySnapshot = policySnapshot,
                    reconfigureStatus = reconfigureStatus,
                    routeProbeReport = routeProbeReport,
                    isRouteProbeRunning = isRouteProbeRunning,
                    onCopyPolicyDiagnostics = onCopyPolicyDiagnostics,
                    onRunRouteProbe = onRunRouteProbe,
                    onCopyRouteProbeReport = onCopyRouteProbeReport,
                )
            }
        }
    }
}

@Composable
private fun RoutesOverview(
    currentProfile: NetworkProfile,
    connectionMode: ConnectionMode,
    isProxyRunning: Boolean,
    wifiPolicy: NetworkRoutePolicy,
    mobilePolicy: NetworkRoutePolicy,
    hasSavedWifiPolicy: Boolean,
    hasSavedMobilePolicy: Boolean,
    policySnapshot: RoutePolicyDiagnosticsSnapshot,
    onConnectionModeChange: (ConnectionMode) -> Unit,
    onApplyRecommendedPreset: () -> Unit,
    onOpenWifi: () -> Unit,
    onOpenMobile: () -> Unit,
    onOpenAdvanced: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val currentNetworkLabel = remember(currentProfile.type) {
        RoutePolicyDisplayNames.networkTypeLabel(context, currentProfile.type)
    }
    val currentProfileLabel = remember(policySnapshot.source, policySnapshot.hasSavedPolicyForType) {
        if (policySnapshot.hasSavedPolicyForType) {
            context.getString(R.string.routes_profile_configured)
        } else {
            RoutePolicyDisplayNames.sourceLabel(context, policySnapshot.source)
        }
    }
    val currentPreferenceLabel = remember(policySnapshot.policy.preferredRoute) {
        policySnapshot.policy.preferredRoute
            ?.let { RoutePolicyDisplayNames.routeLabel(context, it) }
            ?: context.getString(R.string.common_none)
    }
    val wifiSummary = remember(wifiPolicy) { formatPolicySummary(context, wifiPolicy) }
    val mobileSummary = remember(mobilePolicy) { formatPolicySummary(context, mobilePolicy) }

    Column(modifier = modifier.fillMaxWidth()) {
        if (isProxyRunning) {
            SettingsSectionLockedSummary(R.string.settings_routes_locked)
            Spacer(modifier = Modifier.height(8.dp))
        }

        RoutesSectionCard(titleRes = R.string.routes_overview_current_title) {
            MetricLine(stringResource(R.string.routes_current_network), currentNetworkLabel)
            MetricLine(stringResource(R.string.routes_current_profile), currentProfileLabel)
            MetricLine(stringResource(R.string.routes_current_preference), currentPreferenceLabel)
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            stringResource(R.string.connection_mode_label),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        )
        ConnectionModePicker(
            connectionMode = connectionMode,
            enabled = !isProxyRunning,
            onConnectionModeChange = onConnectionModeChange,
        )
        connectionMode.hintRes()?.let { hintRes ->
            Text(
                stringResource(hintRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }

        RoutesSectionCard(titleRes = R.string.routes_overview_recommended_title) {
            Text(
                stringResource(R.string.route_policy_recommended_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            OutlinedButton(
                shape = RegstarUiTokens.geometry.buttonShape,
                onClick = onApplyRecommendedPreset,
                enabled = !isProxyRunning,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.route_policy_recommended_apply))
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            stringResource(R.string.routes_overview_profiles_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        RouteProfileSummaryRow(
            title = stringResource(R.string.route_policy_wifi_title),
            summary = wifiSummary,
            isActiveNow = currentProfile.type == NetworkProfileType.WIFI,
            isConfigured = hasSavedWifiPolicy,
            actionLabel = stringResource(R.string.routes_open_wifi),
            onClick = onOpenWifi,
        )
        Spacer(modifier = Modifier.height(8.dp))
        RouteProfileSummaryRow(
            title = stringResource(R.string.route_policy_mobile_title),
            summary = mobileSummary,
            isActiveNow = currentProfile.type == NetworkProfileType.MOBILE,
            isConfigured = hasSavedMobilePolicy,
            actionLabel = stringResource(R.string.routes_open_mobile),
            onClick = onOpenMobile,
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            stringResource(R.string.routes_overview_advanced_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        RoutesNavigationRow(
            title = stringResource(R.string.routes_diagnostics_advanced),
            subtitle = stringResource(R.string.routes_open_advanced),
            onClick = onOpenAdvanced,
        )
    }
}

@Composable
private fun ConnectionModePicker(
    connectionMode: ConnectionMode,
    enabled: Boolean,
    onConnectionModeChange: (ConnectionMode) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { expanded = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = RegstarUiTokens.geometry.minInputHeight),
            shape = RegstarUiTokens.geometry.buttonShape,
        ) {
            Text(stringResource(connectionMode.displayLabelRes()))
        }
        SettingsPopupShape {
            androidx.compose.material3.DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                ConnectionMode.entries.forEach { mode ->
                    SettingsMenuChoice(
                        label = stringResource(mode.displayLabelRes()),
                        current = mode == connectionMode,
                        onClick = {
                            expanded = false
                            onConnectionModeChange(mode)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun RouteProfileSummaryRow(
    title: String,
    summary: String,
    isActiveNow: Boolean,
    isConfigured: Boolean,
    actionLabel: String,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(modifier = Modifier.padding(RegstarUiTokens.geometry.cardPadding)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (isConfigured) {
                Text(
                    stringResource(R.string.routes_profile_configured),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isActiveNow) {
                Text(
                    stringResource(R.string.routes_profile_active_now),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
            TextButton(
                shape = RegstarUiTokens.geometry.buttonShape,
                onClick = onClick,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(actionLabel)
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun RoutesNavigationRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        SettingsNavigationRow(
            title = title,
            subtitle = subtitle,
            onClick = onClick,
            modifier = Modifier.padding(horizontal = RegstarUiTokens.geometry.cardPadding),
        )
    }
}

@Composable
fun RouteProfileEditor(
    profileType: NetworkProfileType,
    policy: NetworkRoutePolicy,
    isCurrentProfile: Boolean,
    hasSavedPolicy: Boolean,
    isProxyRunning: Boolean,
    onPolicyChange: (NetworkRoutePolicy) -> Unit,
    onResetPolicy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val normalizedPolicy = NetworkRoutePolicyEditor.normalize(policy.copy(networkType = profileType))
    val controlsEnabled = !isProxyRunning
    val routeOrder = normalizedPolicy.displayOrder
    var awgConfigReady by remember { mutableStateOf(AwgWarpConfigStore.hasConfig(context)) }
    var awgImportFailed by remember { mutableStateOf(false) }
    val awgConfigPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val result = AwgWarpConfigStore.importConfig(context, uri)
            awgConfigReady = AwgWarpConfigStore.hasConfig(context)
            awgImportFailed = result.isFailure
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        if (isProxyRunning) {
            Text(
                stringResource(R.string.route_policy_stop_to_edit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(
                    if (hasSavedPolicy) R.string.route_policy_saved_policy_badge
                    else R.string.route_policy_default_policy_badge,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (isCurrentProfile) {
                Text(
                    stringResource(R.string.routes_profile_active_now),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            stringResource(R.string.route_policy_enabled_routes),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        routeOrder.forEach { route ->
            val checked = route in normalizedPolicy.enabledRoutes
            val canDisable = normalizedPolicy.enabledRoutes.size > 1 || !checked
            RouteToggleRow(
                route = route,
                checked = checked,
                enabled = controlsEnabled && canDisable,
                onCheckedChange = { enabled ->
                    onPolicyChange(NetworkRoutePolicyEditor.setRouteEnabled(normalizedPolicy, route, enabled))
                },
            )
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
        ) {
            Column(
                modifier = Modifier.padding(RegstarUiTokens.geometry.cardPadding),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.awg_warp_config_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    stringResource(
                        if (awgConfigReady) R.string.awg_warp_config_ready else R.string.awg_warp_config_missing,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (awgImportFailed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (awgImportFailed) {
                    Text(
                        stringResource(R.string.awg_warp_config_import_failed),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Text(
                    stringResource(R.string.awg_warp_config_mtproto_only),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    shape = RegstarUiTokens.geometry.buttonShape,
                    onClick = { awgConfigPicker.launch(arrayOf("*/*")) },
                    enabled = controlsEnabled,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.awg_warp_config_import))
                }
                if (awgConfigReady) {
                    TextButton(
                        shape = RegstarUiTokens.geometry.buttonShape,
                        onClick = {
                            awgConfigReady = !AwgWarpConfigStore.remove(context)
                            awgImportFailed = false
                        },
                        enabled = controlsEnabled,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.awg_warp_config_remove))
                    }
                }
            }
        }

        RouteDropdown(
            label = stringResource(R.string.route_policy_preferred_route),
            value = normalizedPolicy.preferredRoute?.let { stringResource(it.labelRes()) }.orEmpty(),
            enabled = controlsEnabled,
        ) { close ->
            normalizedPolicy.enabledRoutesInOrder().forEach { route ->
                SettingsMenuChoice(
                    label = stringResource(route.labelRes()),
                    current = route == normalizedPolicy.preferredRoute,
                    onClick = {
                        onPolicyChange(NetworkRoutePolicyEditor.setPreferredRoute(normalizedPolicy, route))
                        close()
                    },
                )
            }
        }
        RouteDropdown(
            label = stringResource(R.string.route_policy_auto_strategy),
            value = stringResource(normalizedPolicy.autoStrategy.displayLabelRes()),
            enabled = controlsEnabled,
        ) { close ->
            AutoStrategy.entries.forEach { strategy ->
                SettingsMenuChoice(
                    label = stringResource(strategy.displayLabelRes()),
                    current = strategy == normalizedPolicy.autoStrategy,
                    onClick = {
                        onPolicyChange(normalizedPolicy.copy(autoStrategy = strategy))
                        close()
                    },
                )
            }
        }
        SettingsToggleLine(
            label = stringResource(R.string.route_policy_allow_fallback),
            hint = stringResource(R.string.route_policy_allow_fallback_hint),
            checked = normalizedPolicy.allowFallback,
            enabled = controlsEnabled,
            onCheckedChange = { onPolicyChange(normalizedPolicy.copy(allowFallback = it)) },
        )
        OutlinedButton(
            shape = RegstarUiTokens.geometry.buttonShape,
            onClick = onResetPolicy,
            enabled = controlsEnabled && hasSavedPolicy,
            colors = ButtonDefaults.outlinedButtonColors(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
        ) {
            Text(stringResource(R.string.route_policy_reset))
        }
        Text(
            stringResource(R.string.route_policy_legacy_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 12.dp),
        )
    }
}

@Composable
fun RouteAdvancedDiagnostics(
    policySnapshot: RoutePolicyDiagnosticsSnapshot,
    reconfigureStatus: ReconfigureStatus,
    routeProbeReport: EffectiveRouteProbeReport?,
    isRouteProbeRunning: Boolean,
    onCopyPolicyDiagnostics: () -> Unit,
    onRunRouteProbe: () -> Unit,
    onCopyRouteProbeReport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RoutePolicyDiagnosticsCard(
            snapshot = policySnapshot,
            reconfigureStatus = reconfigureStatus,
            onCopyDiagnostics = onCopyPolicyDiagnostics,
        )
        RouteLevelDiagnosticsCard(
            report = routeProbeReport,
            isRunning = isRouteProbeRunning,
            onRunProbe = onRunRouteProbe,
            onCopyReport = onCopyRouteProbeReport,
        )
    }
}

@Composable
private fun RoutesSectionCard(
    titleRes: Int,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(modifier = Modifier.padding(RegstarUiTokens.geometry.cardPadding)) {
            Text(
                stringResource(titleRes),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            content()
        }
    }
}

@Composable
private fun RouteToggleRow(
    route: RouteKind,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    SettingsToggleLine(
        label = stringResource(route.labelRes()),
        hint = stringResource(route.hintRes()),
        checked = checked,
        enabled = enabled,
        onCheckedChange = onCheckedChange,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RouteDropdown(
    label: String,
    value: String,
    enabled: Boolean,
    content: @Composable (close: () -> Unit) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { if (enabled) expanded = it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = value,
            shape = RegstarUiTokens.geometry.buttonShape,
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor()
                .fillMaxWidth()
                .heightIn(min = RegstarUiTokens.geometry.minInputHeight),
        )
        SettingsPopupShape {
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                content { expanded = false }
            }
        }
    }
}

private fun formatPolicySummary(context: android.content.Context, policy: NetworkRoutePolicy): String {
    val normalized = NetworkRoutePolicyEditor.normalize(policy)
    val routes = normalized.enabledRoutesInOrder()
        .joinToString(", ") { context.getString(it.labelRes()) }
    val preferred = normalized.preferredRoute
        ?.let { context.getString(it.labelRes()) }
        ?: context.getString(R.string.common_none)
    return context.getString(R.string.route_policy_compact_enabled_routes, routes) +
        " · " +
        context.getString(R.string.route_policy_compact_preferred, preferred)
}

private fun NetworkRoutePolicy.enabledRoutesInOrder(): List<RouteKind> {
    return NetworkRoutePolicyEditor.normalize(this).activeRoutes
}

private fun RouteKind.labelRes(): Int = when (this) {
    RouteKind.DIRECT_WS -> R.string.route_policy_direct_ws
    RouteKind.WORKER_WS -> R.string.route_policy_worker_ws
    RouteKind.CF_PROXY_WS -> R.string.route_policy_cf_proxy_ws
    RouteKind.AWG_WARP -> R.string.route_policy_awg_warp
    RouteKind.TCP_FALLBACK -> R.string.route_policy_tcp_fallback
    else -> R.string.route_policy_custom_socks5
}

private fun RouteKind.hintRes(): Int = when (this) {
    RouteKind.DIRECT_WS -> R.string.route_policy_direct_ws_hint
    RouteKind.WORKER_WS -> R.string.route_policy_worker_ws_hint
    RouteKind.CF_PROXY_WS -> R.string.route_policy_cf_proxy_ws_hint
    RouteKind.AWG_WARP -> R.string.route_policy_awg_warp_hint
    RouteKind.TCP_FALLBACK -> R.string.route_policy_tcp_fallback_hint
    else -> R.string.route_policy_custom_socks5_hint
}

private fun AutoStrategy.displayLabelRes(): Int = when (this) {
    AutoStrategy.BALANCED -> R.string.adaptive_strategy_balanced
    AutoStrategy.DIRECT_PREFERRED -> R.string.adaptive_strategy_direct
    AutoStrategy.WORKER_PREFERRED -> R.string.adaptive_strategy_worker
    AutoStrategy.CF_PREFERRED -> R.string.adaptive_strategy_cf
    AutoStrategy.STRICT_FAST_FAILOVER -> R.string.adaptive_strategy_fast_failover
}
