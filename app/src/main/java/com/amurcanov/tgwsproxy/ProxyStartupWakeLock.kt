package com.amurcanov.tgwsproxy

/** Holds the CPU only while opening a native listener, not for the lifetime of the proxy. */
internal class ProxyStartupWakeLock(
    private val createHandle: () -> Handle?,
    private val onFailure: (RuntimeException) -> Unit = {},
) {
    interface Handle {
        fun acquire(timeoutMs: Long)
        fun release()
    }

    private class Lease(val handle: Handle)

    private var active: Lease? = null
    private var closed = false

    fun <T> duringStartup(start: () -> T): T {
        val lease = acquire()
        try {
            return start()
        } finally {
            if (lease != null) release(lease)
        }
    }

    @Synchronized
    fun releaseCurrent() {
        active?.let(::release)
    }

    @Synchronized
    fun close() {
        closed = true
        releaseCurrent()
    }

    @Synchronized
    private fun acquire(): Lease? {
        if (closed || active != null) return null
        val handle = try {
            createHandle() ?: return null
        } catch (failure: RuntimeException) {
            onFailure(failure)
            return null
        }
        val lease = Lease(handle)
        active = lease
        return try {
            handle.acquire(STARTUP_TIMEOUT_MS)
            lease
        } catch (failure: RuntimeException) {
            release(lease)
            onFailure(failure)
            null
        }
    }

    @Synchronized
    private fun release(lease: Lease) {
        // A stop may have released this lease and a later start may have already acquired another.
        if (active !== lease) return
        active = null
        try {
            lease.handle.release()
        } catch (failure: RuntimeException) {
            onFailure(failure)
        }
    }

    private companion object {
        const val STARTUP_TIMEOUT_MS = 10_000L
    }
}
