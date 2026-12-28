package com.amurcanov.tgwsproxy

import org.junit.Assert.*
import org.junit.Test
import java.util.Base64

class CustomSocks5AuthTest {
    private val proxy = CustomSocks5Proxy("11111111-1111-4111-8111-111111111111", "Home", "proxy.example", 1080)
    private val ref = "22222222-2222-4222-8222-222222222222"
    @Test fun packetCountsUtf8BytesNotCharactersAndRejectsPartialOrOversizePairs() {
        assertArrayEquals(byteArrayOf(1, 3, 0x75, 0x7c, 0x78, 2, 0xc3.toByte(), 0xa9.toByte()),
            Socks5Auth.packet("u|x", "é"))
        assertNotNull(Socks5Auth.packet("a".repeat(255), "ю".repeat(127) + "x"))
        for ((u,p) in listOf("" to "p", "u" to "", "ю".repeat(128) to "p", "u" to "z".repeat(256))) {
            assertNull(Socks5Auth.packet(u,p))
        }
    }

    @Test fun editorReadsOnlyTheUsernameFromAValidUtf8Frame() {
        val frame = requireNotNull(Socks5Auth.packet("логин", "fixture-password"))
        assertEquals("логин", Socks5Auth.savedUsername(frame))
        assertNull(Socks5Auth.savedUsername(frame.copyOf(frame.size - 1)))
        assertNull(Socks5Auth.savedUsername(frame.clone().apply { this[0] = 2 }))
        assertNull(Socks5Auth.savedUsername(byteArrayOf(1, 1, 0xff.toByte(), 1, 65)))
    }

    @Test fun editorKeepsSavedPasswordOnlyForTheSameLoginAndEndpoint() {
        val saved = proxy.copy(authRef = ref)
        val edited = proxy.copy(name = "Renamed", visible = false)
        assertTrue(Socks5Auth.canReuseSavedPair(saved, edited, "original", "original", ""))
        assertFalse(Socks5Auth.canReuseSavedPair(saved, edited, "original", "new", ""))
        assertFalse(Socks5Auth.canReuseSavedPair(saved, edited.copy(port = 8080), "original", "original", ""))
        assertFalse(Socks5Auth.canReuseSavedPair(saved, edited.copy(host = "other.example"), "original", "original", ""))
        assertFalse(Socks5Auth.canReuseSavedPair(saved, edited, "original", "original", "replacement"))
        assertFalse(Socks5Auth.canReuseSavedPair(saved, edited, null, "", ""))
        assertFalse(Socks5Auth.canReuseSavedPair(proxy, edited, "original", "original", ""))
    }

    @Test fun credentialsAreResolvedOnlyAtTheNativeBoundaryForTheExactSavedEndpoint() {
        val auth = proxy.copy(authRef = ref)
        val frame = requireNotNull(Socks5Auth.packet("fixture-user", "fixture-password"))
        val encoded = Base64.getUrlEncoder().withoutPadding().encodeToString(frame)
        val prefs = InMemorySharedPreferences()
        CustomSocks5ProxyRepository(prefs).save(listOf(auth))
        val current = CustomSocks5ProxyRepository(prefs).load()
        assertEquals(auth, current.single())
        val raw = "@custom_socks5_routes=" + CustomSocks5ProxyRepository.encodeRuntime(current, listOf(proxy.route))
        ProxySavedConfigStore(prefs).save(ProxySavedConfig(runtimeConfig = raw))
        for (secret in listOf("fixture-user","fixture-password",encoded)) {
            assertFalse(prefs.all.toString().contains(secret)); assertFalse(raw.contains(secret))
        }
        fun expand(saved: List<CustomSocks5Proxy>, source: String = raw): String =
            Socks5Auth.forNative(source,saved) { frame.clone() }
        assertTrue(expand(current).endsWith("|auth|" + encoded))
        val noAuth = "@custom_socks5_routes=" + CustomSocks5ProxyRepository.encodeRuntime(listOf(proxy),listOf(proxy.route))
        assertEquals(noAuth, expand(listOf(proxy),noAuth))
        for (attempt in listOf({expand(emptyList())},{expand(listOf(proxy))},{expand(current,noAuth)},
            {expand(listOf(auth.copy(host="other.example")))},{expand(listOf(auth.copy(visible=false)))},
            {expand(listOf(auth.copy(authRef=proxy.id)))})) {
            assertTrue(runCatching(attempt).isFailure)
        }
    }
}
