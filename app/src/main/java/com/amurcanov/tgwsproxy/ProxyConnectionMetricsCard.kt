package com.amurcanov.tgwsproxy

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens

@Composable
fun ProxyConnectionMetricsCard(
    ui: ProxyUiMetrics,
    showMetrics: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!showMetrics) {
        return
    }
    val context = LocalContext.current
    val running = ui.serviceStatus == ProxyServiceStatus.RUNNING ||
        ui.serviceStatus == ProxyServiceStatus.RECONNECTING
    val routeLabel = if (running) {
        ui.runtime.routeRuntime.activeRouteLabel(context, running)
    } else {
        stringResource(R.string.metrics_route_unavailable)
    }
    val hasTraffic = ui.downloadBps > 0.0 || ui.uploadBps > 0.0
    val speed = if (hasTraffic) {
        ConnectionMetricsFormatter.formatSpeedPair(
            ui.downloadBps,
            ui.uploadBps,
            stringResource(R.string.metrics_idle),
        )
    } else {
        stringResource(R.string.metrics_no_traffic)
    }
    val connections = ui.runtime.activeConnections.toString()

    val geometry = RegstarUiTokens.geometry
    Surface(
        shape = RoundedCornerShape(geometry.cardRadius),
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(geometry.stroke, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(geometry.cardPadding), verticalArrangement = Arrangement.spacedBy(geometry.md)) {
            Text(
                stringResource(R.string.metrics_state_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
                fontWeight = FontWeight.SemiBold,
            )
            OverviewMetric(stringResource(R.string.metrics_route), routeLabel, homeRouteLabels())
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            OverviewMetric(
                stringResource(R.string.metrics_speed), speed,
                listOf(stringResource(R.string.metrics_no_traffic), stringResource(R.string.metrics_idle),
                    // A two-direction sample is measured, not rendered or reported as traffic.
                    ConnectionMetricsFormatter.formatSpeedPair(1048473.0, 1048473.0, "")),
            )
            OverviewMetric(stringResource(R.string.metrics_connections), connections)
        }
    }
}

@Composable
private fun OverviewMetric(label: String, value: String, alternatives: List<String> = emptyList()) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val labelText: @Composable (Modifier) -> Unit = { modifier ->
            Text(label, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (maxWidth < 300.dp || LocalDensity.current.fontScale >= 1.3f) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                labelText(Modifier)
                HomeStateText(value, alternatives, MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                labelText(Modifier.weight(0.45f))
                HomeStateText(
                    value, alternatives, MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    modifier = Modifier.weight(0.55f), textAlign = TextAlign.End,
                )
            }
        }
    }
}

@Composable
internal fun MetricLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
        )
    }
}
