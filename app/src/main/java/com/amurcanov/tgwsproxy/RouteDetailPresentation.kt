package com.amurcanov.tgwsproxy

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import com.amurcanov.tgwsproxy.ui.theme.regstarTouchTarget

/** Editors and confirmations share one scroll surface, including actions at large font sizes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RouteDetailDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    text: @Composable () -> Unit,
    confirmButton: @Composable () -> Unit,
    dismissButton: @Composable () -> Unit,
) {
    val g = RegstarUiTokens.geometry
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismissRequest) {
        BoxWithConstraints(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
            val stacked = maxWidth < 320.dp || LocalDensity.current.fontScale >= 1.3f
            Surface(
                modifier = Modifier.fillMaxWidth().heightIn(max = minOf(maxHeight, 560.dp)),
                shape = g.shapes.large,
                color = colors.surface,
                contentColor = colors.onSurface,
                border = BorderStroke(g.stroke, colors.outlineVariant),
            ) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(g.cardPadding),
                    verticalArrangement = Arrangement.spacedBy(g.md),
                ) {
                    Column(Modifier.fillMaxWidth().semantics { heading() }) { title() }
                    Column(Modifier.fillMaxWidth()) { text() }
                    if (stacked) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(g.xs),
                        ) {
                            dismissButton()
                            confirmButton()
                        }
                    } else {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(g.sm, Alignment.End),
                            verticalArrangement = Arrangement.spacedBy(g.xs),
                        ) {
                            dismissButton()
                            confirmButton()
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RouteDetailNotice(
    text: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
    announce: Boolean = false,
) {
    val g = RegstarUiTokens.geometry
    val colors = MaterialTheme.colorScheme
    val statusModifier = if (announce) Modifier.semantics { liveRegion = LiveRegionMode.Polite } else Modifier
    Surface(
        modifier = modifier.fillMaxWidth().then(statusModifier),
        shape = g.shapes.large,
        color = if (error) colors.errorContainer else colors.surface,
        contentColor = if (error) colors.onErrorContainer else colors.onSurfaceVariant,
        border = BorderStroke(g.stroke, if (error) colors.error else colors.outlineVariant),
    ) {
        Text(text, Modifier.padding(g.md), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun RouteDetailBadge(text: String) {
    val g = RegstarUiTokens.geometry
    val colors = MaterialTheme.colorScheme
    Surface(
        shape = g.buttonShape,
        color = colors.surfaceVariant,
        contentColor = colors.onSurfaceVariant,
        border = BorderStroke(g.stroke, colors.outlineVariant),
    ) {
        Text(text, Modifier.padding(horizontal = g.sm, vertical = g.xs), style = MaterialTheme.typography.labelLarge)
    }
}
