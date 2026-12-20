package com.amurcanov.tgwsproxy

import androidx.annotation.StringRes

/** Reports observed proxy connections without claiming that Telegram itself is online. */
@StringRes
internal fun overviewConnectionStatusLabel(isServiceRunning: Boolean, ui: ProxyUiMetrics): Int {
    if (!isServiceRunning || ui.serviceStatus == ProxyServiceStatus.ERROR) {
        return R.string.metrics_disconnected
    }
    if (ui.serviceStatus == ProxyServiceStatus.RECONNECTING) {
        return R.string.notification_status_reconnecting
    }
    val runtime = ui.runtime
    val observedRoute = runtime.routeRuntime.activeRoute.ifBlank { runtime.currentRouteKind }
    val hasObservedRoute = RouteDisplayNames.routeLabelRes(observedRoute.trim().lowercase()) !=
        R.string.route_display_unknown
    return if (
        ui.serviceStatus == ProxyServiceStatus.RUNNING &&
        runtime.running &&
        runtime.activeConnections > 0 &&
        hasObservedRoute
    ) {
        R.string.overview_connection_active
    } else {
        R.string.overview_connection_waiting
    }
}
