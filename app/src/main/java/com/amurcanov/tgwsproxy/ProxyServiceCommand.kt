package com.amurcanov.tgwsproxy

internal enum class ProxyServiceCommand {
    START,
    STOP,
    RECONNECT,
    RECONFIGURE,
    RESTORE;

    fun restartRequested(previous: Boolean): Boolean = when (this) {
        START, RECONNECT, RESTORE -> true
        STOP -> false
        RECONFIGURE -> previous
    }

    companion object {
        fun resolve(hasIntent: Boolean, action: String?): ProxyServiceCommand? {
            // Android delivers a null Intent when recreating a sticky started service.
            if (!hasIntent) return RESTORE
            return when (action) {
                ProxyService.ACTION_START -> START
                ProxyService.ACTION_STOP -> STOP
                ProxyService.ACTION_RECONNECT -> RECONNECT
                ProxyService.ACTION_RECONFIGURE -> RECONFIGURE
                else -> null
            }
        }
    }
}
