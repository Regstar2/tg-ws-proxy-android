package com.amurcanov.tgwsproxy

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.amurcanov.tgwsproxy.ui.theme.RegstarPalette
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens

/** Measure localized alternatives at the actual width/font scale, without drawing or announcing any of them. */
@Composable
internal fun HomeStateText(
    value: String,
    alternatives: List<String>,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    textAlign: TextAlign = TextAlign.Start,
    centerVertically: Boolean = false,
) {
    val measurer = rememberTextMeasurer(cacheSize = 24)
    val resolvedStyle = LocalTextStyle.current.merge(style)
    Text(
        value, style = resolvedStyle, color = color, textAlign = textAlign,
        modifier = modifier.layout { measurable, constraints ->
            val child = measurable.measure(constraints.copy(minHeight = 0))
            val textConstraints = Constraints(maxWidth = constraints.maxWidth)
            val reserved = alternatives.maxOfOrNull {
                measurer.measure(it, style = resolvedStyle, constraints = textConstraints).size.height
            } ?: 0
            val h = maxOf(reserved, child.height).coerceIn(constraints.minHeight, constraints.maxHeight)
            layout(child.width, h) {
                child.placeRelative(0, if (centerVertically) (h - child.height) / 2 else 0)
            }
        },
    )
}

@Composable
internal fun homeRouteLabels() = listOf(
    stringResource(R.string.metrics_route_unavailable), stringResource(R.string.metrics_no_active_route),
    stringResource(R.string.common_none), stringResource(R.string.route_display_unknown),
    stringResource(R.string.route_display_direct_ws), stringResource(R.string.route_display_cf_proxy),
    stringResource(R.string.route_display_worker), stringResource(R.string.route_display_tcp_fallback),
    stringResource(R.string.route_policy_awg_warp),
)

@Composable
internal fun HomeProxyActions(
    palette: RegstarPalette,
    running: Boolean,
    onToggle: () -> Unit,
    onApply: () -> Unit,
) {
    val g = RegstarUiTokens.geometry
    val scheme = palette.colors
    val start = stringResource(R.string.start_proxy)
    val stop = stringResource(R.string.stop_proxy)
    val control = Modifier.fillMaxWidth().heightIn(min = 56.dp)
    val padding = PaddingValues(horizontal = g.lg, vertical = g.md)
    RegstarOverviewBottomBar(
        colors = scheme,
        primary = {
            Button(
                onClick = onToggle, modifier = control, shape = g.buttonShape, elevation = null,
                contentPadding = padding,
                border = if (running) BorderStroke(g.stroke, scheme.error) else null,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (running) scheme.surface else scheme.primary,
                    contentColor = if (running) scheme.error else scheme.onPrimary,
                ),
            ) {
                HomeStateText(if (running) stop else start, listOf(start, stop), RegstarUiTokens.type.tab,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center, centerVertically = true)
            }
        },
        secondary = {
            FilledTonalButton(
                onClick = onApply, enabled = running, modifier = control,
                shape = g.buttonShape, elevation = null, contentPadding = padding,
                border = if (running) BorderStroke(g.stroke, scheme.outline) else null,
                colors = ButtonDefaults.filledTonalButtonColors(
                    disabledContainerColor = palette.disabledSurface, disabledContentColor = palette.disabledText,
                ),
            ) {
                Text(stringResource(R.string.apply_telegram), style = RegstarUiTokens.type.tab, textAlign = TextAlign.Center)
            }
        },
    )
}
