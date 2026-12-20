package com.amurcanov.tgwsproxy

import androidx.annotation.StringRes
import androidx.compose.ui.draw.clip
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import com.amurcanov.tgwsproxy.ui.theme.regstarTouchTarget
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

@Composable
internal fun ProxyOverviewToolCard(
    proxyAddress: String,
    isRunning: Boolean,
    activeModeLabel: String,
    mtProto: Boolean,
    configuredModeLabel: String = "",
    @StringRes connectionStatusLabelRes: Int,
    onCopyLink: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val geometry = RegstarUiTokens.geometry
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(geometry.cardRadius),
        color = colors.surface,
        contentColor = colors.onSurface,
        border = BorderStroke(geometry.stroke, colors.outlineVariant),
    ) {
        Column(Modifier.fillMaxWidth().padding(geometry.cardPadding)) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(geometry.md),
                verticalAlignment = Alignment.Top,
            ) {
                Box(
                    Modifier.padding(top = 4.dp).size(width = 4.dp, height = 20.dp)
                        .background(
                            if (isRunning) colors.primary else colors.onSurfaceVariant,
                            RoundedCornerShape(2.dp),
                        ),
                )
                Column(verticalArrangement = Arrangement.spacedBy(geometry.xs)) {
                    val started = stringResource(R.string.status_running)
                    val stopped = stringResource(R.string.status_stopped)
                    HomeStateText(
                        if (isRunning) started else stopped, listOf(started, stopped),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics {
                            heading()
                            liveRegion = LiveRegionMode.Polite
                        },
                    )
                    val states = listOf(R.string.overview_connection_active, R.string.overview_connection_waiting,
                        R.string.notification_status_reconnecting, R.string.metrics_disconnected)
                    HomeStateText(
                        stringResource(R.string.overview_connection_summary, stringResource(connectionStatusLabelRes)),
                        states.map { stringResource(R.string.overview_connection_summary, stringResource(it)) },
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                    val modeLabels = if (mtProto) {
                        MtProtoUiStatus.entries.filter { it != MtProtoUiStatus.SOCKS5_WS_STABLE }
                            .map { stringResource(it.labelRes()) }
                    } else homeRouteLabels() + configuredModeLabel
                    HomeStateText(
                        activeModeLabel, modeLabels,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(Modifier.padding(top = geometry.lg), color = colors.outlineVariant)
            ProxyAddressCard(proxyAddress, onCopyLink)
        }
    }
}

@Composable
private fun ProxyAddressCard(proxyAddress: String, onCopyLink: () -> Unit) {
    val geometry = RegstarUiTokens.geometry
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = geometry.sm)) {
        val label: @Composable () -> Unit = {
            Text(
                stringResource(R.string.proxy_address_label),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
        }
        val value: @Composable () -> Unit = {
            Text(
                proxyAddress,
                style = MaterialTheme.typography.bodyLarge,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        val copy: @Composable () -> Unit = {
            IconButton(onClick = onCopyLink, modifier = Modifier.regstarTouchTarget().clip(geometry.buttonShape)) {
                Icon(
                    imageVector = Icons.Default.ContentCopy,
                    contentDescription = stringResource(R.string.copy_proxy_link),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (LocalDensity.current.fontScale >= 1.3f && maxWidth < 300.dp) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { label() }
                    copy()
                }
                value()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = geometry.xs)) {
                    label()
                    value()
                }
                copy()
            }
        }
    }
}
