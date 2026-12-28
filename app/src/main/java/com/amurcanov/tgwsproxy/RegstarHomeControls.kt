package com.amurcanov.tgwsproxy

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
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
    onApply: (String) -> Unit,
    clientChoices: Map<String, String>? = null,
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(PROXY_PREFS_NAME, 0) }
    var selected by remember(context) { mutableStateOf(prefs.getString("home_telegram_client", "").orEmpty()) }
    var menu by remember { mutableStateOf(false) }
    val clients = clientChoices ?: installedWidgetClients(context)
    val defaultClient = clients.values.firstOrNull() ?: stringResource(R.string.widget_client_default_name)
    val automatic = stringResource(R.string.widget_auto)
    val clientDescription = stringResource(R.string.home_apply_choose_client)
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
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val label = when {
                    selected.isEmpty() -> defaultClient
                    else -> clients[selected] ?: stringResource(R.string.widget_client_missing)
                }
                Surface(
                    modifier = Modifier.fillMaxWidth().testTag("home.apply.surface"),
                    shape = g.buttonShape,
                    color = if (running) scheme.secondaryContainer else palette.disabledSurface,
                    contentColor = if (running) scheme.onSecondaryContainer else palette.disabledText,
                    border = BorderStroke(g.stroke, scheme.outlineVariant),
                ) {
                    Row(
                        Modifier.heightIn(min = 56.dp).height(IntrinsicSize.Min),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.weight(1f).fillMaxHeight().testTag("home.apply.client")
                                .clickable(enabled = running, role = Role.Button) { onApply(selected) }
                                .padding(horizontal = g.md, vertical = g.sm),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                stringResource(R.string.home_apply_client_label, label),
                                style = RegstarUiTokens.type.tab,
                                textAlign = TextAlign.Center,
                            )
                        }
                        Box(Modifier.width(g.stroke).height(24.dp).background(scheme.outlineVariant))
                        Box(
                            Modifier.width(48.dp).fillMaxHeight().testTag("home.apply.choose")
                                .clickable(role = Role.Button, onClickLabel = clientDescription) { menu = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = clientDescription,
                                tint = scheme.onSurfaceVariant)
                        }
                    }
                }
                if (menu) {
                    RegstarClientPopup(
                        width = maxWidth,
                        selected = selected,
                        options = listOf("" to automatic) + clients.toList(),
                        onDismiss = { menu = false },
                    ) { key ->
                        prefs.edit().putString("home_telegram_client", key).apply()
                        selected = key
                        menu = false
                    }
                }
            }
        },
    )
}


@Composable
private fun RegstarClientPopup(
    width: Dp,
    selected: String,
    options: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val g = RegstarUiTokens.geometry
    val scheme = MaterialTheme.colorScheme
    val gap = with(LocalDensity.current) { g.sm.roundToPx() }
    val popupHeight = (LocalConfiguration.current.screenHeightDp * 0.52f)
        .coerceIn(112f, 360f).dp
    val position = remember(gap) {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset {
                val below = anchorBounds.bottom + gap
                val above = anchorBounds.top - gap - popupContentSize.height
                val desiredY = if (above >= gap || below + popupContentSize.height > windowSize.height) above else below
                val desiredX = if (layoutDirection == LayoutDirection.Ltr) anchorBounds.left
                    else anchorBounds.right - popupContentSize.width
                return IntOffset(
                    desiredX.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
                    desiredY.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0)),
                )
            }
        }
    }
    Popup(position, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        Surface(
            modifier = Modifier.width(width).heightIn(max = popupHeight).testTag("home.apply.menu"),
            shape = MaterialTheme.shapes.medium,
            color = scheme.surface,
            contentColor = scheme.onSurface,
            border = BorderStroke(g.stroke, scheme.outlineVariant),
        ) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(g.sm),
                verticalArrangement = Arrangement.spacedBy(g.xs),
            ) {
                Text(
                    stringResource(R.string.home_apply_choose_client),
                    modifier = Modifier.padding(horizontal = g.md, vertical = g.sm),
                    style = MaterialTheme.typography.titleSmall,
                )
                HorizontalDivider(color = scheme.outlineVariant)
                Column(Modifier.selectableGroup()) {
                    options.forEach { (key, name) ->
                        val active = key == selected
                        Row(
                            Modifier.fillMaxWidth().clip(g.buttonShape)
                                .background(if (active) scheme.primaryContainer else Color.Transparent)
                                .selectable(selected = active, role = Role.RadioButton, onClick = { onSelect(key) })
                                .heightIn(min = g.minTouch).padding(horizontal = g.md, vertical = g.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                name,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (active) scheme.onPrimaryContainer else scheme.onSurface,
                            )
                            if (active) Icon(Icons.Filled.Check, contentDescription = null, tint = scheme.onPrimaryContainer)
                        }
                    }
                }
            }
        }
    }
}
