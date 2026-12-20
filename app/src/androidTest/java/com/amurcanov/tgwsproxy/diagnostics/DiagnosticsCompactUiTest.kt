package com.amurcanov.tgwsproxy.diagnostics

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.amurcanov.tgwsproxy.R
import com.amurcanov.tgwsproxy.routeprobe.RouteProbeErrorCode
import com.amurcanov.tgwsproxy.routeprobe.RouteProbeStatus
import com.amurcanov.tgwsproxy.routeprobe.RouteProbeTarget
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTheme
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import com.amurcanov.tgwsproxy.ForegroundComposeHostRule
import org.junit.rules.RuleChain
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DiagnosticsCompactUiTest {
    private val compose = createComposeRule()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)

    @Test fun normalLight() = inspect(390, 1f, false)
    @Test fun narrowDarkLargeText() = inspect(320, 2f, true)

    private fun inspect(width: Int, font: Float, dark: Boolean) {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        var check = 0
        var copies = 0
        var shares = 0
        val checksRun = mutableListOf<Int>()
        val isChecking = mutableStateOf(false)
        val error = RouteProbeUiModel(RouteProbeTarget.DIRECT_WEBSOCKET, RouteProbeStatus.FAIL,
            errorCode = RouteProbeErrorCode.DNS_FAILED)
        compose.setContent {
            val actual = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(actual.density, font)) {
                RegstarUiTheme(dark = dark) {
                    Box(Modifier.widthIn(max = width.dp)) {
                        Scaffold(
                            modifier = Modifier.fillMaxSize(),
                            bottomBar = { DiagnosticsCheckAllBar(isChecking.value, onCheckAll = { check++ }) },
                        ) { innerPadding ->
                            Column(
                                Modifier.fillMaxSize().padding(innerPadding).consumeWindowInsets(innerPadding)
                                    .verticalScroll(rememberScrollState())
                                    .padding(
                                        horizontal = RegstarUiTokens.geometry.lg,
                                        vertical = RegstarUiTokens.geometry.sectionGap,
                                    ),
                            ) {
                                DiagnosticsScreen(
                                    state = DiagnosticsScreenState(
                                        hasRunOnce = true, isChecking = isChecking.value, results = listOf(error),
                                        runtimeRoute = RuntimeRouteUiModel(),
                                    ),
                                    onCheckDirect = { checksRun += R.string.diagnostics_check_direct },
                                    onCheckWorker = { checksRun += R.string.diagnostics_check_worker },
                                    onCheckCloudflare = { checksRun += R.string.diagnostics_check_cloudflare },
                                    onCheckNetwork = { checksRun += R.string.diagnostics_check_network },
                                    onCheckTelegram = { checksRun += R.string.diagnostics_check_telegram },
                                    onCopyReport = { copies++ }, onShareReport = { shares++ },
                                )
                            }
                        }
                    }
                }
            }
        }
        fun node(res: Int) = compose.onNodeWithText(ctx.getString(res))
        val rootAction = node(R.string.diagnostics_check_all)
        rootAction.assertIsDisplayed().assertHeightIsAtLeast(48.dp).performClick()
        val footerBounds = rootAction.getUnclippedBoundsInRoot()
        val dnsResult = node(R.string.diagnostics_error_dns).assertIsDisplayed()
        val checks = node(R.string.audit_diagnostics_individual_checks)
        assertTrue(dnsResult.getUnclippedBoundsInRoot().bottom < footerBounds.top)
        assertTrue(dnsResult.getUnclippedBoundsInRoot().bottom <= checks.getUnclippedBoundsInRoot().top)
        node(R.string.metrics_no_active_route).performScrollTo().assertIsDisplayed()
        node(R.string.diagnostics_check_direct).assertDoesNotExist()
        checks.performScrollTo().performClick()
        val actions = listOf(
            R.string.diagnostics_check_direct,
            R.string.diagnostics_check_worker,
            R.string.diagnostics_check_cloudflare,
            R.string.diagnostics_check_network,
            R.string.diagnostics_check_telegram,
        )
        val fullWidth = rootAction.getUnclippedBoundsInRoot()
        val bounds = actions.map { node(it).assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot() }
        bounds.forEach { action ->
            assertEquals(fullWidth.left, action.left)
            assertEquals(fullWidth.right, action.right)
            assertEquals(bounds.first().bottom - bounds.first().top, action.bottom - action.top)
        }
        bounds.zipWithNext().forEach { (first, next) -> assertTrue(first.bottom < next.top) }
        actions.forEach { label ->
            val action = node(label).performScrollTo().assertIsDisplayed()
            assertTrue(action.getUnclippedBoundsInRoot().bottom < footerBounds.top)
            assertEquals(footerBounds, rootAction.assertIsDisplayed().getUnclippedBoundsInRoot())
            action.performClick()
        }
        compose.runOnIdle { assertEquals(actions, checksRun); isChecking.value = true }
        rootAction.assertIsDisplayed().assertIsNotEnabled()
        actions.forEach { node(it).assertIsNotEnabled() }
        compose.runOnIdle { isChecking.value = false }
        checks.performScrollTo().performClick()
        node(R.string.diagnostic_report_copy).assertDoesNotExist()
        node(R.string.diagnostic_report_title).performScrollTo().performClick()
        node(R.string.diagnostic_report_copy).performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        node(R.string.diagnostic_report_share).performScrollTo().performClick()
        node(R.string.diagnostics_runtime_title).assertDoesNotExist()
        node(R.string.diag6_technical).performScrollTo().performClick()
        val end = node(R.string.diagnostics_runtime_title).performScrollTo().assertIsDisplayed()
        assertTrue(end.getUnclippedBoundsInRoot().bottom < footerBounds.top)
        assertEquals(footerBounds, rootAction.assertIsDisplayed().getUnclippedBoundsInRoot())
        compose.runOnIdle { assertEquals(1, check); assertEquals(1, copies); assertEquals(1, shares) }
    }
}
