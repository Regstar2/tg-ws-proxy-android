package com.amurcanov.tgwsproxy

import android.content.SharedPreferences
import java.net.IDN
import java.net.Inet6Address
import java.net.InetAddress
import java.util.Base64
import java.util.Locale
import java.util.UUID

/** An egress endpoint is not a local SOCKS5 listener or a chain of proxies. */
data class CustomSocks5Proxy(
    val id: String,
    val name: String,
    val host: String,
    val port: Int,
    val visible: Boolean = true,
    val authRef: String? = null, // Opaque revision; the credentials are never stored here.
) {
    val route: RouteKind get() = requireNotNull(RouteKind.customSocks5(id))
    val endpoint: String get() = if (':' in host) "[$host]:$port" else "$host:$port"
    // The address and user label are private settings, not diagnostic payload.
    override fun toString(): String = "CustomSocks5Proxy(id=$id, visible=$visible)"
}

enum class CustomSocks5Error { NAME, HOST, PORT, DUPLICATE, LIMIT, LAST_ACTIVE_ROUTE, CREDENTIALS, STORAGE }

object CustomSocks5Validation {
    const val MAX_PROXIES = 32
    private val idPattern = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
    fun validId(id: String): Boolean = idPattern.matches(id)

    fun normalizeName(raw: String): String? =
        raw.trim().takeIf { it.isNotEmpty() && it.length <= 60 && it.none(Char::isISOControl) }

    fun normalizeHost(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.startsWith('[') != trimmed.endsWith(']')) return null
        val host = trimmed.removePrefix("[").removeSuffix("]").lowercase(Locale.ROOT).removeSuffix(".")
        if (host.isBlank() || host == "localhost" || host.length > 253 || host.any(Char::isWhitespace)) return null
        if (':' in host) {
            // Validate literal IPv6 only; never resolve a hostname or make a probe here.
            if (!host.matches(Regex("[0-9a-f:.]+"))) return null
            val address = runCatching { InetAddress.getByName(host) }.getOrNull()
            if (address !is Inet6Address || address.isAnyLocalAddress || address.isLoopbackAddress) return null
            return host
        }
        if (host.all { it.isDigit() || it == '.' }) {
            val parts = host.split('.')
            if (parts.size != 4 || parts.any { it.isBlank() || (it.length > 1 && it.startsWith('0')) ||
                    it.toIntOrNull()?.let { n -> n !in 0..255 } != false }) return null
            if (parts.first() == "127" || parts.all { it == "0" }) return null
            return parts.joinToString(".")
        }
        val ascii = runCatching { IDN.toASCII(host, IDN.USE_STD3_ASCII_RULES) }.getOrNull() ?: return null
        if (ascii.length > 253 || ascii.split('.').any {
                it.length !in 1..63 || it.startsWith('-') || it.endsWith('-') ||
                    !it.matches(Regex("[a-z0-9-]+"))
            }) return null
        return ascii
    }

    private fun endpointHost(raw: String, port: Int): String? =
        if (BuildConfig.SOCKS5_ADB_FIXTURE && raw == "127.0.0.1" && port == 41080) raw else normalizeHost(raw)

    fun create(
        id: String = UUID.randomUUID().toString(),
        name: String,
        host: String,
        port: String,
        visible: Boolean,
    ): Pair<CustomSocks5Proxy?, CustomSocks5Error?> {
        val cleanName = normalizeName(name) ?: return null to CustomSocks5Error.NAME
        val cleanPort = port.trim().toIntOrNull()?.takeIf { it in 1..65535 }
            ?: return null to CustomSocks5Error.PORT
        val cleanHost = endpointHost(host, cleanPort) ?: return null to CustomSocks5Error.HOST
        if (!validId(id)) return null to CustomSocks5Error.HOST
        return CustomSocks5Proxy(id, cleanName, cleanHost, cleanPort, visible) to null
    }

    fun validateList(list: List<CustomSocks5Proxy>): CustomSocks5Error? {
        if (list.size > MAX_PROXIES) return CustomSocks5Error.LIMIT
        if (list.map { it.id }.distinct().size != list.size ||
            list.map { it.host to it.port }.distinct().size != list.size ||
            list.map { it.name.lowercase(Locale.ROOT) }.distinct().size != list.size) return CustomSocks5Error.DUPLICATE
        for (record in list) {
            if (normalizeName(record.name) != record.name) return CustomSocks5Error.NAME
            if (!validId(record.id) || endpointHost(record.host, record.port) != record.host) return CustomSocks5Error.HOST
            if (record.authRef != null && !validId(record.authRef)) return CustomSocks5Error.CREDENTIALS
            if (record.port !in 1..65535) return CustomSocks5Error.PORT
        }
        return null
    }
}

/** App-private preference storage. The codec is delimiter-safe and contains no credentials. */
class CustomSocks5ProxyRepository(private val prefs: SharedPreferences) {
    fun load(): List<CustomSocks5Proxy> = decode(prefs.getString(KEY, null).orEmpty())

    internal fun save(records: List<CustomSocks5Proxy>): Boolean =
        prefs.edit().putString(KEY, encode(records)).commit()

    companion object {
        private const val KEY = "custom_socks5_proxies_v1"
        private fun b64(value: String): String =
            Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))
        private fun plain(value: String): String =
            String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)

        internal fun encode(records: List<CustomSocks5Proxy>): String =
            records.joinToString("\n") { "${it.id}|${b64(it.name)}|${b64(it.host)}|${it.port}|${if (it.visible) 1 else 0}" + (it.authRef?.let { ref -> "|$ref" } ?: "") }

        internal fun decode(raw: String): List<CustomSocks5Proxy> =
            raw.lineSequence().mapNotNull { row ->
                val fields = row.split('|')
                if (fields.size !in 5..6 || fields[4] !in setOf("0", "1")) return@mapNotNull null
                runCatching {
                    CustomSocks5Validation.create(
                        id = fields[0], name = plain(fields[1]), host = plain(fields[2]),
                        port = fields[3], visible = fields[4] == "1"
                    ).first?.copy(authRef = fields.getOrNull(5))
                }.getOrNull()
            }.distinctBy { it.id }.distinctBy { it.host to it.port }.take(CustomSocks5Validation.MAX_PROXIES).toList()

        internal fun runtimeEntry(record: CustomSocks5Proxy): String =
            "${record.route.prefValue}|${b64(record.host)}|${record.port}" + (record.authRef?.let { "|$it" } ?: "")

        internal fun encodeRuntime(records: List<CustomSocks5Proxy>, active: Collection<RouteKind>): String =
            records.filter { it.visible && it.route in active }.joinToString("~", transform = ::runtimeEntry)
    }
}
