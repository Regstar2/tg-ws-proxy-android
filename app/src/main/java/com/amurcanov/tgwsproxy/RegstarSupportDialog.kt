package com.amurcanov.tgwsproxy

import android.animation.ValueAnimator
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import com.amurcanov.tgwsproxy.ui.theme.regstarTouchTarget

@Composable
internal fun RegstarSupportDialog(
    colors: ColorScheme,
    title: String,
    onDismissRequest: () -> Unit,
    scroll: ScrollState = rememberScrollState(),
    subtitle: @Composable ColumnScope.() -> Unit = {},
    actions: @Composable () -> Unit,
    pinnedAction: (@Composable (Modifier) -> Unit)? = null,
    pinHeader: Boolean = false,
    footer: SupportFooter = SupportFooter.Inline,
    animateWindow: Boolean = false,
    priorityAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val g = RegstarUiTokens.geometry
    // Keep platform window sizing/back/outside-dismiss behavior; only restyle its content.
    Dialog(onDismissRequest = onDismissRequest) {
        if (animateWindow) RegstarSupportWindowMotion()
        MaterialTheme(
            colorScheme = colors,
            typography = RegstarUiTokens.type.material,
            shapes = g.shapes,
        ) {
            BoxWithConstraints(Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
                val maxDialogHeight = minOf(maxHeight, 560.dp)
                val fontScale = LocalDensity.current.fontScale
                val singleScroll = maxWidth < 280.dp || maxDialogHeight < 420.dp || fontScale >= 1.3f
                val header: @Composable ColumnScope.() -> Unit = {
                    Text(title, style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.semantics { heading() })
                    subtitle()
                }
                Surface(
                    modifier = Modifier.fillMaxWidth().heightIn(max = maxDialogHeight),
                    shape = RoundedCornerShape(g.cardRadius),
                    color = colors.surface,
                    contentColor = colors.onSurface,
                    border = BorderStroke(g.stroke, colors.outlineVariant),
                ) {
                    if (pinnedAction != null) {
                        val dock = footer.canDock(maxWidth.value, maxDialogHeight.value, fontScale)
                        val stickyTitle = pinHeader && maxDialogHeight >=
                            (if (fontScale >= 1.8f) 320.dp else 240.dp)
                        Column(Modifier.fillMaxWidth().padding(g.cardPadding)) {
                            if (stickyTitle) {
                                Column(verticalArrangement = Arrangement.spacedBy(g.xs), content = header)
                                Spacer(Modifier.height(g.md))
                            }
                            Column(
                                Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(scroll),
                                verticalArrangement = Arrangement.spacedBy(g.md),
                            ) {
                                if (!stickyTitle) {
                                    Column(verticalArrangement = Arrangement.spacedBy(g.xs), content = header)
                                }
                                // In compact dialogs, make the primary action reachable without reading every section.
                                if (!dock) priorityAction?.invoke()
                                content()
                                if (!dock) {
                                    if (footer != SupportFooter.Inline) HorizontalDivider(color = colors.outlineVariant)
                                    actions()
                                }
                            }
                            HorizontalDivider(Modifier.padding(vertical = g.sm), color = colors.outlineVariant)
                            if (dock) {
                                if (priorityAction == null) {
                                    actions()
                                } else {
                                    Column(verticalArrangement = Arrangement.spacedBy(g.sm)) {
                                        priorityAction()
                                        actions()
                                    }
                                }
                                Spacer(Modifier.height(g.xs))
                            }
                            pinnedAction(Modifier.fillMaxWidth().regstarTouchTarget())
                        }
                    } else if (singleScroll) {
                        // One scroll target at compact width or large type: actions never clip into a second pane.
                        Column(
                            Modifier.fillMaxWidth().verticalScroll(scroll).padding(g.cardPadding),
                            verticalArrangement = Arrangement.spacedBy(g.md),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(g.xs), content = header)
                            content()
                            HorizontalDivider(color = colors.outlineVariant)
                            actions()
                        }
                    } else {
                        Column(Modifier.padding(g.cardPadding)) {
                            Column(verticalArrangement = Arrangement.spacedBy(g.xs), content = header)
                            Spacer(Modifier.height(g.md))
                            Column(
                                Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(scroll),
                                verticalArrangement = Arrangement.spacedBy(g.md),
                                content = content,
                            )
                            HorizontalDivider(Modifier.padding(vertical = g.sm), color = colors.outlineVariant)
                            actions()
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RegstarSupportWindowMotion() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    val style = if (ValueAnimator.areAnimatorsEnabled()) R.style.RegstarSupportWindowMotion
    else R.style.RegstarSupportWindowNoMotion
    SideEffect {
        if (window.attributes.windowAnimations != style) window.setWindowAnimations(style)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RegstarSupportActions(content: @Composable (Modifier) -> Unit) {
    val g = RegstarUiTokens.geometry
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stack = maxWidth < 280.dp || LocalDensity.current.fontScale >= 1.3f
        if (stack) {
            Column(verticalArrangement = Arrangement.spacedBy(g.xs)) {
                content(Modifier.fillMaxWidth().regstarTouchTarget())
            }
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(g.sm, androidx.compose.ui.Alignment.End),
                verticalArrangement = Arrangement.spacedBy(g.xs),
            ) {
                content(Modifier.regstarTouchTarget())
            }
        }
    }
}

@Composable
internal fun RegstarSupportHeading(title: String) {
    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
internal fun RegstarSupportLink(label: String, link: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        TextButton(shape = RegstarUiTokens.geometry.buttonShape, onClick = onClick, modifier = Modifier.regstarTouchTarget()) {
            Text(link)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RegstarSupportActionIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    val g = RegstarUiTokens.geometry
    Surface(
        onClick = onClick,
        modifier = Modifier.regstarTouchTarget().semantics { role = Role.Button },
        color = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = g.buttonShape,
    ) {
        Box(Modifier.size(g.minTouch), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(g.iconSize))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RegstarSupportTopBar(title: String, backLabel: String, onBack: () -> Unit) {
    val g = RegstarUiTokens.geometry
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(TopAppBarDefaults.windowInsets),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = g.space64)
                .padding(start = g.sm, end = g.lg, top = g.xs, bottom = g.xs),
            horizontalArrangement = Arrangement.spacedBy(g.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RegstarSupportActionIcon(Icons.AutoMirrored.Filled.ArrowBack, backLabel, onBack)
            Text(title, style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f).semantics { heading() })
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
