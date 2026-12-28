package com.amurcanov.tgwsproxy

import android.content.SharedPreferences

/** V2 stores a stable visual order and enabled chain; old snapshots remain readable. */
class NetworkRoutePolicyRepository(private val prefs: SharedPreferences) {
    private val customProxies = CustomSocks5ProxyRepository(prefs)

    fun load(type: NetworkProfileType): NetworkRoutePolicy = visiblePolicy(loadStored(type))

    private fun loadStored(type: NetworkProfileType): NetworkRoutePolicy {
        val v2 = prefs.getString(keyFor(type, true), null)
        if (!v2.isNullOrBlank()) return parseV2(type, v2)
        return parseV1(type, prefs.getString(keyFor(type, false), null))
    }

    fun hasSavedPolicy(type: NetworkProfileType): Boolean {
        return prefs.contains(keyFor(type, true)) || prefs.contains(keyFor(type, false))
    }

    fun visiblePolicy(
        policy: NetworkRoutePolicy,
        records: List<CustomSocks5Proxy> = customProxies.load(),
    ): NetworkRoutePolicy {
        val normalized = NetworkRoutePolicyEditor.normalize(policy)
        val visible = records.filter { it.visible }.map { it.route }
        val allowed = NetworkRoutePolicyEditor.routeOrder + visible
        val order = (normalized.displayOrder.filter { it in allowed } + allowed).distinct()
        val active = normalized.activeRoutes.filter { it in allowed }
        // Corrupt/outdated preferences must remain usable; normal user changes
        // are rejected before they remove the last visible active route.
        val selected = active.ifEmpty { DefaultNetworkRoutePolicies.forType(policy.networkType).activeRoutes }
        return NetworkRoutePolicyEditor.normalize(normalized.copy(
            activeRoutes = selected,
            enabledRoutes = selected.toSet(),
            displayOrder = order,
        ))
    }

    /** Hide changes eligibility, not the saved order/enablement; deleting removes only that record. */
    fun replaceCustomProxies(
        records: List<CustomSocks5Proxy>,
        workerConfigured: Boolean = true,
        awgConfigured: Boolean = true,
    ): CustomSocks5Error? {
        CustomSocks5Validation.validateList(records)?.let { return it }
        val allowed = records.filter { it.visible }.map { it.route }.toSet()
        if (NetworkProfileType.entries.any { type ->
                val active = load(type).activeRoutes
                val remaining = active.filter { it.customProxyId == null || it in allowed }
                remaining.size < active.size && remaining.none {
                    when (it) {
                        RouteKind.WORKER_WS -> workerConfigured
                        RouteKind.AWG_WARP -> awgConfigured
                        else -> true
                    }
                }
            }) return CustomSocks5Error.LAST_ACTIVE_ROUTE
        return if (customProxies.save(records)) null else CustomSocks5Error.STORAGE
    }

    fun save(policy: NetworkRoutePolicy) {
        val records = customProxies.load()
        val visible = visiblePolicy(policy, records)
        val hidden = records.filterNot { it.visible }.map { it.route }.toSet()
        val stored = loadStored(policy.networkType)
        val slots = visible.displayOrder.iterator()
        val combined = stored.displayOrder.mapNotNull { route ->
            if (route in hidden) route else if (slots.hasNext()) slots.next() else null
        }.toMutableList()
        while (slots.hasNext()) combined += slots.next()
        val enabled = visible.activeRoutes.toSet() + stored.activeRoutes.filter { it in hidden }
        val normalized = NetworkRoutePolicyEditor.normalize(visible.copy(
            displayOrder = combined.distinct(),
            activeRoutes = combined.filter { it in enabled }.distinct(),
        ))
        val active = normalized.activeRoutes.joinToString("|") { it.prefValue }
        val inactive = normalized.inactiveRoutes.joinToString("|") { it.prefValue }
        val order = normalized.displayOrder.joinToString("|") { it.prefValue }
        prefs.edit().putString(keyFor(normalized.networkType, true),
            "active=$active;inactive=$inactive;order=$order;strategy=${normalized.autoStrategy.prefValue}").apply()
    }

