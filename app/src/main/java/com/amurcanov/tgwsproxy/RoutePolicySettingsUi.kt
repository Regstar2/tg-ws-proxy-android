package com.amurcanov.tgwsproxy

import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun RoutePolicySettingsSection(
    currentProfile: NetworkProfile,
    wifiPolicy: NetworkRoutePolicy,
    mobilePolicy: NetworkRoutePolicy,
    hasSavedWifiPolicy: Boolean,
    hasSavedMobilePolicy: Boolean,
    isProxyRunning: Boolean,
    onApplyRecommendedPreset: () -> Unit,
    onWifiPolicyChange: (NetworkRoutePolicy) -> Unit,
    onMobilePolicyChange: (NetworkRoutePolicy) -> Unit,
    onResetWifiPolicy: () -> Unit,
    onResetMobilePolicy: () -> Unit,
) {
    Text(
        text = stringResource(R.string.route_policy_section_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, bottom = 4.dp),
    )
    Text(
        text = stringResource(R.string.route_policy_section_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 6.dp),
    )
    Text(
        text = stringResource(R.string.route_policy_current_network, stringResource(currentProfile.type.titleRes())),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 8.dp),
    )
    Text(
        text = stringResource(R.string.route_policy_legacy_mode_relation),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 10.dp),
    )
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(RegstarUiTokens.geometry.cardPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.route_policy_recommended_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.route_policy_recommended_description),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
    }
    Spacer(modifier = Modifier.height(10.dp))
    if (isProxyRunning) {
        Text(
            text = stringResource(R.string.route_policy_stop_to_edit),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(bottom = 10.dp),
        )
    }
    RoutePolicyCard(
        title = stringResource(R.string.route_policy_wifi_title),
        networkType = NetworkProfileType.WIFI,
        policy = wifiPolicy,
        hasSavedPolicy = hasSavedWifiPolicy,
        isCurrentNetwork = currentProfile.type == NetworkProfileType.WIFI,
        isProxyRunning = isProxyRunning,
        onPolicyChange = onWifiPolicyChange,
        onReset = onResetWifiPolicy,
    )
    Spacer(modifier = Modifier.height(10.dp))
    RoutePolicyCard(
        title = stringResource(R.string.route_policy_mobile_title),
        networkType = NetworkProfileType.MOBILE,
        policy = mobilePolicy,
        hasSavedPolicy = hasSavedMobilePolicy,
        isCurrentNetwork = currentProfile.type == NetworkProfileType.MOBILE,
        isProxyRunning = isProxyRunning,
        onPolicyChange = onMobilePolicyChange,
        onReset = onResetMobilePolicy,
    )
    Text(
        text = stringResource(R.string.route_policy_legacy_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RoutePolicyCard(
    title: String,
    networkType: NetworkProfileType,
    policy: NetworkRoutePolicy,
    hasSavedPolicy: Boolean,
    isCurrentNetwork: Boolean,
    isProxyRunning: Boolean,
    onPolicyChange: (NetworkRoutePolicy) -> Unit,
    onReset: () -> Unit,
) {
    val normalizedPolicy = NetworkRoutePolicyEditor.normalize(policy.copy(networkType = networkType))
    val controlsEnabled = !isProxyRunning
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier.padding(RegstarUiTokens.geometry.cardPadding),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                stringResource(
                    if (hasSavedPolicy) R.string.route_policy_saved_policy_badge
                    else R.string.route_policy_default_policy_badge,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (isCurrentNetwork) {
                Text(
                    stringResource(R.string.route_policy_effective_now),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            Text(
                text = stringResource(R.string.route_policy_enabled_routes),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            normalizedPolicy.displayOrder.forEach { route ->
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
                onClick = onReset,
                enabled = controlsEnabled && hasSavedPolicy,
                colors = ButtonDefaults.outlinedButtonColors(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.route_policy_reset))
            }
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

private fun NetworkProfileType.titleRes(): Int = when (this) {
    NetworkProfileType.WIFI -> R.string.route_policy_wifi_title
    NetworkProfileType.MOBILE -> R.string.route_policy_mobile_title
    NetworkProfileType.UNKNOWN -> R.string.route_policy_unknown_title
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

private fun NetworkRoutePolicy.enabledRoutesInOrder(): List<RouteKind> {
    return NetworkRoutePolicyEditor.normalize(this).activeRoutes
}
