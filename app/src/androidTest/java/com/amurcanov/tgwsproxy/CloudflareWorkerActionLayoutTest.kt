package com.amurcanov.tgwsproxy

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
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
import com.amurcanov.tgwsproxy.ui.theme.RegstarUiTheme
import com.amurcanov.tgwsproxy.worker.WorkerPoolContentState
import com.amurcanov.tgwsproxy.worker.WorkerPoolSettingsScreen
import com.amurcanov.tgwsproxy.worker.WorkerPoolSummaryUiModel
import com.amurcanov.tgwsproxy.worker.WorkerPoolUiState
import com.amurcanov.tgwsproxy.worker.WorkerRuntimeUiModel
import com.amurcanov.tgwsproxy.worker.WorkerSelectionStrategy
import com.amurcanov.tgwsproxy.worker.WorkerStrategyUiModel
import com.amurcanov.tgwsproxy.worker.WorkerTransport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CloudflareWorkerActionLayoutTest {
    private val compose = createComposeRule()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)

    private fun action(id: Int) = compose.onNodeWithText(
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id),
    )

    @Test fun overviewActionsHaveMatchingBoundsAndKeepCallbacks() {
        val clicks = mutableListOf<String>()
        compose.setContent {
            RegstarUiTheme(dark = true) {
                Column(Modifier.width(358.dp).height(480.dp).verticalScroll(rememberScrollState())) {
                    CloudflareOverviewContent(
                        domainsSummary = "12 / 16", workerSummary = "Pool: 3", warpSummary = "Profiles: 2",
                        canCheck = true, onOpenProxyDomains = {}, onOpenWorkerPool = {}, onOpenAwgWarp = {},
                        onTestCfDomains = { clicks += "check" }, onOpenWorkerHelp = { clicks += "guide" },
                    )
                }
            }
        }
        checkPair(R.string.cf_domains_test, R.string.cf_worker_help_link, stacked = false)
        action(R.string.cf_domains_test).performScrollTo().performClick()
        action(R.string.cf_worker_help_link).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("check", "guide"), clicks) }
    }

    @Test fun workerDiagnosticsUsesCardWidthAndSecondaryActionsStackAtLargeType() {
        val clicks = mutableListOf<String>()
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                RegstarUiTheme(dark = false) {
                    Column(Modifier.width(288.dp).height(480.dp).verticalScroll(rememberScrollState())) {
                        WorkerPoolSettingsScreen(
                            uiState = workerState(), legacyWorkerDomainText = "", legacyWorkerEnabled = false,
                            legacyWorkerTransport = WorkerTransport.CHUNK_RELAY, legacyWorkerNormalizeHint = null,
                            onPoolEnabledChange = {}, onSelectionStrategyChange = {}, onSelectWorker = {},
                            onAddWorker = { _, _, _, _, _ -> null }, onUpdateWorker = { null },
                            onDeleteWorker = {}, onSetWorkerEnabled = { _, _ -> }, onCheckWorker = {},
                            onCheckAllWorkers = {}, onOpenDiagnostics = { clicks += "diagnostics" },
                            onLegacyWorkerDomainChange = {}, onLegacyWorkerDomainBlur = {},
                            onLegacyWorkerEnabledChange = {}, onLegacyWorkerTransportChange = {},
                            onTestLegacyWorker = { clicks += "check" }, onOpenWorkerHelp = { clicks += "guide" },
                        )
                    }
                }
            }
        }
        val diagnostics = action(R.string.worker_pool_open_diagnostics).performScrollTo()
            .assertHasClickAction().assertHeightIsAtLeast(48.dp)
        val diagnosticBounds = diagnostics.getUnclippedBoundsInRoot()
        assertTrue("Diagnostics must span the status card content", diagnosticBounds.right - diagnosticBounds.left >= 260.dp)
        diagnostics.performClick()
        checkPair(R.string.cf_worker_test, R.string.cf_worker_help_link, stacked = true)
        action(R.string.cf_worker_test).performScrollTo().assertIsNotEnabled()
        action(R.string.cf_worker_help_link).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("diagnostics", "guide"), clicks) }
    }

    private fun checkPair(first: Int, second: Int, stacked: Boolean) {
        val a = action(first).getUnclippedBoundsInRoot()
        val b = action(second).getUnclippedBoundsInRoot()
        val aHeight = a.bottom - a.top
        val bHeight = b.bottom - b.top
        assertTrue(aHeight >= 48.dp && bHeight >= 48.dp)
        assertEquals((a.right - a.left).value, (b.right - b.left).value, 1f)
        assertEquals(aHeight.value, bHeight.value, 1f)
        if (stacked) {
            assertEquals(a.left.value, b.left.value, 1f)
            assertTrue(b.top >= a.bottom)
        } else if (a.top == b.top) {
            // Some localizations deliberately reflow instead of squeezing the text.
            assertTrue(a.right <= b.left || b.right <= a.left)
        } else {
            assertEquals(a.left.value, b.left.value, 1f)
            assertTrue(b.top >= a.bottom)
        }
    }

    private fun workerState() = WorkerPoolUiState(
        poolEnabled = false,
        contentState = WorkerPoolContentState.EMPTY,
        summary = WorkerPoolSummaryUiModel(
            0, 0, 0, 0, 0, 0, 0, 0, 0, "", "", "", "", null, null,
        ),
        strategy = WorkerStrategyUiModel(WorkerSelectionStrategy.FAILOVER, 0, 0),
        runtime = WorkerRuntimeUiModel("", "", "", "", "", "", "", "", 0, false),
        workers = emptyList(),
        configWarning = null,
        isProxyRunning = false,
        isDiagRunning = true,
        maskDomains = true,
        checkingWorkerIds = emptySet(),
        isCheckingAllWorkers = false,
    )
}
