package com.amurcanov.tgwsproxy

import androidx.compose.ui.graphics.luminance
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import org.junit.Assert.*
import org.junit.Test

class RegstarSupportFooterTest {
    @Test fun tipsKeepBothActionsOnPortraitPhoneAtDoubleType() {
        assertTrue(SupportFooter.Tips.canDock(272f, 520f, 2f))
        assertFalse(SupportFooter.Tips.canDock(272f, 230f, 2f))
    }

    @Test fun aboutKeepsSecondaryActionsScrollableWhenLargeOrShort() {
        assertTrue(SupportFooter.About.canDock(352f, 540f, 1f))
        assertFalse(SupportFooter.About.canDock(272f, 540f, 2f))
        assertFalse(SupportFooter.About.canDock(700f, 300f, 1f))
        assertFalse(SupportFooter.About.canDock(180f, 540f, 1f))
    }

    @Test fun otherDialogsKeepTheirExistingActionPlacement() {
        assertFalse(SupportFooter.Inline.canDock(600f, 700f, 1f))
    }

    @Test fun coralAndItsForegroundHaveReadableContrastInBothThemes() {
        listOf(false, true).forEach { dark ->
            val palette = RegstarUiTokens.palette(dark)
            val background = palette.colors.tertiary
            val foreground = palette.colors.onTertiary
            assertEquals(palette.support, background)
            assertEquals(palette.colors.onPrimary, foreground)
            val a = foreground.luminance()
            val b = background.luminance()
            assertTrue((maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f) >= 4.5f)
        }
    }
}
