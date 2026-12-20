package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CfDomainCompactLayoutTest {
    private val compose = createComposeRule()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun filteredEmptyStateCanReturnToAllAtLargeFont() {
        val rows = listOf(CfDomainHealth("sample.example", CfDomainSource.BUILT_IN))
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                RegstarUiTheme(true) {
                    Column(Modifier.size(320.dp, 640.dp)) { CfDomainListScreen(rows) }
                }
            }
        }
        compose.onNodeWithTag("cf.list.filter").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText(context.getString(R.string.cf_list_manual)).performClick()
        compose.onNodeWithText(context.getString(R.string.cf_list_no_matches)).assertExists()
        compose.onNodeWithText(context.getString(R.string.cf_list_clear))
            .assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("sample.example", useUnmergedTree = true).assertExists()
    }

    @Test fun domainListFillsViewportAndLastDomainIsReachable() {
        val rows = (1..24).map { CfDomainHealth("sample$it.example", CfDomainSource.BUILT_IN) }
        compose.setContent {
            RegstarUiTheme(true) {
                Column(Modifier.size(320.dp, 720.dp).testTag("cf.list.host")) {
                    CfDomainListScreen(rows)
                }
            }
        }
        val host = compose.onNodeWithTag("cf.list.host").getUnclippedBoundsInRoot()
        val list = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.ScrollToIndex))
        val viewport = list.getUnclippedBoundsInRoot()
        assertEquals("The list is not capped above the available bottom.", host.bottom.value, viewport.bottom.value, 1f)
        list.performScrollToIndex(rows.lastIndex)
        compose.onNodeWithText("sample24.example", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("cf.list.filter").assertIsDisplayed()
    }

    @Test fun emptyInventoryDoesNotSuggestClearingAFilter() {
        compose.setContent { RegstarUiTheme(false) { CfDomainListScreen(emptyList()) } }
        compose.onNodeWithText(context.getString(R.string.cf_list_empty)).assertExists()
        compose.onNodeWithText(context.getString(R.string.cf_list_clear)).assertDoesNotExist()
    }

    @Test fun invalidSettingsAreExposedWithoutStartingAnyNetworkAction() {
        var actions = 0
        val clicked: () -> Unit = { actions += 1 }
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                RegstarUiTheme(false) {
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        CfProxyDomainsSettingsScreen(
                            summary = CfDomainsSummary(1, 0, 0, 0, 1, 1), lastCheckAtMs = null,
                            upstreamState = CfDomainUpstreamState(), manualCfDomainsText = "bad",
                            invalidManualCfDomains = listOf("bad"), autoUpdateEnabled = true, mirrorEnabled = true,
                            mirrorUrl = "bad", mirrorValidationError = "invalid", isUpdateRunning = false,
                            isProxyRunning = true, isDiagRunning = false, onManualCfDomainsChange = {},
                            cfProxyNoTls = false, onCfProxyNoTlsChange = {}, onAutoUpdateChange = {},
                            onMirrorEnabledChange = {}, onMirrorUrlChange = {}, onTestCfDomains = clicked,
                            onUpdateUpstream = clicked, onResetCooldown = clicked, onTestPrimarySource = clicked,
                            onTestMirrorSource = clicked, onOpenDomainList = clicked,
                        )
                    }
                }
            }
        }
        compose.onNodeWithText(context.getString(R.string.cf_proxy_no_tls_hint)).assertExists()
        compose.onNodeWithText(context.getString(R.string.cf_proxy_no_tls_stop_to_change)).assertExists()
        compose.onNodeWithText(context.getString(R.string.cf_update_mirror_invalid)).performScrollTo().assertExists()
        compose.onNodeWithText(context.getString(R.string.cf_domains_invalid_entries, "bad")).performScrollTo().assertExists()
        compose.runOnIdle { org.junit.Assert.assertEquals(0, actions) }
    }
}
