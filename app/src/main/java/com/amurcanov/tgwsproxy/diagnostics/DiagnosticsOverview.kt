package com.amurcanov.tgwsproxy.diagnostics

import com.amurcanov.tgwsproxy.routeprobe.RouteProbeErrorCode
import com.amurcanov.tgwsproxy.routeprobe.RouteProbeStatus

internal enum class ProbeSummaryPhase { IDLE, RUNNING, RESULTS, EMPTY, ERROR }

internal data class ProbeOverview(val phase: ProbeSummaryPhase, val rows: List<RouteProbeUiModel>) {
    val passed get() = rows.count { it.status == RouteProbeStatus.OK }
}

// The repository fills unchecked targets with UNKNOWN placeholders. A measured UNKNOWN is still evidence.
internal fun DiagnosticsScreenState.probeOverview(): ProbeOverview {
    val measured = results.filter { row ->
        row.status != RouteProbeStatus.UNKNOWN || row.lastCheckedAtMs != null || row.latencyMs != null ||
            row.errorCode != RouteProbeErrorCode.NONE || row.steps.isNotEmpty() || row.shortDetails.isNotBlank()
    }.sortedBy { row ->
        when (row.status) {
            RouteProbeStatus.FAIL, RouteProbeStatus.TIMEOUT -> 0
            RouteProbeStatus.PARTIAL -> 1
            else -> 2
        }
    }
    return ProbeOverview(when {
        screenError -> ProbeSummaryPhase.ERROR
        isChecking -> ProbeSummaryPhase.RUNNING
        measured.isNotEmpty() -> ProbeSummaryPhase.RESULTS
        hasRunOnce -> ProbeSummaryPhase.EMPTY
        else -> ProbeSummaryPhase.IDLE
    }, measured)
}

internal data class RouteEvidence(val selected: String, val active: String)

internal fun DiagnosticsScreenState.routeEvidence(): RouteEvidence? =
    runtimeRoute?.let { RouteEvidence(it.selectedRoute, it.activeRoute) }
        ?: frontendDiagnostics?.let { RouteEvidence(it.selectedBackend, it.actualBackend) }
