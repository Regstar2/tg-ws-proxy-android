package com.amurcanov.tgwsproxy

internal object WidgetProxyDelivery {
    data class Request(val action: String, val uri: String, val packageName: String)

    fun endpoint(frontend: LocalProxyFrontendType, config: LocalProxyFrontendConfig): String? =
        when (frontend) {
            LocalProxyFrontendType.SOCKS5 -> config.port.takeIf { it in 1..65535 }
                ?.let { "tg://socks?server=127.0.0.1&port=$it" }
            LocalProxyFrontendType.MTPROTO_EXPERIMENTAL -> config.mtProtoConfig
                ?.takeIf { it.enabled && it.experimentalAcknowledged && it.port == config.port }
                ?.let(MtProtoTelegramLinkBuilder::tgUri)
        }

    fun deliver(activeLink: String?, packageName: String?, send: (Request) -> Boolean): Boolean {
        if (activeLink.isNullOrBlank() || packageName.isNullOrBlank()) return false
        return try { send(Request("android.intent.action.VIEW", activeLink, packageName)) }
        catch (_: RuntimeException) { false }
    }
}
