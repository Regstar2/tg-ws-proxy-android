package com.amurcanov.tgwsproxy

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import com.amurcanov.tgwsproxy.ui.theme.regstarTouchTarget

/** Equal-priority secondary actions. Reflow instead of squeezing localized labels. */
@Composable
internal fun SettingsSecondaryActionPair(
    firstLabel: String,
    secondLabel: String,
    onFirstClick: () -> Unit,
    onSecondClick: () -> Unit,
    modifier: Modifier = Modifier,
    firstEnabled: Boolean = true,
    secondEnabled: Boolean = true,
    secondContentColor: Color = Color.Unspecified,
) {
    val g = RegstarUiTokens.geometry
    val style = MaterialTheme.typography.labelLarge
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val horizontalPadding = with(density) { g.lg.roundToPx() }
        val gap = with(density) { g.sm.roundToPx() }
        val halfWidth = (constraints.maxWidth - gap).coerceAtLeast(0) / 2
        val minimumColumn = with(density) { (g.space64 * 2 + g.lg).roundToPx() }
        val labels = listOf(firstLabel, secondLabel)
        val horizontal = constraints.hasBoundedWidth && density.fontScale < 1.3f &&
            halfWidth >= minimumColumn && labels.all {
                val textWidth = measurer.measure(it, style = style, softWrap = false).size.width
                textWidth + 2 * horizontalPadding + 1 <= halfWidth
            }
        val textConstraints = if (constraints.hasBoundedWidth) {
            val width = if (horizontal) halfWidth else constraints.maxWidth
            Constraints(maxWidth = (width - 2 * horizontalPadding).coerceAtLeast(0))
        } else {
            Constraints()
        }
        val maxLabelHeight = labels.maxOf {
            measurer.measure(it, style = style, constraints = textConstraints).size.height
        }
        val height = maxOf(g.minTouch, with(density) { maxLabelHeight.toDp() } + g.sm * 2)
        val size = Modifier.heightIn(min = height).regstarTouchTarget()
        if (horizontal) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(g.sm)) {
                SettingsSecondaryAction(firstLabel, onFirstClick, firstEnabled, Modifier.weight(1f).then(size))
                SettingsSecondaryAction(secondLabel, onSecondClick, secondEnabled, Modifier.weight(1f).then(size), secondContentColor)
            }
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(g.sm)) {
                SettingsSecondaryAction(firstLabel, onFirstClick, firstEnabled, Modifier.fillMaxWidth().then(size))
                SettingsSecondaryAction(secondLabel, onSecondClick, secondEnabled, Modifier.fillMaxWidth().then(size), secondContentColor)
            }
        }
    }
}

@Composable
private fun SettingsSecondaryAction(
    label: String,
    onClick: () -> Unit,
    enabled: Boolean,
    modifier: Modifier,
    contentColor: Color = Color.Unspecified,
) {
    val g = RegstarUiTokens.geometry
    val colors = MaterialTheme.colorScheme
    OutlinedButton(
        modifier = modifier,
        onClick = onClick,
        enabled = enabled,
        shape = g.buttonShape,
        border = BorderStroke(g.stroke, if (enabled) colors.outline else colors.outlineVariant),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = if (contentColor == Color.Unspecified) colors.onSurface else contentColor,
        ),
        contentPadding = PaddingValues(horizontal = g.lg, vertical = g.sm),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}