    fun reset(type: NetworkProfileType) {
        // An explicit default v2 snapshot is necessary: removing both keys would
        // reactivate a previously saved legacy global connection_mode in the resolver.
        val defaults = DefaultNetworkRoutePolicies.forType(type)
        val active = defaults.activeRoutes.joinToString("|") { it.prefValue }
        val inactive = defaults.inactiveRoutes.joinToString("|") { it.prefValue }
        val order = defaults.displayOrder.joinToString("|") { it.prefValue }
        prefs.edit()
            .remove(keyFor(type, false))
            .putString(keyFor(type, true),
                "active=$active;inactive=$inactive;order=$order;strategy=${defaults.autoStrategy.prefValue}")
            .apply()
    }

    fun resetAll() {
        val edit = prefs.edit()
        NetworkProfileType.entries.forEach {
            edit.remove(keyFor(it, true)).remove(keyFor(it, false))
        }
        edit.apply()
    }

    fun loadAll(): Map<NetworkProfileType, NetworkRoutePolicy> =
        NetworkProfileType.entries.associateWith { load(it) }

    private fun parseV2(type: NetworkProfileType, raw: String): NetworkRoutePolicy {
        val fields = parseFields(raw)
        if (!fields.containsKey("active")) return DefaultNetworkRoutePolicies.forType(type)
        val active = parseRoutes(fields["active"])
        if (active.isEmpty()) return DefaultNetworkRoutePolicies.forType(type)
        val inactive = parseRoutes(fields["inactive"]).filterNot { it in active }
        val strategy = fields["strategy"]?.let(AutoStrategy::fromPref)
            ?: DefaultNetworkRoutePolicies.forType(type).autoStrategy
        return NetworkRoutePolicyEditor.normalize(
            DefaultNetworkRoutePolicies.forType(type).copy(
                autoStrategy = strategy,
                activeRoutes = active,
                inactiveRoutes = inactive,
                displayOrder = parseRoutes(fields["order"]),
            ),
        )
    }

    private fun parseV1(type: NetworkProfileType, raw: String?): NetworkRoutePolicy {
        if (raw.isNullOrBlank()) return DefaultNetworkRoutePolicies.forType(type)
        val fields = parseFields(raw)
        val routes = parseRoutes(fields["routes"]).toSet()
        if (routes.isEmpty()) return DefaultNetworkRoutePolicies.forType(type)
        val defaults = DefaultNetworkRoutePolicies.forType(type)
        val first = RouteKind.fromPref(fields["preferred"])?.takeIf { it in routes }
            ?: parseRoutes(fields["routes"]).first()
        val fallback = when (fields["fallback"]?.trim()?.lowercase()) {
            "0", "false", "no" -> false
            "1", "true", "yes" -> true
            else -> defaults.allowFallback
        }
        val strategy = AutoStrategy.fromPref(fields["strategy"])
        return NetworkRoutePolicyEditor.normalize(
            defaults.copy(
                enabledRoutes = routes,
                preferredRoute = first,
                allowFallback = fallback,
                autoStrategy = strategy,
                activeRoutes = emptyList(),
                inactiveRoutes = emptyList(),
                // v1 has no persisted visual slots: derive them from the
                // legacy preferred route before filling in disabled items.
                displayOrder = emptyList(),
            ),
        )
    }

    private fun parseFields(raw: String): Map<String, String> =
        raw.split(';').mapNotNull { field ->
            val separator = field.indexOf('=')
            if (separator <= 0) null else
                field.substring(0, separator).trim().lowercase() to
                    field.substring(separator + 1).trim()
        }.toMap()

    private fun parseRoutes(raw: String?): List<RouteKind> =
        raw.orEmpty().split('|').mapNotNull(RouteKind::fromPref).distinct()

    private fun keyFor(type: NetworkProfileType, v2: Boolean): String {
        val suffix = when (type) {
            NetworkProfileType.WIFI -> "wifi"
            NetworkProfileType.MOBILE -> "mobile"
            NetworkProfileType.UNKNOWN -> "unknown"
        }
        return "route_policy_${suffix}_v${if (v2) 2 else 1}"
    }
}
