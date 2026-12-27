package com.amurcanov.tgwsproxy

import androidx.annotation.StringRes

/** One hierarchy for both the toolbar and the system Back gesture. */
internal fun CloudflareSettingsPage.parentPage(): CloudflareSettingsPage? = when (this) {
    CloudflareSettingsPage.OVERVIEW -> null
    CloudflareSettingsPage.WORKER_POOL,
    CloudflareSettingsPage.PROXY_DOMAINS,
    CloudflareSettingsPage.AWG_WARP_PROFILES,
    CloudflareSettingsPage.CUSTOM_SOCKS5 -> CloudflareSettingsPage.OVERVIEW
    CloudflareSettingsPage.DOMAIN_LIST -> CloudflareSettingsPage.PROXY_DOMAINS
    CloudflareSettingsPage.AWG_WARP_CREATE,
    CloudflareSettingsPage.AWG_WARP_PROFILE_DETAILS -> CloudflareSettingsPage.AWG_WARP_PROFILES
}

@StringRes
internal fun CloudflareSettingsPage.toolbarTitleRes(): Int = when (this) {
    CloudflareSettingsPage.OVERVIEW -> R.string.settings_section_cloudflare_title
    CloudflareSettingsPage.WORKER_POOL -> R.string.cf_worker_pool_title
    CloudflareSettingsPage.PROXY_DOMAINS -> R.string.cf_proxy_domains_title
    CloudflareSettingsPage.DOMAIN_LIST -> R.string.cf_domain_list_title
    CloudflareSettingsPage.AWG_WARP_PROFILES -> R.string.awg_warp_profiles_title
    CloudflareSettingsPage.AWG_WARP_CREATE -> R.string.awg_warp_create_profile
    CloudflareSettingsPage.AWG_WARP_PROFILE_DETAILS -> R.string.audit_warp_profile_details
    CloudflareSettingsPage.CUSTOM_SOCKS5 -> R.string.custom_socks5_title
}

@StringRes
internal fun SettingsPage.toolbarTitleRes(
    routesPage: RoutesSettingsPage = RoutesSettingsPage.OVERVIEW,
    cloudflarePage: CloudflareSettingsPage = CloudflareSettingsPage.OVERVIEW,
): Int = when (this) {
    SettingsPage.HOME -> R.string.screen_settings_title
    SettingsPage.CONNECTION -> R.string.settings_section_connection_title
    SettingsPage.ROUTES -> when (routesPage) {
        RoutesSettingsPage.OVERVIEW -> R.string.settings_section_routes_title
        RoutesSettingsPage.WIFI -> R.string.routes_wifi_profile_title
        RoutesSettingsPage.MOBILE -> R.string.routes_mobile_profile_title
        RoutesSettingsPage.ADVANCED -> R.string.routes_overview_advanced_title
    }
    SettingsPage.CLOUDFLARE -> cloudflarePage.toolbarTitleRes()
    SettingsPage.DIAGNOSTICS_LOGS -> R.string.settings_section_diagnostics_logs_title
    SettingsPage.APP -> R.string.settings_section_app_title
}

@StringRes
internal fun settingsActiveRouteLabelRes(serviceRunning: Boolean, runtime: ProxyRuntimeMetrics): Int {
    if (!serviceRunning || !runtime.running || runtime.activeConnections <= 0) {
        return R.string.metrics_no_active_route
    }
    val actual = runtime.routeRuntime.activeRoute.ifBlank { runtime.activeRouteKind }
    return if (actual.isBlank() || actual.equals("none", ignoreCase = true)) {
        R.string.metrics_no_active_route
    } else {
        RouteDisplayNames.routeLabelRes(actual)
    }
}

@StringRes
internal fun settingsFrontendLabelRes(frontend: LocalProxyFrontendType): Int = when (frontend) {
    LocalProxyFrontendType.SOCKS5 -> R.string.proxy_frontend_socks5_title
    LocalProxyFrontendType.MTPROTO_EXPERIMENTAL -> R.string.proxy_frontend_mtproto_title
}
