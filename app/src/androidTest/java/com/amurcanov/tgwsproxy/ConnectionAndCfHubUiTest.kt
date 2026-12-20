package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConnectionAndCfHubUiTest {
    private val compose = createComposeRule()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)
    private fun label(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test fun mtprotoHostPortAndDomainAreAdjacentAndPortRetainsEdits() {
        var changed = ""
        compose.setContent {
            RegstarUiTheme(dark = false) {
                var port by remember { mutableStateOf("1080") }
                Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                    ProxyFrontendSettingsSection(
                        frontendType = LocalProxyFrontendType.MTPROTO_EXPERIMENTAL,
                        mtProtoConfig = MtProtoProxyConfig(), mtProtoUiStatus = MtProtoUiStatus.values().first(),
                        controlsEnabled = true, portText = port, onPortChange = { port = it; changed = it },
                        onFrontendTypeChange = {}, onMtProtoFakeTlsDomainChange = {},
                        onMtProtoFakeTlsPassthroughChange = {}, onRegenerateSecret = {},
                        onCopyTelegramLink = {}, onShareTelegramLink = {},
                    )
                }
            }
        }
        val host = compose.onNodeWithTag("connection.localHost").getUnclippedBoundsInRoot()
        val field = compose.onNodeWithTag("connection.port")
        val port = field.getUnclippedBoundsInRoot()
        val domain = compose.onNodeWithText(label(R.string.mtproto_fake_tls_domain_label)).getUnclippedBoundsInRoot()
        assertTrue(port.top >= host.bottom)
        assertTrue("host and port belong together", port.top - host.bottom <= 24.dp)
        assertTrue(port.bottom <= domain.bottom)
        field.performScrollTo().performTextReplacement("2345")
        compose.runOnIdle { assertEquals("2345", changed) }
    }

    @Test fun allDestinationsFitCompactViewport() = verifyRoutes(390, 1f, false)
    @Test fun largeTypePreservesScrollableRoutesAndLocks() = verifyRoutes(320, 2f, true)

    private fun verifyRoutes(width: Int, scale: Float, running: Boolean) {
        val clicks = mutableListOf<String>()
        compose.setContent {
            RegstarUiTheme(dark = running) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, scale)) {
                    // Space remaining after the app bars/header on a common phone.
                    Column(Modifier.width(width.dp).height(440.dp).verticalScroll(rememberScrollState())) {
                        CloudflareOverviewContent(
                            domainsSummary = "12 / 16", workerSummary = "Pool: 3", warpSummary = "Profiles: 2",
                            canCheck = !running, onOpenProxyDomains = { clicks += "domains" },
                            onOpenWorkerPool = { clicks += "worker" }, onOpenAwgWarp = { clicks += "warp" },
                            onTestCfDomains = { clicks += "check" }, onOpenWorkerHelp = { clicks += "help" },
                        )
                    }
                }
            }
        }
        for (resource in listOf(R.string.audit_cloudflare_domains, R.string.audit_cloudflare_worker, R.string.awg_warp_profiles_title)) {
            val item = compose.onNodeWithText(label(resource))
            if (scale > 1f) item.performScrollTo()
            item.assertIsDisplayed().assertHasClickAction().assertHeightIsAtLeast(48.dp).performClick()
        }
        val check = compose.onNodeWithText(label(R.string.cf_domains_test)).performScrollTo()
        if (running) check.assertIsNotEnabled() else check.performClick()
        compose.onNodeWithText(label(R.string.cf_worker_help_link)).performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(if (running) listOf("domains", "worker", "warp", "help")
                         else listOf("domains", "worker", "warp", "check", "help"), clicks)
        }
    }
}
