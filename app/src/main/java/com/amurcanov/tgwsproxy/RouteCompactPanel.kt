package com.amurcanov.tgwsproxy

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens

/** Measured inside the card: 390 dp phones can pair values even after outer and inner margins. */
@Composable
internal fun RouteCompactMetric(label: String, value: String) {
    val g = RegstarUiTokens.geometry
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = g.xs).semantics(mergeDescendants = true) {}) {
        val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
        val style = MaterialTheme.typography.bodyMedium
        if (maxWidth >= 288.dp && LocalDensity.current.fontScale < 1.3f) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(g.sm)) {
                Text(label, Modifier.weight(.42f), style = style, color = labelColor)
                Text(value, Modifier.weight(.58f), style = style, fontWeight = FontWeight.Medium)
            }
        } else {
            Column {
                Text(label, style = style, color = labelColor)
                Text(value, style = style, fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** A single accessible 48 dp disclosure; opening it never invokes a network or configuration action. */
@Composable
internal fun RoutePanelDisclosure(title: String, content: @Composable () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val g = RegstarUiTokens.geometry
    val state = stringResource(if (open) R.string.route_panel_expanded else R.string.route_panel_collapsed)
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }
            .heightIn(min = g.minTouch).semantics { stateDescription = state },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(g.sm),
    ) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
        Icon(if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null)
    }
    if (open) content()
}
