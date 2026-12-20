package com.amurcanov.tgwsproxy.ui.theme

import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Regstar design-system v1.3.0, tokens/regstar-style.json at dc22bbcc.
// Kept local: the shared Android library requires a newer minimum SDK than this app.
@Immutable
internal data class RegstarPalette(
    val colors: ColorScheme,
    val success: Color,
    val warning: Color,
    val support: Color,
    val disabledSurface: Color,
    val disabledText: Color,
)

internal object RegstarGeometry {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val sectionGap = 24.dp
    val space32 = 32.dp
    val space40 = 40.dp
    val space48 = 48.dp
    val space64 = 64.dp
    val cardPadding = lg
    val smallRadius = xs
    val controlRadius = sm
    val buttonShape = RoundedCornerShape(controlRadius)
    val cardRadius = md
    val minTouch = space48
    val minInputHeight = 56.dp
    val iconSize = 24.dp
    val stroke = 1.dp
    val focusStroke = 2.dp
    val switchTrackWidth = 40.dp
    val switchTrackHeight = 24.dp
    val switchThumbSize = 16.dp
    val switchInset = 4.dp

    val shapes = Shapes(
        extraSmall = RoundedCornerShape(smallRadius), small = RoundedCornerShape(smallRadius),
        medium = RoundedCornerShape(controlRadius), large = RoundedCornerShape(cardRadius),
        extraLarge = RoundedCornerShape(cardRadius),
    )
}

internal object RegstarType {
    // No bundled Inter in this app; the design system specifies platform sans as its fallback.
    private fun style(size: Int, line: Int, weight: FontWeight) = TextStyle(
        fontFamily = FontFamily.SansSerif, fontSynthesis = FontSynthesis.None,
        fontSize = size.sp, lineHeight = line.sp, fontWeight = weight,
    )

    val display = style(40, 48, FontWeight.Bold)
    val keyMetric = style(32, 40, FontWeight.Bold).copy(fontFeatureSettings = "tnum")
    val pageHeading = style(28, 36, FontWeight.Bold)
    val sectionHeading = style(20, 28, FontWeight.SemiBold)
    val cardTitle = style(16, 24, FontWeight.SemiBold)
    val body = style(16, 24, FontWeight.Normal)
    val description = style(14, 20, FontWeight.Normal)
    val button = style(14, 20, FontWeight.Medium)
    val navigation = button
    val tab = style(16, 24, FontWeight.Medium)
    val caption = style(12, 16, FontWeight.Normal)
    val material = Typography(
        displayLarge = display, displayMedium = keyMetric, displaySmall = pageHeading,
        headlineLarge = pageHeading, headlineMedium = sectionHeading, headlineSmall = sectionHeading,
        titleLarge = sectionHeading, titleMedium = cardTitle, titleSmall = cardTitle,
        bodyLarge = body, bodyMedium = description, bodySmall = caption,
        labelLarge = button, labelMedium = tab, labelSmall = caption,
    )
}

private data class Values(
    val background: Color, val surface: Color, val border: Color, val text: Color,
    val muted: Color, val primary: Color, val support: Color, val onPrimary: Color,
    val success: Color, val error: Color, val warning: Color, val functionalBorder: Color,
    val disabledSurface: Color, val disabledText: Color,
)

internal object RegstarUiTokens {
    val geometry = RegstarGeometry
    val type = RegstarType

    private val darkValues = Values(
        background = Color(0xFF0D0D0D), surface = Color(0xFF191919),
        border = Color(0xFF303030), text = Color(0xFFF5F5F5),
        primary = Color(0xFF45BDB5), support = Color(0xFFEB7870),
        onPrimary = Color(0xFF0D0D0D), success = Color(0xFF6BBF80),
        error = Color(0xFFEF6464), warning = Color(0xFFDDB65C),
        muted = Color(0xFFAAAAAA), functionalBorder = Color(0xFF858585),
        disabledSurface = Color(0xFF252525), disabledText = Color(0xFF909090),
    )
    private val lightValues = Values(
        background = Color(0xFFF5F7F7), surface = Color(0xFFFFFFFF),
        border = Color(0xFFDCE3E2), text = Color(0xFF172322),
        primary = Color(0xFF247E78), support = Color(0xFFB94C45),
        onPrimary = Color(0xFFFFFFFF), success = Color(0xFF287A43),
        error = Color(0xFFB83232), warning = Color(0xFF8A6418),
        muted = Color(0xFF526361), functionalBorder = Color(0xFF737373),
        disabledSurface = Color(0xFFE8ECEC), disabledText = Color(0xFF606B69),
    )

    private fun resolve(p: Values, inverse: Values, base: ColorScheme): RegstarPalette {
        val selected = p.primary.copy(alpha = 0.12f).compositeOver(p.surface)
        val scheme = base.copy(
            primary = p.primary, onPrimary = p.onPrimary,
            primaryContainer = selected, onPrimaryContainer = p.text,
            inversePrimary = inverse.primary,
            secondary = p.primary, onSecondary = p.onPrimary,
            secondaryContainer = p.surface, onSecondaryContainer = p.text,
            tertiary = p.support, onTertiary = p.onPrimary,
            tertiaryContainer = p.surface, onTertiaryContainer = p.text,
            background = p.background, onBackground = p.text,
            surface = p.surface, onSurface = p.text,
            surfaceVariant = p.surface, onSurfaceVariant = p.muted,
            surfaceTint = Color.Transparent, inverseSurface = inverse.surface,
            inverseOnSurface = inverse.text, error = p.error, onError = p.onPrimary,
            errorContainer = p.surface, onErrorContainer = p.error,
            outline = p.functionalBorder, outlineVariant = p.border, scrim = Color.Black,
            surfaceDim = p.background, surfaceBright = p.surface,
            surfaceContainerLowest = p.background, surfaceContainerLow = p.surface,
            surfaceContainer = p.surface, surfaceContainerHigh = p.surface,
            surfaceContainerHighest = p.surface,
        )
        return RegstarPalette(scheme, p.success, p.warning, p.support, p.disabledSurface, p.disabledText)
    }

    private val dark = resolve(darkValues, lightValues, darkColorScheme())
    private val light = resolve(lightValues, darkValues, lightColorScheme())
    fun palette(dark: Boolean): RegstarPalette = if (dark) this.dark else light
}

/** Use the app's resolved theme preference; do not infer darkness from the device here. */
@Composable
internal fun RegstarUiTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = RegstarUiTokens.palette(dark).colors,
        typography = RegstarType.material, shapes = RegstarGeometry.shapes, content = content,
    )
}

/** Minimum, not a fixed size: wrapping labels and larger system fonts can expand the hit area. */
internal fun Modifier.regstarTouchTarget(): Modifier =
    sizeIn(minWidth = RegstarGeometry.minTouch, minHeight = RegstarGeometry.minTouch)
