package com.amurcanov.tgwsproxy

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun SettingsLabelValue(label: String, value: String) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {}) {
        val labelStyle = MaterialTheme.typography.bodyMedium
        val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
        val valueStyle = MaterialTheme.typography.bodyLarge
        if (maxWidth < 360.dp || LocalDensity.current.fontScale >= 1.3f) {
            Column {
                Text(label, style = labelStyle, color = labelColor)
                Text(value, style = valueStyle)
            }
        } else {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(label, Modifier.weight(.42f), style = labelStyle, color = labelColor)
                Text(value, Modifier.weight(.58f), style = valueStyle)
            }
        }
    }
}

@Composable
internal fun SettingsToggleLine(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    enabled: Boolean = true,
    compactTrack: Boolean = false,
) {
    Row(
        modifier.fillMaxWidth().toggleable(
            value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange,
        ).heightIn(min = RegstarUiTokens.geometry.minTouch).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (compactTrack) {
            RegstarCompactSwitchTrack(checked = checked, enabled = enabled)
        } else {
            Switch(checked = checked, enabled = enabled, onCheckedChange = null)
        }
    }
}

/** Visual only: the row provides the single focusable, 48 dp switch action. */
@Composable
private fun RegstarCompactSwitchTrack(checked: Boolean, enabled: Boolean) {
    val g = RegstarUiTokens.geometry
    val colors = MaterialTheme.colorScheme
    val trackColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.surfaceVariant
            checked -> colors.primary
            else -> colors.surface
        },
        animationSpec = tween(120),
        label = "workerSwitchTrack",
    )
    val thumbColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.outline
            checked -> colors.onPrimary
            else -> colors.onSurfaceVariant
        },
        animationSpec = tween(120),
        label = "workerSwitchThumb",
    )
    val thumbStart by animateDpAsState(
        targetValue = if (checked) g.switchTrackWidth - g.switchThumbSize - g.switchInset else g.switchInset,
        animationSpec = tween(120),
        label = "workerSwitchPosition",
    )
    Box(
        modifier = Modifier.size(g.switchTrackWidth, g.switchTrackHeight)
            .testTag("settings.compactSwitch.track")
            .background(trackColor, CircleShape)
            .border(
                g.stroke,
                if (!enabled) colors.outlineVariant else if (checked) Color.Transparent else colors.outline,
                CircleShape,
            ),
    ) {
        Box(
            modifier = Modifier.align(Alignment.CenterStart)
                .offset(x = thumbStart)
                .size(g.switchThumbSize)
                .testTag("settings.compactSwitch.thumb")
                .background(thumbColor, CircleShape),
        )
    }
}

@Composable
internal fun SettingsChoiceLine(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier.fillMaxWidth().selectable(
            selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick,
        ).heightIn(min = RegstarUiTokens.geometry.minTouch).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun SettingsNetworkTabs(
    selectedWifi: Boolean,
    wifiLabel: String,
    mobileLabel: String,
    onWifiClick: () -> Unit,
    onMobileClick: () -> Unit,
) {
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup()) {
        SettingsNetworkTab(wifiLabel, selectedWifi, onWifiClick, Modifier.weight(1f).testTag("routes.tab.wifi"))
        SettingsNetworkTab(mobileLabel, !selectedWifi, onMobileClick, Modifier.weight(1f).testTag("routes.tab.mobile"))
    }
}

@Composable
private fun SettingsNetworkTab(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Box(
        modifier.fillMaxHeight().selectable(selected, role = Role.Tab, onClick = onClick).heightIn(min = RegstarUiTokens.geometry.minTouch),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, Modifier.padding(horizontal = 8.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp)
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent))
    }
}

@Composable
internal fun SettingsPopupShape(content: @Composable () -> Unit) {
    // Material3 uses extraSmall by default for dropdowns; only settings popups
    // use the panel radius here, without redefining shapes of nested controls.
    MaterialTheme(shapes = MaterialTheme.shapes.copy(extraSmall = MaterialTheme.shapes.large), content = content)
}

@Composable
internal fun SettingsMenuChoice(label: String, current: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Text(label, style = MaterialTheme.typography.bodyLarge) },
        onClick = onClick,
        modifier = Modifier.heightIn(min = RegstarUiTokens.geometry.minTouch).semantics { selected = current },
        trailingIcon = if (current) {
            { Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
        } else null,
    )
}
