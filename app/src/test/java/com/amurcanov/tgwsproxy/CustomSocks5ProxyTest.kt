package com.amurcanov.tgwsproxy

import org.junit.Assert.*
import org.junit.Test

class CustomSocks5ProxyTest {
    private val a = CustomSocks5Proxy("11111111-1111-4111-8111-111111111111", "Home", "proxy.example", 1080)
    private val b = CustomSocks5Proxy("22222222-2222-4222-8222-222222222222", "Office", "192.0.2.10", 1081)

    @Test
    fun validatesHostsAndPortsWithoutAcceptingUrlsCredentialsOrSelfLoop() {
        for (host in listOf("https://proxy.example", "user:pass@proxy.example", "127.0.0.1",
            "::1", "localhost.", "0.0.0.0", "999.1.1.1", "proxy.example,foo", "[proxy.example")) {
            assertNull(host, CustomSocks5Validation.normalizeHost(host))
        }
        assertEquals("proxy.example", CustomSocks5Validation.normalizeHost(" Proxy.Example. "))
        assertEquals("192.0.2.10", CustomSocks5Validation.normalizeHost("192.0.2.10"))
        assertEquals("2001:db8::1", CustomSocks5Validation.normalizeHost("[2001:db8::1]"))
        assertEquals(CustomSocks5Error.PORT,
            CustomSocks5Validation.create(a.id, a.name, a.host, "65536", true).second)
        assertEquals(CustomSocks5Error.DUPLICATE,
            CustomSocks5Validation.validateList(listOf(a, b.copy(host = a.host, port = a.port))))
        assertEquals(CustomSocks5Error.DUPLICATE,
            CustomSocks5Validation.validateList(listOf(a, b.copy(name = "HOME"))))
    }

    @Test
    fun storesMultipleStableIdsAndUsesExactNetworkPriority() {
        val prefs = InMemorySharedPreferences()
        val repository = NetworkRoutePolicyRepository(prefs)
        assertNull(repository.replaceCustomProxies(listOf(a, b)))
        val wifi = repository.load(NetworkProfileType.WIFI)
        assertEquals(listOf(RouteKind.CF_PROXY_WS), wifi.activeRoutes)
        assertEquals(listOf(a.route,b.route), wifi.displayOrder.takeLast(2))
        var changed = NetworkRoutePolicyEditor.setRouteEnabled(wifi, a.route, true)
        changed = NetworkRoutePolicyEditor.setRouteEnabled(changed, b.route, true)
        changed = NetworkRoutePolicyEditor.setPreferredRoute(changed, a.route)
        changed = NetworkRoutePolicyEditor.moveEnabledRoute(changed, 2, 1)
        repository.save(changed)
        assertEquals(listOf(a.route,b.route,RouteKind.CF_PROXY_WS),
            NetworkRoutePolicyRepository(prefs).load(NetworkProfileType.WIFI).activeRoutes)
        assertEquals(listOf(RouteKind.CF_PROXY_WS), repository.load(NetworkProfileType.MOBILE).activeRoutes)
        assertEquals(listOf(a,b), CustomSocks5ProxyRepository(prefs).load())
        assertEquals(a.route, RouteKind.fromPref(a.route.prefValue))
        assertTrue(a.route != b.route)
    }

