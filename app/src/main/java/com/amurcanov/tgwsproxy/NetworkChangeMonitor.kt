package com.amurcanov.tgwsproxy

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper

/** Owned by the foreground service. Callbacks and lifecycle are serialized on the main looper. */
internal class NetworkChangeMonitor(
    context: Context,
    private val onNetworkRecovered: () -> Unit,
) {
    private val appContext = context.applicationContext
    private val handler = Handler(Looper.getMainLooper())
    private val connectivity = appContext.getSystemService(ConnectivityManager::class.java)
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var defaultNetwork: Network? = null
    private val applyRecovery = Runnable { onNetworkRecovered() }

    fun start() {
        val cm = connectivity ?: return
        if (callback != null) return
        val initial = cm.activeNetwork
        defaultNetwork = initial
        val detector = NetworkProfileChangeDetector(
            initialProfile = NetworkProfileProvider.current(appContext),
            initialNetworkHandle = initial?.networkHandle,
            initialReachable = initial?.let { cm.getNetworkCapabilities(it).isValidated() } == true,
        )
        val observer = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                if (callback !== this) return
                if (defaultNetwork != network) {
                    defaultNetwork = network
                    markUnreachable(network)
                }
            }

            override fun onLost(network: Network) {
                if (callback !== this || defaultNetwork != network) return
                defaultNetwork = null
                markUnreachable(null)
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                if (callback !== this || defaultNetwork != network) return
                if (!caps.isValidated()) {
                    markUnreachable(network)
                    return
                }
                if (detector.shouldNotify(NetworkProfileProvider.fromCapabilities(appContext, caps), network.networkHandle, true)) {
                    discardPendingRecovery()
                    handler.postDelayed(applyRecovery, DEBOUNCE_MS)
                }
            }

            private fun markUnreachable(network: Network?) {
                discardPendingRecovery()
                detector.shouldNotify(NetworkProfileProvider.fromCapabilities(appContext, null), network?.networkHandle, false)
            }
        }
        runCatching { cm.registerDefaultNetworkCallback(observer, handler) }
            .onSuccess { callback = observer }
    }

    fun discardPendingRecovery() {
        handler.removeCallbacks(applyRecovery)
    }

    fun stop() {
        discardPendingRecovery()
        val registered = callback ?: return
        callback = null
        defaultNetwork = null
        runCatching { connectivity?.unregisterNetworkCallback(registered) }
    }

    private fun NetworkCapabilities?.isValidated() =
        this?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

    private companion object {
        const val DEBOUNCE_MS = 1000L
    }
}
