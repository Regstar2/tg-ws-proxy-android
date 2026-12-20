package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RegstarSettingsLayoutTest {
    private val compose = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)

    @Test fun compactLightAtLargeFont() = verifyCompactSettings(dark = false)

    @Test fun compactDarkAtLargeFont() = verifyCompactSettings(dark = true)

    @Test fun russianDiagnosticsTitleWrapsOnlyBetweenWordsAtLargeFont() {
        val title = "Диагностика маршрутов"
        var backCount = 0
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                Column(Modifier.width(320.dp)) {
                    RegstarScreenTopBar(title, navigation = { IconButton(onClick = { backCount++ }) { Text("‹") } })
                }
            }
        }
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(title).performSemanticsAction(SemanticsActions.GetTextLayoutResult) {
            it(layouts)
        }
        val text = layouts.single()
        assertTrue("The full title must be visible.", !text.hasVisualOverflow)
        assertTrue("The title needs no more than two full words/lines.", text.lineCount <= 2)
        assertEquals(title.length, text.getLineEnd(text.lineCount - 1, visibleEnd = true))
        for (line in 1 until text.lineCount) {
            assertTrue("Do not split a word across lines.", title[text.getLineStart(line) - 1].isWhitespace())
        }
        compose.onNodeWithText("‹").performClick()
        compose.runOnIdle { assertEquals(1, backCount) }
    }

    private fun verifyCompactSettings(dark: Boolean) {
        var switchCalls = 0
        var opened = 0
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                    var wifi by remember { mutableStateOf(true) }
                    var enabled by remember { mutableStateOf(false) }
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        SettingsNetworkTabs(wifi, "Wi-Fi", "Mobile network", { wifi = true }, { wifi = false })
                        SettingsToggleLine("Start after reboot", enabled, { enabled = it; switchCalls++ })
                        SettingsToggleLine("Locked switch", false, {}, enabled = false)
                        SettingsNavigationRow("Connection", "Connection settings", { opened++ })
                        SettingsChoiceLine("System", true, {})
                        SettingsMenuChoice("Preferred connection", true, {})
                        SettingsMenuChoice("Fallback connection", false, {})
                        SettingsLabelValue("Current route", "Cloudflare proxy over mobile data")
                    }
                }
            }
        }

        val switch = compose.onNodeWithText("Start after reboot")
        switch.performScrollTo().assertHeightIsAtLeast(48.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertIsOff().performClick()
        switch.assertIsOn()
        compose.onNodeWithText("Locked switch").assertIsNotEnabled()
        compose.onNodeWithText("Connection").performScrollTo().assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("System").performScrollTo().assertIsSelected()
        compose.onNodeWithText("Preferred connection").performScrollTo()
            .assertIsSelected().assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Fallback connection").performScrollTo()
            .assertHeightIsAtLeast(48.dp)
        compose.onNodeWithText("Current route", useUnmergedTree = true).performScrollTo()
        val key = compose.onNodeWithText("Current route", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val value = compose.onNodeWithText("Cloudflare proxy over mobile data", useUnmergedTree = true)
            .getUnclippedBoundsInRoot()
        assertTrue("The value must wrap below its label at 320 dp and 200% font.", value.top >= key.bottom)
        compose.onNodeWithTag("routes.tab.mobile").performScrollTo().performClick().assertIsSelected()
        compose.onNodeWithTag("routes.tab.wifi").assertHeightIsAtLeast(48.dp)
        compose.runOnIdle { assertEquals(1, switchCalls); assertEquals(1, opened) }
    }
}
