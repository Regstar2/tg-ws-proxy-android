package com.amurcanov.tgwsproxy

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Traffic and runtime changes that matter for polling; housekeeping counters are not traffic. */
internal data class ProxyMetricsActivity(
    val running: Boolean,
    val mode: String,
    val route: String,
    val transport: String,
    val generation: Long,
    val activeConnections: Long,
    val totalConnections: Long,
    val bytesUp: Long,
    val bytesDown: Long,
    val lastError: String,
)

internal enum class MetricsPollInterval(val delayMs: Long) {
    ACTIVE(750L),
    IDLE(3_000L);

    suspend fun awaitSample(demand: StateFlow<Boolean>) {
        when (this) {
            ACTIVE -> delay(delayMs)
            IDLE -> withTimeoutOrNull(delayMs) { demand.first { it } }
        }
    }
}

/** Per-loop state: active sampling until several equivalent observations prove quiet. */
internal class ProxyMetricsPolling {
    private var lastActivity: ProxyMetricsActivity? = null
    private var quietSamples = 0

    fun observe(sample: ProxyMetricsActivity) {
        quietSamples = if (sample == lastActivity) minOf(quietSamples + 1, QUIET_SAMPLES_FOR_IDLE) else 0
        lastActivity = sample
    }

    fun interval(hasImmediateDemand: Boolean): MetricsPollInterval =
        if (hasImmediateDemand || quietSamples < QUIET_SAMPLES_FOR_IDLE) {
            MetricsPollInterval.ACTIVE
        } else {
            MetricsPollInterval.IDLE
        }

    private companion object {
        const val QUIET_SAMPLES_FOR_IDLE = 3
    }
}

// The legacy burst signal is per short sample, not the sum of an idle interval or a suspend.
internal fun isMetricsTransferBurst(bytes: Long, elapsedMs: Long): Boolean =
    bytes >= 10L * 1024L * 1024L && elapsedMs in 1L..1_000L