    @Test
    fun visibilityHidesRuntimeButRestoresSavedPriorityAndActivation() {
        val prefs = InMemorySharedPreferences()
        val repo = NetworkRoutePolicyRepository(prefs)
        assertNull(repo.replaceCustomProxies(listOf(a,b)))
        val initial = repo.load(NetworkProfileType.WIFI)
        val both = NetworkRoutePolicyEditor.setRouteEnabled(
            NetworkRoutePolicyEditor.setRouteEnabled(initial,a.route,true),b.route,true)
        val preferred = NetworkRoutePolicyEditor.setPreferredRoute(both,a.route)
        repo.save(preferred)
        assertNull(repo.replaceCustomProxies(listOf(a.copy(visible=false),b)))
        val hidden = repo.load(NetworkProfileType.WIFI)
        assertFalse(a.route in hidden.displayOrder)
        assertFalse(a.route in hidden.activeRoutes)
        assertTrue(b.route in hidden.activeRoutes)
        // Saving a different visible setting while hidden must not discard the old slot/activation.
        repo.save(hidden.copy(autoStrategy = AutoStrategy.DIRECT_PREFERRED))
        assertNull(repo.replaceCustomProxies(listOf(a,b)))
        val restored = repo.load(NetworkProfileType.WIFI)
        assertEquals(preferred.activeRoutes,restored.activeRoutes)
        assertEquals(preferred.displayOrder,restored.displayOrder)
        assertEquals(AutoStrategy.DIRECT_PREFERRED,restored.autoStrategy)
        assertNull(repo.replaceCustomProxies(listOf(b)))
        assertFalse(a.route in repo.load(NetworkProfileType.WIFI).displayOrder)
        assertTrue(b.route in repo.load(NetworkProfileType.WIFI).activeRoutes)
    }

    @Test
    fun rejectsHideOrDeleteOfLastActiveRouteInAnyNetwork() {
        val prefs = InMemorySharedPreferences()
        val repo = NetworkRoutePolicyRepository(prefs)
        assertNull(repo.replaceCustomProxies(listOf(a,b)))
        val mobile = NetworkRoutePolicyEditor.setRouteEnabled(repo.load(NetworkProfileType.MOBILE),a.route,true)
        repo.save(NetworkRoutePolicyEditor.setRouteEnabled(mobile,RouteKind.CF_PROXY_WS,false))
        assertEquals(CustomSocks5Error.LAST_ACTIVE_ROUTE,
            repo.replaceCustomProxies(listOf(a.copy(visible=false),b)))
        assertEquals(CustomSocks5Error.LAST_ACTIVE_ROUTE, repo.replaceCustomProxies(listOf(b)))
        assertEquals(listOf(a.route),repo.load(NetworkProfileType.MOBILE).activeRoutes)
        val withWorker = NetworkRoutePolicyEditor.setRouteEnabled(repo.load(NetworkProfileType.MOBILE),RouteKind.WORKER_WS,true)
        repo.save(withWorker)
        assertEquals(CustomSocks5Error.LAST_ACTIVE_ROUTE, repo.replaceCustomProxies(listOf(b),
            workerConfigured = false))
    }

    @Test
    fun runtimePayloadUsesOnlyActiveVisibleEndpointsWithoutUserLabels() {
        val policy = NetworkRoutePolicyEditor.normalize(
            DefaultNetworkRoutePolicies.forType(NetworkProfileType.WIFI).copy(
                activeRoutes = listOf(a.route,RouteKind.CF_PROXY_WS,b.route),
                displayOrder = listOf(a.route,RouteKind.CF_PROXY_WS,b.route),
            )
        )
        val raw = ConnectionRuntimeConfig.buildRuntimeTokens(
            dcEntries = emptyList(), mode = ConnectionMode.Auto,
            cfProxyEnabled = true, cfProxyPriority = false, cfProxyOnly = false,
            cfDomain = "", workerEnabled = false, workerDomain = "",
            routePolicy = policy, customSocks5Proxies = listOf(a,b.copy(visible=false))
        )
        assertTrue(raw.split(',').contains("@route_order=${a.route.prefValue}|cf_proxy_ws"))
        val payload = raw.split(',').single { it.startsWith("@custom_socks5_routes=") }
        assertTrue(payload.contains(a.route.prefValue))
        assertFalse(payload.contains(b.route.prefValue))
        assertFalse(payload.contains(a.name))
        assertFalse(payload.contains(a.host))
        assertFalse(payload.contains(b.host))
        val status = ProxyRuntimeMetrics.fromMtProtoStatus(
            MtProtoNativeStatus.parse("status=LISTENING_ROUTE_READY;selected_backend=${a.route.prefValue};actual_backend=${b.route.prefValue}"))
        assertEquals(b.route.prefValue,status.currentRouteKind)
        assertEquals("tcp",status.transportType)
    }
}
