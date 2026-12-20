package com.amurcanov.tgwsproxy

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyMetricsPollingTest {
    private val baseline = ProxyMetricsActivity(
        running = true,
        mode = "fixture",
        route = "first",
        transport = "fixture",
        generation = 1,
        activeConnections = 1,
        totalConnections = 1,
        bytesUp = 100,
        bytesDown = 200,
        lastError = "",
    )

    @Test fun onlyQuietUnobservedSamplesBackOffAndUiRemainsFast() {
        val pacing = ProxyMetricsPolling()
        assertEquals(MetricsPollInterval.ACTIVE, pacing.interval(hasImmediateDemand = false))
        pacing.observe(baseline)
        repeat(2) { pacing.observe(baseline) }
        assertEquals(MetricsPollInterval.ACTIVE, pacing.interval(hasImmediateDemand = false))
        pacing.observe(baseline)
        assertEquals(MetricsPollInterval.IDLE, pacing.interval(hasImmediateDemand = false))
        repeat(5) { pacing.observe(baseline) }
        assertEquals(3_000L, pacing.interval(hasImmediateDemand = false).delayMs)
        assertEquals(750L, pacing.interval(hasImmediateDemand = true).delayMs)
    }

    @Test fun bytesConnectionsOrRuntimeTransitionsRestoreActiveSampling() {
        val changes = listOf(
            baseline.copy(bytesUp = 101),
            baseline.copy(bytesDown = 201),
            baseline.copy(activeConnections = 0),
            baseline.copy(totalConnections = 2),
            baseline.copy(route = "second"),
            baseline.copy(transport = "second"),
            baseline.copy(generation = 2),
            baseline.copy(running = false),
            baseline.copy(mode = "second"),
            baseline.copy(lastError = "fixture error"),
        )
        for (next in changes) {
            val pacing = ProxyMetricsPolling()
            repeat(4) { pacing.observe(baseline) }
            assertEquals(MetricsPollInterval.IDLE, pacing.interval(hasImmediateDemand = false))
            pacing.observe(next)
            assertEquals(MetricsPollInterval.ACTIVE, pacing.interval(hasImmediateDemand = false))
        }
    }

    @Test fun wakeFromIdleWaitWhenDisplayOrUiDemandArrives() = runBlocking {
        val demand = MutableStateFlow(false)
        val pending = async(start = CoroutineStart.UNDISPATCHED) { MetricsPollInterval.IDLE.awaitSample(demand) }
        assertFalse(pending.isCompleted)
        demand.value = true
        withTimeout(1_000L) { pending.await() }
    }

    @Test fun stoppingCancelsAnIdleWaitWithoutPolling() = runBlocking {
        val demand = MutableStateFlow(false)
        var sampled = false
        val pending = async(start = CoroutineStart.UNDISPATCHED) {
            MetricsPollInterval.IDLE.awaitSample(demand)
            sampled = true
        }
        pending.cancelAndJoin()
        demand.value = true
        assertFalse(sampled)
    }

    @Test fun aggregatedBackgroundOrSuspendedTrafficIsNotLoggedAsOneBurst() {
        val bytes = 10L * 1024L * 1024L
        assertTrue(isMetricsTransferBurst(bytes, 750))
        assertTrue(isMetricsTransferBurst(bytes, 1_000))
        assertFalse(isMetricsTransferBurst(bytes - 1, 750))
        assertFalse(isMetricsTransferBurst(bytes * 2, 3_000))
        assertFalse(isMetricsTransferBurst(bytes * 2, 60_000))
        assertFalse(isMetricsTransferBurst(bytes * 2, 0))
    }
}
