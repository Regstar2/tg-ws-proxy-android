package com.amurcanov.tgwsproxy.diagnostics

import androidx.annotation.StringRes
import com.amurcanov.tgwsproxy.R

/** Display only. The diagnostic report continues to serialize the original technical values. */
internal object RegstarDiagnosticLabels {
    @StringRes
    fun support(status: DiagnosticSupportStatus): Int = when (status) {
        DiagnosticSupportStatus.READY -> R.string.audit_diagnostics_supported
        DiagnosticSupportStatus.LIMITED -> R.string.audit_diagnostics_limited
        DiagnosticSupportStatus.UNSUPPORTED -> R.string.audit_diagnostics_unsupported
        DiagnosticSupportStatus.UNKNOWN -> R.string.diagnostics_value_unknown
    }

    @StringRes
    fun frontend(raw: String): Int = when (raw.trim().uppercase()) {
        "SOCKS5" -> R.string.proxy_frontend_socks5_title
        "MTPROTO" -> R.string.proxy_frontend_mtproto_title
        "NONE" -> R.string.diagnostics_value_none
        else -> R.string.diagnostics_value_unknown
    }

    @StringRes
    fun listener(raw: String): Int = when (raw.trim().uppercase()) {
        "STOPPED" -> R.string.audit_diagnostics_stopped
        "DISABLED" -> R.string.audit_diagnostics_disabled
        "STARTING" -> R.string.audit_diagnostics_starting
        "RUNNING", "LISTENING_ROUTE_READY" -> R.string.audit_diagnostics_running
        "LISTENING_LOCAL_ONLY" -> R.string.audit_diagnostics_local_listener
        "UNSUPPORTED" -> R.string.audit_diagnostics_unsupported
        "UNAVAILABLE", "STATUS_UNAVAILABLE" -> R.string.audit_diagnostics_unavailable
        "FAILED_PORT_IN_USE" -> R.string.audit_diagnostics_port_in_use
        "FAILED_INVALID_SECRET" -> R.string.audit_diagnostics_invalid_secret
        "FAILED_RUNTIME_ERROR" -> R.string.audit_diagnostics_runtime_error
        else -> R.string.diagnostics_value_unknown
    }

    @StringRes
    fun outbound(raw: String): Int = when (raw.trim().uppercase()) {
        "OUTBOUND_UNSUPPORTED", "UNSUPPORTED" -> R.string.audit_diagnostics_unsupported
        "UNAVAILABLE", "STATUS_UNAVAILABLE" -> R.string.audit_diagnostics_unavailable
        "MTPROTO_ROUTE_DIRECT_READY", "MTPROTO_ROUTE_CHAIN_READY",
        "MTPROTO_ROUTE_WS_READY" -> R.string.audit_diagnostics_outbound_ready
        else -> R.string.diagnostics_value_unknown
    }

    @StringRes
    fun lastError(raw: String): Int = when (raw.trim().uppercase()) {
        "NONE" -> R.string.audit_diagnostics_no_error
        "", "UNKNOWN" -> R.string.diagnostics_value_unknown
        "UNAVAILABLE", "STATUS_UNAVAILABLE" -> R.string.audit_diagnostics_unavailable
        "FAILED_PORT_IN_USE" -> R.string.audit_diagnostics_port_in_use
        "FAILED_INVALID_SECRET" -> R.string.audit_diagnostics_invalid_secret
        "FAILED_RUNTIME_ERROR", "RUNTIME_ERROR" -> R.string.audit_diagnostics_runtime_error
        else -> R.string.audit_diagnostics_unknown_error
    }
}
