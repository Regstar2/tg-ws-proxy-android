package com.amurcanov.tgwsproxy.diagnostics

import com.amurcanov.tgwsproxy.routeprobe.RouteProbeErrorCode
import com.amurcanov.tgwsproxy.routeprobe.RouteProbeStatus
import com.amurcanov.tgwsproxy.routeprobe.RouteProbeTarget
import org.junit.Assert.*
import org.junit.Test

class DiagnosticsOverviewTest {
    private val worker = RouteProbeTarget.WORKER_WEBSOCKET
    private val direct = RouteProbeTarget.DIRECT_WEBSOCKET
    private val network = RouteProbeTarget.CURRENT_NETWORK

    @Test fun idleAndCompletedWithoutDataAreNotSuccess() {
        assertEquals(ProbeSummaryPhase.IDLE, DiagnosticsScreenState().probeOverview().phase)
        val state = DiagnosticsScreenState(hasRunOnce = true,
            results = listOf(RouteProbeUiMapper.placeholder(worker)))
        val overview = state.probeOverview()
        assertEquals(ProbeSummaryPhase.EMPTY, overview.phase)
        assertTrue(overview.rows.isEmpty())
        assertEquals(0, overview.passed)
    }

    @Test fun showFailuresFirstWithoutLosingUnknownMeasurementsOrSkippedRows() {
        val ok = RouteProbeUiModel(worker, RouteProbeStatus.OK, lastCheckedAtMs = 2)
        val unknown = RouteProbeUiModel(network, RouteProbeStatus.UNKNOWN, lastCheckedAtMs = 10)
        val failed = RouteProbeUiModel(direct, RouteProbeStatus.FAIL, errorCode = RouteProbeErrorCode.TCP_CONNECT_FAILED)
        val skipped = RouteProbeUiModel(RouteProbeTarget.IPV6_CONNECTIVITY, RouteProbeStatus.SKIPPED)
        val state = DiagnosticsScreenState(hasRunOnce = true, results = listOf(ok, unknown, failed, skipped,
            RouteProbeUiMapper.placeholder(RouteProbeTarget.IPV4_CONNECTIVITY)))
        val overview = state.probeOverview()
        assertEquals(listOf(failed, ok, unknown, skipped), overview.rows)
        assertEquals(1, overview.passed)
        assertEquals(ProbeSummaryPhase.RESULTS, overview.phase)
    }

    @Test fun partialEvidenceRemainsVisibleThroughErrorsAndWhileRunning() {
        val partial = RouteProbeUiModel(worker, RouteProbeStatus.PARTIAL)
        val state = DiagnosticsScreenState(results = listOf(partial), screenError = true)
        assertEquals(ProbeSummaryPhase.ERROR, state.probeOverview().phase)
        assertEquals(listOf(partial), state.probeOverview().rows)
        val running = state.copy(screenError = false, isChecking = true)
        assertEquals(ProbeSummaryPhase.RUNNING, running.probeOverview().phase)
        assertEquals(listOf(partial), running.probeOverview().rows)
    }

    @Test fun absentActiveRouteNeverInheritsSelectedRoute() {
        val front = FrontendDiagnosticsSnapshot(selectedBackend = "worker", actualBackend = "")
        val state = DiagnosticsScreenState(frontendDiagnostics = front)
        assertEquals(RouteEvidence("worker", ""), state.routeEvidence())
        assertNull(DiagnosticsScreenState().routeEvidence())
        assertEquals(RouteEvidence("cf", ""), state.copy(runtimeRoute =
            RuntimeRouteUiModel(selectedRoute = "cf", activeRoute = "")).routeEvidence())
    }
}
