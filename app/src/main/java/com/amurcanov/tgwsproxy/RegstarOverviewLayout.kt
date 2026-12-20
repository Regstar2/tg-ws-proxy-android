package com.amurcanov.tgwsproxy

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens

@Composable
internal fun RegstarScreenTopBar(
    title: String,
    navigation: (@Composable () -> Unit)?,
    actions: (@Composable RowScope.() -> Unit)? = null,
) {
    val geometry = RegstarUiTokens.geometry
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.background, contentColor = colors.onBackground) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            BoxWithConstraints(Modifier.widthIn(max = 1024.dp).fillMaxWidth()) {
                val density = LocalDensity.current
                val compactTitle = maxWidth < 360.dp || density.fontScale >= 1.5f
                val titleStyle = if (actions == null || compactTitle) {
                    RegstarUiTokens.type.sectionHeading
                } else {
                    RegstarUiTokens.type.pageHeading
                }
                val stackTitle = if (actions == null) {
                    // Without actions, use one toolbar row unless Back would squeeze a word.
                    val measure = rememberTextMeasurer()
                    val titleWidth = constraints.maxWidth - with(density) {
                        (geometry.sm * 4 + if (navigation == null) 0.dp else geometry.minTouch).roundToPx()
                    }
                    title.split(' ', '\n', '\t').any { word ->
                        word.isNotEmpty() && measure.measure(word, style = titleStyle, softWrap = false).size.width > titleWidth
                    }
                } else {
                    compactTitle
                }
                val titleText: @Composable (Modifier) -> Unit = { modifier ->
                    Text(
                        text = title,
                        modifier = modifier.semantics { heading() },
                        style = titleStyle,
                    )
                }
                if (stackTitle) {
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = geometry.sm),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            navigation?.invoke()
                            actions?.let { renderActions ->
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.End,
                                    content = renderActions,
                                )
                            }
                        }
                        titleText(
                            Modifier.fillMaxWidth().padding(
                                start = geometry.lg, end = geometry.lg,
                                top = geometry.xs, bottom = geometry.md,
                            ),
                        )
                    }
                } else {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = geometry.space64)
                            .padding(horizontal = geometry.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        navigation?.invoke()
                        titleText(Modifier.weight(1f).padding(horizontal = geometry.sm, vertical = geometry.sm))
                        actions?.let { Row(content = it) }
                    }
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
        }
    }
}

@Composable
internal fun RegstarOverviewBottomBar(
    colors: ColorScheme,
    primary: @Composable () -> Unit,
    secondary: @Composable () -> Unit,
) {
    val geometry = RegstarUiTokens.geometry
    MaterialTheme(colorScheme = colors, typography = RegstarUiTokens.type.material, shapes = geometry.shapes) {
        Surface(color = colors.background, contentColor = colors.onBackground) {
            Column(
                Modifier.fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                HorizontalDivider(color = colors.outlineVariant)
                BoxWithConstraints(Modifier.widthIn(max = 1024.dp).fillMaxWidth()) {
                    val fontScale = LocalDensity.current.fontScale
                    val sideBySide = maxWidth >= 600.dp && fontScale < 1.3f
                    val height = LocalConfiguration.current.screenHeightDp
                    // A very short multi-window can scroll the bar, leaving the body its own viewport.
                    val shortWindow = height < 460 || (height < 540 && fontScale >= 1.8f)
                    val bounded = if (shortWindow) {
                        Modifier.heightIn(max = (height * 0.42f).coerceAtLeast(48f).dp)
                            .verticalScroll(rememberScrollState())
                    } else Modifier
                    Column(
                        Modifier.fillMaxWidth().then(bounded)
                            .padding(horizontal = if (maxWidth >= 600.dp) geometry.sectionGap else geometry.lg, vertical = geometry.md),
                    ) {
                        if (sideBySide) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(geometry.md),
                            ) {
                                Box(Modifier.weight(1f)) { primary() }
                                Box(Modifier.weight(1f)) { secondary() }
                            }
                        } else {
                            primary()
                            Spacer(Modifier.height(geometry.sm))
                            secondary()
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun RegstarOverviewLayout(
    colors: ColorScheme,
    scrollState: ScrollState,
    showResult: Boolean,
    tool: @Composable ColumnScope.() -> Unit,
    result: @Composable () -> Unit,
) {
    val geometry = RegstarUiTokens.geometry
    MaterialTheme(colorScheme = colors, typography = RegstarUiTokens.type.material, shapes = geometry.shapes) {
        BoxWithConstraints(Modifier.widthIn(max = 1024.dp).fillMaxSize()) {
            val gutter = if (maxWidth >= 600.dp) geometry.sectionGap else geometry.lg
            val wide = showResult && maxWidth >= 720.dp && LocalDensity.current.fontScale <= 1.3f
            Column(
                Modifier.fillMaxSize().verticalScroll(scrollState)
                    .padding(horizontal = gutter, vertical = geometry.lg),
            ) {
                if (wide) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(geometry.sectionGap)) {
                        Column(Modifier.weight(1f), content = tool)
                        Box(Modifier.weight(1f)) { result() }
                    }
                } else {
                    Column(Modifier.fillMaxWidth(), content = tool)
                    if (showResult) {
                        Spacer(Modifier.height(geometry.sectionGap))
                        result()
                    }
                }
            }
        }
    }
}
