package com.amurcanov.tgwsproxy

import org.junit.Assert.assertEquals
import org.junit.Test

class OverviewConnectionStatusTest {
    @Test fun stoppedOrFailedServiceDoesNotReusePreviousActiveRoute() {
        assertEquals(
            R.string.metrics_disconnected,
            overviewConnectionStatusLabel(false, observedConnection()),
        )
        assertEquals(
            R.string.metrics_disconnected,
            overviewConnectionStatusLabel(true, observedConnection().copy(serviceStatus = ProxyServiceStatus.ERROR)),
        )
    }

    @Test fun listenerAndConfiguredRouteAloneNeverClaimActiveConnection() {
        val ui = ProxyUiMetrics(
            serviceStatus = ProxyServiceStatus.RUNNING,
            configuredRouteKind = "direct_ws",
            runtime = ProxyRuntimeMetrics(
                running = true,
                routeRuntime = RouteRuntimeState(selectedRoute = "direct_ws", lastSuccessfulRoute = "cf_proxy_ws"),
            ),
        )
        assertEquals(R.string.overview_connection_waiting, overviewConnectionStatusLabel(true, ui))
        assertEquals(
            R.string.overview_connection_waiting,
            overviewConnectionStatusLabel(true, ui.copy(runtime = ui.runtime.copy(activeConnections = 1))),
        )
    }

    @Test fun activeConnectionRequiresBothLiveTrafficSessionAndObservedBackend() {
        val active = observedConnection()
        assertEquals(R.string.overview_connection_active, overviewConnectionStatusLabel(true, active))
        assertEquals(
            R.string.overview_connection_waiting,
            overviewConnectionStatusLabel(true, active.copy(runtime = active.runtime.copy(activeConnections = 0))),
        )
        assertEquals(
            R.string.overview_connection_waiting,
            overviewConnectionStatusLabel(true, active.copy(runtime = active.runtime.copy(running = false))),
        )
        val unknown = active.runtime.copy(
            activeRouteKind = "unknown",
            routeRuntime = RouteRuntimeState(),
        )
        assertEquals(
            R.string.overview_connection_waiting,
            overviewConnectionStatusLabel(true, active.copy(runtime = unknown)),
        )
    }

    @Test fun reconnectingIsDistinctEvenWithPreviousSample() {
        val ui = observedConnection().copy(serviceStatus = ProxyServiceStatus.RECONNECTING)
        assertEquals(R.string.notification_status_reconnecting, overviewConnectionStatusLabel(true, ui))
    }

    private fun observedConnection() = ProxyUiMetrics(
        serviceStatus = ProxyServiceStatus.RUNNING,
        runtime = ProxyRuntimeMetrics(
            running = true,
            activeRouteKind = "cf_proxy_ws",
            activeConnections = 1,
            routeRuntime = RouteRuntimeState(activeRoute = "cf_proxy_ws"),
        ),
    )
}
