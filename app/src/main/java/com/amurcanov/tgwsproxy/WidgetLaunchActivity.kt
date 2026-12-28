package com.amurcanov.tgwsproxy

import android.appwidget.AppWidgetManager
import android.net.Uri
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Foreground handoff from an immutable widget PendingIntent; errors remain visible. */
class WidgetLaunchActivity : ComponentActivity() {
    private var operation: Job? = null
    private var dispatched = false
    private var deadline = 0L

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        dispatched = state?.getBoolean("dispatched") ?: false
        deadline = state?.getLong("deadline") ?: (SystemClock.elapsedRealtime() + 20000L)
    }

    override fun onPostResume() {
        super.onPostResume()
        if (operation != null || isFinishing) return
        operation = lifecycleScope.launch {
            try {
                val ids = TelegramHomeWidget.boundIds(this@WidgetLaunchActivity)
                val requested = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID).takeUnless { it == AppWidgetManager.INVALID_APPWIDGET_ID }
                val store = WidgetInstanceStore(this@WidgetLaunchActivity)
                val selection = WidgetInstancePolicy.resolveTap(requested, ids, store.selections(ids))
                if (selection == null) {
                    TelegramHomeWidget.refreshAll(this@WidgetLaunchActivity)
                    return@launch fail(R.string.widget_retry_after_refresh)
                }
                val mode = requested?.let(store::mode) ?: ids.map(store::mode).distinct().singleOrNull()
                    ?: return@launch fail(R.string.widget_retry_after_refresh)
                // Never convert a second tap (or restoration) into the opposite command.
                if (dispatched) { finish(); return@launch }
                val action = widgetTapAction(mode, serviceAction())
                if (action == WidgetTapAction.NONE) return@launch fail(R.string.quick_tile_transitioning)
                val gate = ProxyTileCommandGate.shared
                val direction = if (action == WidgetTapAction.STOP) ProxyTileClickAction.STOP else ProxyTileClickAction.START
                val toggleRequest = gate.begin(direction, SystemClock.elapsedRealtime())
                    ?: return@launch fail(R.string.quick_tile_transitioning)
                var sent = false
                val pkg: String?
                val retryFromError: Boolean
                try {
                    if (action == WidgetTapAction.STOP) {
                        if (widgetTapAction(mode, serviceAction()) != action)
                            return@launch fail(R.string.quick_tile_transitioning)
                        gate.dispatch(toggleRequest) {
                            startService(Intent(this@WidgetLaunchActivity, ProxyService::class.java).apply {
                                setAction(ProxyService.ACTION_STOP)
                                putExtra(ProxyService.EXTRA_TILE_REQUEST, toggleRequest.id)
                            })
                        }
                        sent = true
                        dispatched = true
                        finish()
                        return@launch
                    }
                    // Stop and toggle-only must also work if no Telegram client is installed.
                    pkg = if (action == WidgetTapAction.START_AND_APPLY) {
                        withContext(Dispatchers.IO) {
                            WidgetLaunchPolicy.client(selection, installedWidgetClients(this@WidgetLaunchActivity).keys.toList())
                        } ?: return@launch fail(R.string.widget_no_client)
                    } else null
                    val check = withContext(Dispatchers.IO) { ProxyTileStartPolicy.startCheck(applicationContext) }
                    val saved = check.saved
                    if (check.decision != ProxyTileStartDecision.READY || saved == null || !saved.isSufficientForStart())
                        return@launch fail(if (check.decision == ProxyTileStartDecision.CONFIRMATION_MISSING)
                            R.string.quick_tile_confirm_required else R.string.quick_tile_setup)
                    if (widgetTapAction(mode, serviceAction()) != action)
                        return@launch fail(R.string.quick_tile_transitioning)
                    retryFromError = ProxyRuntimeState.uiMetrics.value.serviceStatus == ProxyServiceStatus.ERROR
                    gate.dispatch(toggleRequest) {
                        startForegroundService(Intent(this@WidgetLaunchActivity, ProxyService::class.java).apply {
                            setAction(ProxyService.ACTION_START)
                            putExtra(ProxyService.EXTRA_TILE_REQUEST, toggleRequest.id)
                            putExtra(ProxyService.EXTRA_PORT, saved.port)
                            putExtra(ProxyService.EXTRA_IPS, saved.runtimeConfig)
                            putExtra(ProxyService.EXTRA_POOL_SIZE, saved.poolSize)
                        })
                    }
                    sent = true
                    dispatched = true
                } finally {
                    // Once dispatched the service owns this gate and releases it after command handling.
                    if (!sent) gate.complete(toggleRequest)
                }
                if (pkg == null) { finish(); return@launch }
                // On an ERROR retry, the old terminal value may still be visible until
                // the new command reaches the service. Do not treat it as a new failure.
                var waitingForRetry = retryFromError
                val ready = withTimeoutOrNull((deadline - SystemClock.elapsedRealtime()).coerceAtLeast(1L)) {
                    combine(ProxyService.isRunning, ProxyRuntimeState.uiMetrics) { running, metrics ->
                        if (metrics.serviceStatus != ProxyServiceStatus.ERROR) waitingForRetry = false
                        when {
                            running && metrics.serviceStatus == ProxyServiceStatus.RUNNING -> true
                            metrics.serviceStatus == ProxyServiceStatus.ERROR && !waitingForRetry -> false
                            else -> null
                        }
                    }.first { it != null }
                }
                if (ready != true) {
                    val failed = ready == false || ProxyRuntimeState.uiMetrics.value.serviceStatus == ProxyServiceStatus.ERROR
                    return@launch fail(if (failed) R.string.widget_start_failed else R.string.widget_timeout)
                }
                val link = ProxyService.activeWidgetLink ?: return@launch fail(R.string.widget_endpoint_unavailable)
                val delivered = WidgetProxyDelivery.deliver(link, pkg) { request ->
                    startActivity(Intent(request.action, Uri.parse(request.uri)).setPackage(request.packageName))
                    true
                }
                if (!delivered) return@launch fail(R.string.widget_client_link_unsupported)
                finish()
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                fail(R.string.quick_tile_error)
            }
        }
    }

    private fun serviceAction() = ProxyTileStateMapper.resolve(
        ProxyRuntimeState.uiMetrics.value.serviceStatus, ProxyService.isRunning.value,
    ).clickAction

    private fun fail(message: Int) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        finish()
    }

    override fun onPause() {
        operation?.cancel()
        super.onPause()
        // Leaving or locking the screen cancels the Telegram handoff, even if the proxy starts later.
        if (!isFinishing) finish()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("dispatched", dispatched)
        outState.putLong("deadline", deadline)
        super.onSaveInstanceState(outState)
    }
}
