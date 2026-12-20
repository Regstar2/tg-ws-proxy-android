package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTheme
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Real Home components and synthetic service observations: never calls the service or Telegram. */
@RunWith(AndroidJUnit4::class)
class RegstarHomeGeometryTest {
    private val compose = createComposeRule()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)

    @Test fun normalType() = checkTransitions(1f)
    @Test fun largeType() = checkTransitions(2f)

    private fun checkTransitions(font: Float) {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val samples = listOf(
            ProxyUiMetrics(),
            ProxyUiMetrics(ProxyServiceStatus.STARTING),
            ProxyUiMetrics(ProxyServiceStatus.RUNNING, ProxyRuntimeMetrics(running = true)),
            ProxyUiMetrics(
                ProxyServiceStatus.RUNNING,
                ProxyRuntimeMetrics(running = true, activeConnections = 12L, routeRuntime = RouteRuntimeState(activeRoute = "direct_ws")),
                downloadBps = 1234567.0, uploadBps = 987654.0,
            ),
            ProxyUiMetrics(ProxyServiceStatus.RECONNECTING),
            ProxyUiMetrics(ProxyServiceStatus.ERROR),
            ProxyUiMetrics(),
        )
        var index by mutableIntStateOf(0)
        var showMetrics by mutableStateOf(true)
        var starts = 0
        var stops = 0
        var applies = 0
        compose.setContent {
            RegstarUiTheme(dark = true) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, font)) {
                    val ui = samples[index]
                    val running = index in 1..4
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        HomeProxyActions(RegstarUiTokens.palette(true), running,
                            onToggle = { if (running) stops++ else starts++ }, onApply = { applies++ })
                        Box(Modifier.fillMaxWidth().testTag("test.home.header")) {
                            ProxyOverviewToolCard(
                                proxyAddress = "127.0.0.1:1080", isRunning = running,
                                activeModeLabel = stringResource(if (running) R.string.mtproto_status_local_listening else R.string.mtproto_status_experimental),
                                mtProto = true, connectionStatusLabelRes = overviewConnectionStatusLabel(running, ui),
                                onCopyLink = {},
                            )
                        }
                        ProxyConnectionMetricsCard(ui, showMetrics, Modifier.testTag("test.home.metrics"))
                    }
                }
            }
        }
        fun toggle(i: Int) = compose.onNodeWithText(ctx.getString(if (i in 1..4) R.string.stop_proxy else R.string.start_proxy))
        val apply = compose.onNodeWithText(ctx.getString(R.string.apply_telegram))
        val header = compose.onNodeWithTag("test.home.header")
        val metrics = compose.onNodeWithTag("test.home.metrics")
        val initial = listOf(toggle(0), apply, header, metrics).map { it.getUnclippedBoundsInRoot() }
        toggle(0).assertHeightIsAtLeast(56.dp).performClick()
        apply.assertHeightIsAtLeast(56.dp).assertIsNotEnabled()
        for (i in 1..samples.lastIndex) {
            compose.runOnIdle { index = i }
            val actual = listOf(toggle(i), apply, header, metrics).map { it.getUnclippedBoundsInRoot() }
            assertEquals("Home moves at state $i, font $font", initial, actual)
            if (i in 1..4) apply.assertIsEnabled() else apply.assertIsNotEnabled()
            if (i == 3) {
                toggle(i).performClick()
                apply.performClick()
            }
        }
        compose.runOnIdle { showMetrics = false }
        metrics.assertDoesNotExist()
        assertEquals(initial.take(3), listOf(toggle(0), apply, header).map { it.getUnclippedBoundsInRoot() })
        compose.runOnIdle { assertEquals(listOf(1, 1, 1), listOf(starts, stops, applies)) }
    }
}
