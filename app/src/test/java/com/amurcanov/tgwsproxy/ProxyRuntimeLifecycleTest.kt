package com.amurcanov.tgwsproxy

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class ProxyRuntimeLifecycleTest {
    @After fun reset() = ProxyRuntimeState.reset()

    @Test
    fun metricFromOldListenerCannotMarkAStoppedOrRestartingFrontendAsReady() {
        val observation = ProxyRuntimeMetrics(running = true, bytesUp = 42)
        for (status in ProxyServiceStatus.values()) {
            ProxyRuntimeState.reset()
            ProxyRuntimeState.update { it.copy(serviceStatus = status) }
            ProxyRuntimeState.recordSample(observation, 10.0, 5.0)
            val ui = ProxyRuntimeState.uiMetrics.value
            assertEquals(status, ui.serviceStatus)
            assertEquals(if (status == ProxyServiceStatus.RUNNING) 42L else 0L, ui.runtime.bytesUp)
        }
    }

    @Test
    fun reconnectCompletionCannotBeLostToConcurrentUiWrite() {
        ProxyRuntimeState.update { it.copy(serviceStatus = ProxyServiceStatus.RECONNECTING) }
        var injected = false
        // Deterministically interleave a lifecycle write between the observer's
        // read and commit. A plain value = block(value) restores RECONNECTING.
        ProxyRuntimeState.update { captured ->
            if (!injected) {
                injected = true
                ProxyRuntimeState.update { it.copy(serviceStatus = ProxyServiceStatus.RUNNING) }
            }
            captured.copy(downloadBps = 123.0)
        }
        val ui = ProxyRuntimeState.uiMetrics.value
        assertEquals(ProxyServiceStatus.RUNNING, ui.serviceStatus)
        assertEquals(123.0, ui.downloadBps, 0.0)
        assertEquals(ProxyTileClickAction.STOP,
            ProxyTileStateMapper.resolve(ui.serviceStatus, running = true).clickAction)
    }
}
