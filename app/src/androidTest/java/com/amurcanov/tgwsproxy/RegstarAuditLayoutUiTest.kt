package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.amurcanov.tgwsproxy.diagnostics.DiagnosticsCheckAllBar
import com.amurcanov.tgwsproxy.diagnostics.DiagnosticsScreen
import com.amurcanov.tgwsproxy.diagnostics.DiagnosticsScreenState
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RegstarAuditLayoutUiTest {
    private val compose = createComposeRule()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)

    @Test fun normalLight() = verifyLayout(390, 1f, dark = false)
    @Test fun normalDark() = verifyLayout(390, 1f, dark = true)
    @Test fun compactLightAtLargeFont() = verifyLayout(320, 2f, dark = false)
    @Test fun compactDarkAtLargeFont() = verifyLayout(320, 2f, dark = true)

    private fun verifyLayout(width: Int, fontScale: Float, dark: Boolean) {
        var switchCalls = 0
        var checkAllCalls = 0
        var individualCalls = 0
        val switchEnabled = mutableStateOf(true)
        val isChecking = mutableStateOf(false)
        val switchLabel = "Worker control"
        compose.setContent {
            val density = LocalDensity.current.density
            val geometry = RegstarUiTokens.geometry
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = fontScale)) {
                MaterialTheme(
                    colorScheme = RegstarUiTokens.palette(dark).colors,
                    typography = RegstarUiTokens.type.material,
                    shapes = geometry.shapes,
                ) {
                    var checked by remember { mutableStateOf(false) }
                    Scaffold(
                        modifier = Modifier.width(width.dp).fillMaxHeight(),
                        bottomBar = { DiagnosticsCheckAllBar(isChecking.value, onCheckAll = { checkAllCalls++ }) },
                    ) { innerPadding ->
                        Column(
                            Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding)
                                .verticalScroll(rememberScrollState()),
                        ) {
                            SettingsToggleLine(
                                label = switchLabel,
                                checked = checked,
                                onCheckedChange = { checked = it; switchCalls++ },
                                enabled = switchEnabled.value,
                                compactTrack = true,
                            )
                            DiagnosticsScreen(
                                state = DiagnosticsScreenState(isChecking = isChecking.value),
                                onCheckDirect = { individualCalls++ },
                                onCheckWorker = {},
                                onCheckCloudflare = {},
                                onCheckNetwork = {},
                                onCheckTelegram = {},
                                onCopyReport = {},
                                onShareReport = {},
                            )
                        }
                    }
                }
            }
        }

        val worker = compose.onNodeWithText(switchLabel)
        val track = compose.onNodeWithTag("settings.compactSwitch.track", useUnmergedTree = true)
        val thumb = compose.onNodeWithTag("settings.compactSwitch.thumb", useUnmergedTree = true)
        worker.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertHeightIsAtLeast(48.dp).assertIsOff()
        val trackBounds = track.getUnclippedBoundsInRoot()
        val offThumb = thumb.getUnclippedBoundsInRoot()
        assertEquals(40f, (trackBounds.right - trackBounds.left).value, 1f)
        assertEquals(24f, (trackBounds.bottom - trackBounds.top).value, 1f)
        assertEquals(16f, (offThumb.right - offThumb.left).value, 1f)
        assertEquals(4f, (offThumb.left - trackBounds.left).value, 1f)
        worker.performClick().assertIsOn()
        val onThumb = thumb.getUnclippedBoundsInRoot()
        assertEquals(4f, (trackBounds.right - onThumb.right).value, 1f)
        compose.runOnIdle { assertEquals(1, switchCalls); switchEnabled.value = false }
        worker.assertIsNotEnabled()

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val primary = compose.onNodeWithText(context.getString(R.string.diagnostics_check_all))
        val idle = compose.onNodeWithText(context.getString(R.string.diagnostics_empty_title))
        val disclosure = compose.onNodeWithText(context.getString(R.string.audit_diagnostics_individual_checks))
        val individual = compose.onNodeWithText(context.getString(R.string.diagnostics_check_direct))
        individual.assertDoesNotExist()
        val primaryBounds = primary.getUnclippedBoundsInRoot()
        val idleBounds = idle.getUnclippedBoundsInRoot()
        val disclosureBounds = disclosure.getUnclippedBoundsInRoot()
        assertTrue("Primary check belongs in the footer.", disclosureBounds.bottom <= primaryBounds.top)
        assertTrue("Individual checks belong after visible state.", idleBounds.bottom <= disclosureBounds.top)
        primary.assertIsDisplayed().performClick()
        disclosure.performScrollTo().performClick()
        individual.performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(1, checkAllCalls)
            assertEquals(1, individualCalls)
            isChecking.value = true
        }
        primary.assertIsDisplayed().assertIsNotEnabled()
        individual.assertIsNotEnabled()
    }
}
