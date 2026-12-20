package com.amurcanov.tgwsproxy

import com.amurcanov.tgwsproxy.diagnostics.DiagnosticSupportStatus
import com.amurcanov.tgwsproxy.diagnostics.RegstarDiagnosticLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RegstarAuditPresentationTest {
    @Test fun domainListBackGoesThroughItsParent() {
        assertEquals(CloudflareSettingsPage.PROXY_DOMAINS, CloudflareSettingsPage.DOMAIN_LIST.parentPage())
        assertEquals(CloudflareSettingsPage.OVERVIEW, CloudflareSettingsPage.PROXY_DOMAINS.parentPage())
    }

    @Test fun warpSubpagesGoBackToProfilesBeforeOverview() {
        assertEquals(CloudflareSettingsPage.AWG_WARP_PROFILES, CloudflareSettingsPage.AWG_WARP_CREATE.parentPage())
        assertEquals(CloudflareSettingsPage.AWG_WARP_PROFILES, CloudflareSettingsPage.AWG_WARP_PROFILE_DETAILS.parentPage())
        assertEquals(CloudflareSettingsPage.OVERVIEW, CloudflareSettingsPage.AWG_WARP_PROFILES.parentPage())
    }

    @Test fun workerBackGoesToOverviewAndOverviewLeavesCloudflare() {
        assertEquals(CloudflareSettingsPage.OVERVIEW, CloudflareSettingsPage.WORKER_POOL.parentPage())
        assertNull(CloudflareSettingsPage.OVERVIEW.parentPage())
    }

    @Test fun everySettingsDestinationUsesItsOwnToolbarTitle() {
        assertEquals(R.string.screen_settings_title, SettingsPage.HOME.toolbarTitleRes())
        assertEquals(R.string.settings_section_connection_title, SettingsPage.CONNECTION.toolbarTitleRes())
        assertEquals(R.string.settings_section_routes_title, SettingsPage.ROUTES.toolbarTitleRes())
        assertEquals(R.string.routes_wifi_profile_title, SettingsPage.ROUTES.toolbarTitleRes(routesPage = RoutesSettingsPage.WIFI))
        assertEquals(R.string.routes_mobile_profile_title, SettingsPage.ROUTES.toolbarTitleRes(routesPage = RoutesSettingsPage.MOBILE))
        assertEquals(R.string.routes_overview_advanced_title, SettingsPage.ROUTES.toolbarTitleRes(routesPage = RoutesSettingsPage.ADVANCED))
        assertEquals(R.string.settings_section_diagnostics_logs_title, SettingsPage.DIAGNOSTICS_LOGS.toolbarTitleRes())
        assertEquals(R.string.settings_section_app_title, SettingsPage.APP.toolbarTitleRes())
        assertEquals(R.string.settings_section_cloudflare_title, SettingsPage.CLOUDFLARE.toolbarTitleRes())
        assertEquals(R.string.cf_worker_pool_title, SettingsPage.CLOUDFLARE.toolbarTitleRes(cloudflarePage = CloudflareSettingsPage.WORKER_POOL))
        assertEquals(R.string.cf_proxy_domains_title, SettingsPage.CLOUDFLARE.toolbarTitleRes(cloudflarePage = CloudflareSettingsPage.PROXY_DOMAINS))
        assertEquals(R.string.cf_domain_list_title, SettingsPage.CLOUDFLARE.toolbarTitleRes(cloudflarePage = CloudflareSettingsPage.DOMAIN_LIST))
        assertEquals(R.string.awg_warp_profiles_title, SettingsPage.CLOUDFLARE.toolbarTitleRes(cloudflarePage = CloudflareSettingsPage.AWG_WARP_PROFILES))
        assertEquals(R.string.awg_warp_create_profile, SettingsPage.CLOUDFLARE.toolbarTitleRes(cloudflarePage = CloudflareSettingsPage.AWG_WARP_CREATE))
        assertEquals(R.string.audit_warp_profile_details, SettingsPage.CLOUDFLARE.toolbarTitleRes(cloudflarePage = CloudflareSettingsPage.AWG_WARP_PROFILE_DETAILS))
    }

    @Test fun stoppedOrIdleSettingsNeverTreatsAStaleRouteAsActive() {
        val sample = ProxyRuntimeMetrics(
            mode = "mtproto", running = true,
            activeRouteKind = "cf_proxy_ws", activeConnections = 1,
        )
        assertEquals(R.string.metrics_no_active_route, settingsActiveRouteLabelRes(false, sample))
        assertEquals(R.string.metrics_no_active_route, settingsActiveRouteLabelRes(true, sample.copy(running = false)))
        assertEquals(R.string.metrics_no_active_route, settingsActiveRouteLabelRes(true, sample.copy(activeConnections = 0)))
    }

    @Test fun settingsUsesActualRouteNotConfiguredOrSelectedRoute() {
        val live = ProxyRuntimeMetrics(
            mode = "mtproto", running = true, activeConnections = 2,
            activeRouteKind = "awg_warp",
            routeRuntime = RouteRuntimeState(configuredMode = "mtproto", selectedRoute = "direct_tcp", activeRoute = "awg_warp"),
        )
        assertEquals(R.string.route_policy_awg_warp, settingsActiveRouteLabelRes(true, live))
        assertEquals(
            R.string.metrics_no_active_route,
            settingsActiveRouteLabelRes(true, live.copy(activeRouteKind = "", routeRuntime = live.routeRuntime.copy(activeRoute = ""))),
        )
        assertEquals(R.string.proxy_frontend_mtproto_title, settingsFrontendLabelRes(LocalProxyFrontendType.MTPROTO_EXPERIMENTAL))
        assertEquals(R.string.proxy_frontend_socks5_title, settingsFrontendLabelRes(LocalProxyFrontendType.SOCKS5))
    }

    @Test fun diagnosticLabelsDistinguishUnsupportedUnavailableUnknownAndNoError() {
        assertEquals(R.string.audit_diagnostics_unsupported, RegstarDiagnosticLabels.outbound("OUTBOUND_UNSUPPORTED"))
        assertEquals(R.string.audit_diagnostics_unavailable, RegstarDiagnosticLabels.outbound("UNAVAILABLE"))
        assertEquals(R.string.diagnostics_value_unknown, RegstarDiagnosticLabels.outbound("FUTURE_STATUS"))
        assertEquals(R.string.audit_diagnostics_no_error, RegstarDiagnosticLabels.lastError("NONE"))
        assertEquals(R.string.audit_diagnostics_unknown_error, RegstarDiagnosticLabels.lastError("FUTURE_ERROR_42"))
        assertEquals(R.string.diagnostics_value_unknown, RegstarDiagnosticLabels.lastError(""))
        assertEquals(R.string.audit_diagnostics_unsupported, RegstarDiagnosticLabels.support(DiagnosticSupportStatus.UNSUPPORTED))
        assertEquals(R.string.audit_diagnostics_supported, RegstarDiagnosticLabels.support(DiagnosticSupportStatus.READY))
    }
}
