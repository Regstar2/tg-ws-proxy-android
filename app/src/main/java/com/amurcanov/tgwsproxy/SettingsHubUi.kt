package com.amurcanov.tgwsproxy

import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

enum class SettingsPage {
    HOME,
    CONNECTION,
    ROUTES,
    CLOUDFLARE,
    DIAGNOSTICS_LOGS,
    APP,
}

@Composable
internal fun SettingsPageIntro(@StringRes subtitleRes: Int, modifier: Modifier = Modifier) {
    Text(
        text = stringResource(subtitleRes),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.fillMaxWidth().padding(bottom = RegstarUiTokens.geometry.sectionGap),
    )
}

@Composable
fun SettingsSummaryCard(
    networkLabel: String,
    proxyAddress: String,
    proxyTypeLabel: String,
    activeRouteLabel: String,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = RegstarUiTokens.geometry.sectionGap),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(modifier = Modifier.padding(RegstarUiTokens.geometry.cardPadding)) {
            Text(
                text = stringResource(R.string.settings_current_config_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            SettingsLabelValue(stringResource(R.string.settings_network_label), networkLabel)
            SettingsLabelValue(stringResource(R.string.settings_proxy_label), proxyAddress)
            SettingsLabelValue(stringResource(R.string.audit_settings_proxy_type), proxyTypeLabel)
            SettingsLabelValue(stringResource(R.string.route_runtime_active_route), activeRouteLabel)
        }
    }
}

@Composable
fun SettingsNavigationCard(
    onConnectionClick: () -> Unit,
    onRoutesClick: () -> Unit,
    onCloudflareClick: () -> Unit,
    onDiagnosticsLogsClick: () -> Unit,
    onUpdatesClick: () -> Unit,
    onFeedbackClick: () -> Unit,
    onAppClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = RegstarUiTokens.geometry.sectionGap),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
    ) {
        Column(modifier = Modifier.padding(RegstarUiTokens.geometry.cardPadding)) {
            Text(
                text = stringResource(R.string.settings_sections_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 4.dp).semantics { heading() },
            )
            SettingsNavigationRow(
                title = stringResource(R.string.settings_section_connection_title),
                subtitle = stringResource(R.string.settings_section_connection_subtitle),
                onClick = onConnectionClick,
            )
            SettingsNavigationRow(
                title = stringResource(R.string.settings_section_routes_title),
                subtitle = stringResource(R.string.settings_section_routes_subtitle),
                onClick = onRoutesClick,
            )
            SettingsNavigationRow(
                title = stringResource(R.string.settings_section_cloudflare_title),
                subtitle = stringResource(R.string.settings_section_cloudflare_subtitle),
                onClick = onCloudflareClick,
            )
            SettingsNavigationRow(
                title = stringResource(R.string.settings_section_diagnostics_logs_title),
                subtitle = stringResource(R.string.settings_section_diagnostics_logs_subtitle),
                onClick = onDiagnosticsLogsClick,
            )
            SettingsNavigationRow(
                title = stringResource(R.string.update_title),
                subtitle = stringResource(R.string.update_subtitle),
                onClick = onUpdatesClick,
            )
            SettingsNavigationRow(
                title = stringResource(R.string.feedback_title),
                subtitle = stringResource(R.string.feedback_subtitle),
                onClick = onFeedbackClick,
            )
            SettingsNavigationRow(
                title = stringResource(R.string.settings_section_app_title),
                subtitle = stringResource(R.string.settings_section_app_subtitle),
                onClick = onAppClick,
            )
        }
    }
}

@Composable
fun SettingsNavigationRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RegstarUiTokens.geometry.buttonShape)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = RegstarUiTokens.geometry.minTouch)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        androidx.compose.material3.Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun SettingsQuickActionsCard(
    onApplyRecommendedRoutes: () -> Unit,
    onCheckRoutes: () -> Unit,
    applyEnabled: Boolean,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = RegstarUiTokens.geometry.sectionGap),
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
                text = stringResource(R.string.settings_quick_actions_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            FilledTonalButton(
                onClick = onApplyRecommendedRoutes,
                enabled = applyEnabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = RegstarUiTokens.geometry.minTouch),
                shape = RegstarUiTokens.geometry.buttonShape,
            ) {
                Text(stringResource(R.string.settings_apply_recommended_routes))
            }
            OutlinedButton(
                onClick = onCheckRoutes,
                modifier = Modifier.fillMaxWidth().heightIn(min = RegstarUiTokens.geometry.minTouch),
                shape = RegstarUiTokens.geometry.buttonShape,
            ) {
                Text(stringResource(R.string.settings_check_routes))
            }
        }
    }
}

@Composable
fun SettingsHomeScreen(
    networkLabel: String,
    proxyAddress: String,
    proxyTypeLabel: String,
    activeRouteLabel: String,
    applyRecommendedEnabled: Boolean,
    onNavigate: (SettingsPage) -> Unit,
    onApplyRecommendedRoutes: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current

    Column(modifier = modifier.fillMaxWidth()) {
        SettingsSummaryCard(
            networkLabel = networkLabel,
            proxyAddress = proxyAddress,
            proxyTypeLabel = proxyTypeLabel,
            activeRouteLabel = activeRouteLabel,
        )
        SettingsNavigationCard(
            onConnectionClick = { onNavigate(SettingsPage.CONNECTION) },
            onRoutesClick = { onNavigate(SettingsPage.ROUTES) },
            onCloudflareClick = { onNavigate(SettingsPage.CLOUDFLARE) },
            onDiagnosticsLogsClick = { onNavigate(SettingsPage.DIAGNOSTICS_LOGS) },
            onUpdatesClick = {
                context.startActivity(Intent(context, UpdateActivity::class.java))
            },
            onFeedbackClick = {
                context.startActivity(Intent(context, FeedbackActivity::class.java))
            },
            onAppClick = { onNavigate(SettingsPage.APP) },
        )
        SettingsQuickActionsCard(
            onApplyRecommendedRoutes = onApplyRecommendedRoutes,
            onCheckRoutes = { onNavigate(SettingsPage.DIAGNOSTICS_LOGS) },
            applyEnabled = applyRecommendedEnabled,
        )
    }
}
