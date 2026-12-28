package com.amurcanov.tgwsproxy

/** Built-in routes retain their wire IDs; each saved SOCKS5 endpoint adds one route. */
data class RouteKind private constructor(val prefValue: String) {
    val customProxyId: String? get() = prefValue.takeIf { it.startsWith(CUSTOM_PREFIX) }
        ?.removePrefix(CUSTOM_PREFIX)

    override fun toString(): String = prefValue

    companion object {
        private const val CUSTOM_PREFIX = "socks5_"
        val DIRECT_WS = RouteKind("direct_ws")
        val WORKER_WS = RouteKind("worker_ws")
        val CF_PROXY_WS = RouteKind("cf_proxy_ws")
        val AWG_WARP = RouteKind("awg_warp")
        val TCP_FALLBACK = RouteKind("tcp_fallback")
        val entries = listOf(DIRECT_WS, WORKER_WS, CF_PROXY_WS, AWG_WARP, TCP_FALLBACK)

        fun customSocks5(id: String): RouteKind? =
            id.takeIf(CustomSocks5Validation::validId)?.let { RouteKind(CUSTOM_PREFIX + it) }

        fun fromPref(value: String?): RouteKind? {
            val normalized = value?.trim()?.lowercase(java.util.Locale.ROOT).orEmpty()
            return entries.firstOrNull { it.prefValue == normalized }
                ?: normalized.takeIf { it.startsWith(CUSTOM_PREFIX) }
                    ?.removePrefix(CUSTOM_PREFIX)?.let(::customSocks5)
        }
    }
}

/**
 * Active routes are the native fallback chain. displayOrder is the stable visual
 * order of all routes, including disabled entries. Legacy fields remain readable.
 */
data class NetworkRoutePolicy(
    val networkType: NetworkProfileType,
    val enabledRoutes: Set<RouteKind>,
    val preferredRoute: RouteKind?,
    val autoStrategy: AutoStrategy,
    val allowFallback: Boolean,
    val activeRoutes: List<RouteKind> = emptyList(),
    val inactiveRoutes: List<RouteKind> = emptyList(),
    val displayOrder: List<RouteKind> = emptyList(),
)

object DefaultNetworkRoutePolicies {
    fun forType(type: NetworkProfileType): NetworkRoutePolicy {
        // Direct WS and TCP are opt-in, not silent fallback routes.
        val active = listOf(RouteKind.CF_PROXY_WS)
        return NetworkRoutePolicy(
            networkType = type,
            enabledRoutes = active.toSet(),
            preferredRoute = active.first(),
            autoStrategy = AutoStrategy.CF_PREFERRED,
            allowFallback = active.size > 1,
            activeRoutes = active,
            inactiveRoutes = NetworkRoutePolicyEditor.routeOrder.filterNot { it in active },
            displayOrder = NetworkRoutePolicyEditor.routeOrder,
        )
    }
}
