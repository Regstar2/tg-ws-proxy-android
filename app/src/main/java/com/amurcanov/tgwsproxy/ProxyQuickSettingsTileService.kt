package com.amurcanov.tgwsproxy

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.Log
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.util.UUID

internal enum class ProxyTileClickAction {
    START,
    STOP,
    NONE,
}

internal data class ProxyTileState(
    val active: Boolean,
    val transitioning: Boolean,
    val clickAction: ProxyTileClickAction,
)

internal object ProxyTileStateMapper {
    fun resolve(
        status: ProxyServiceStatus,
        running: Boolean,
        preparingStart: Boolean = false,
        stopping: Boolean = false,
    ): ProxyTileState {
        val active = running && status == ProxyServiceStatus.RUNNING
        val inconsistent = running != (status == ProxyServiceStatus.RUNNING)
        val transitioning = preparingStart || stopping ||
            status == ProxyServiceStatus.STARTING ||
            status == ProxyServiceStatus.RECONNECTING ||
            inconsistent
        val action = when {
            !preparingStart && !stopping && status == ProxyServiceStatus.RECONNECTING ->
                ProxyTileClickAction.STOP // Queue an explicit cancellation; not a claim of readiness.
            transitioning -> ProxyTileClickAction.NONE
            active -> ProxyTileClickAction.STOP
            status == ProxyServiceStatus.STOPPED || status == ProxyServiceStatus.ERROR ->
                ProxyTileClickAction.START
            else -> ProxyTileClickAction.NONE
        }
        return ProxyTileState(active, transitioning, action)
    }

    fun androidState(state: ProxyTileState): Int = when {
        state.active -> Tile.STATE_ACTIVE
        state.clickAction == ProxyTileClickAction.NONE -> Tile.STATE_UNAVAILABLE
        else -> Tile.STATE_INACTIVE
    }

    fun actionForTap(
        state: ProxyTileState,
        publishedActive: Boolean?,
        publishedAction: ProxyTileClickAction?,
    ): ProxyTileClickAction {
        // Some SystemUI implementations deliver onClick before this bound instance
        // has a Tile object. In a stable state the callback is still a real tap.
        // Reject a concrete stale paint and do not infer reconnect cancellation.
        if (publishedActive != null && publishedActive != state.active) return ProxyTileClickAction.NONE
        if (publishedAction != null && publishedAction != state.clickAction) return ProxyTileClickAction.NONE
        if (state.transitioning && publishedAction != ProxyTileClickAction.STOP) return ProxyTileClickAction.NONE
        return state.clickAction
    }
}

// Lifecycle-owned, not tied to an individual TileService binding. Only the request
// that holds the gate may clear it. The launcher widget shares it; unrelated
// starts/stops, such as MainActivity or notification actions, never clear it.
internal class ProxyTileCommandGate {
    data class Request(val id: String, val direction: ProxyTileClickAction)

    private val _pending = MutableStateFlow<Request?>(null)
    val pending = _pending.asStateFlow()
    private var received = false
    private var deliveryDeadline: Long? = null
    private var lastTapAt: Long? = null

    @Synchronized fun begin(direction: ProxyTileClickAction, now: Long): Request? {
        check(direction != ProxyTileClickAction.NONE)
        if (_pending.value != null || lastTapAt?.let { now - it < 300 } == true) return null
        lastTapAt = now
        received = false
        deliveryDeadline = null
        return Request(UUID.randomUUID().toString(), direction).also { _pending.value = it }
    }

    @Synchronized fun markDispatched(request: Request, now: Long): Boolean {
        if (_pending.value != request || deliveryDeadline != null) return false
        deliveryDeadline = now + DELIVERY_TIMEOUT_MS
        return true
    }

    @Synchronized fun expireUndelivered(request: Request, now: Long) {
        if (_pending.value == request && !received && deliveryDeadline?.let { now >= it } == true) {
            _pending.value = null
        }
    }

    @Synchronized fun receive(id: String, direction: ProxyTileClickAction, now: Long): Request? {
        val request = _pending.value
        if (received || request?.id != id || request.direction != direction || deliveryDeadline == null) return null
        expireUndelivered(request, now)
        if (_pending.value == null) return null
        received = true
        return request
    }

    @Synchronized fun complete(request: Request) {
        if (_pending.value == request) _pending.value = null
    }

    companion object {
        const val DELIVERY_TIMEOUT_MS = 10_000L
        val shared = ProxyTileCommandGate()
    }
}

// This watchdog covers only Android delivery, never the accepted native transition.
internal fun ProxyTileCommandGate.dispatch(request: ProxyTileCommandGate.Request, send: () -> ComponentName?) {
    val now = SystemClock.uptimeMillis()
    check(markDispatched(request, now))
    Handler(Looper.getMainLooper()).postAtTime({
        expireUndelivered(request, SystemClock.uptimeMillis())
    }, now + ProxyTileCommandGate.DELIVERY_TIMEOUT_MS)
    checkNotNull(send()) { "Proxy service could not be started" }
}

internal fun tileLifecycleChanges(
    ui: Flow<ProxyUiMetrics>,
    running: Flow<Boolean>,
    pending: Flow<ProxyTileCommandGate.Request?>,
): Flow<Unit> = combine(ui.map { it.serviceStatus }.distinctUntilChanged(), running, pending) { _, _, _ -> Unit }

// The last live state wins. A missing Tile from one SystemUI binding does not
// cause an endless wake-up loop or allow an old update to overwrite a new state.
internal class ProxyTilePublicationRequests(
    private val schedule: (Long, () -> Unit) -> Unit,
    private val requestListening: (Int, Int) -> Unit,
) {
    private class Publication(val state: Int)
    private var pending: Publication? = null

    fun request(state: Int) {
        if (pending?.state == state) return
        val publication = Publication(state)
        pending = publication
        listOf(0L, 400L, 1600L).forEachIndexed { index, delay ->
            schedule(delay) {
                if (pending === publication) {
                    if (index == 2) pending = null
                    requestListening(state, index + 1)
                }
            }
        }
    }

    fun submitted(state: Int) {
        if (pending?.state == state) pending = null
    }
}

internal object ProxyTileComponents {
    val current = ProxyQuickSettingsTileV2Service::class.java
    val publicationTargets = listOf(current, ProxyQuickSettingsTileService::class.java)

    fun currentComponent(context: Context): ComponentName = ComponentName(context, current)
}

// Keep this class/manifest component so tiles already pinned on Android still work.
open class ProxyQuickSettingsTileService : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var listeningJob: Job? = null
    private var listening = false
    private var lastPublishedAction: ProxyTileClickAction? = null
    private val tileComponent: ComponentName get() = ComponentName(this, javaClass)
    private val logComponent: String get() = javaClass.simpleName

    protected open val tileLabelRes: Int get() = R.string.quick_tile_legacy_title

    override fun onBind(intent: Intent): IBinder? {
        val binder = super.onBind(intent)
        Log.i(TAG, "TILE_BIND connected=${binder != null} tile_available=${qsTile != null} component=$logComponent")
        return binder
    }

    override fun onTileAdded() {
        super.onTileAdded()
        requestStatePublication(this, tileComponent)
    }

    override fun onStartListening() {
        super.onStartListening()
        listening = true
        refreshTile()
        listeningJob?.cancel()
        listeningJob = scope.launch {
            tileLifecycleChanges(ProxyRuntimeState.uiMetrics, ProxyService.isRunning, ProxyTileCommandGate.shared.pending)
                .collect { refreshTile() }
        }
    }

    override fun onStopListening() {
        listening = false
        listeningJob?.cancel()
        listeningJob = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        val status = ProxyRuntimeState.uiMetrics.value.serviceStatus
        val running = ProxyService.isRunning.value
        val state = currentTileState(status, running)
        val tileState = qsTile?.state
        val publishedActive = when (tileState) {
            Tile.STATE_ACTIVE -> true
            Tile.STATE_INACTIVE -> false
            else -> null
        }
        val action = if (tileState == Tile.STATE_UNAVAILABLE) ProxyTileClickAction.NONE else
            ProxyTileStateMapper.actionForTap(state, publishedActive, if (tileState == null) null else lastPublishedAction)
        if (action == ProxyTileClickAction.NONE) {
            Log.i(TAG, "TILE_CLICK_IGNORED running=$running status=${status.name} tile_state=${qsTile?.state} action=${state.clickAction.name} component=$logComponent")
            requestStatePublication(this, tileComponent)
            refreshTile()
            showFeedback(R.string.quick_tile_transitioning)
            return
        }
        if (action == ProxyTileClickAction.START) {
            val decision = ProxyTileStartPolicy.startDecision(this)
            if (decision != ProxyTileStartDecision.READY) {
                Log.w(TAG, "TILE_START_REJECTED reason=${decision.name}")
                showFeedback(feedbackFor(decision))
                return
            }
        }
        val gate = ProxyTileCommandGate.shared
        val request = gate.begin(action, SystemClock.elapsedRealtime())
        if (request == null) {
            showFeedback(R.string.quick_tile_transitioning)
            return
        }

        Log.i(TAG, "TILE_TAP running=$running status=${status.name} action=${action.name} component=$logComponent")
        try {
            val intent = Intent(this, ProxyService::class.java).apply {
                setAction(if (action == ProxyTileClickAction.START) ProxyService.ACTION_START else ProxyService.ACTION_STOP)
                putExtra(ProxyService.EXTRA_TILE_REQUEST, request.id)
            }
            // Hand the command to Android during the real SystemUI tap; policy
            // construction and native startup run later on the service command thread.
            gate.dispatch(request) {
                if (action == ProxyTileClickAction.START) startForegroundService(intent)
                else startService(intent)
            }
            Log.i(TAG, if (action == ProxyTileClickAction.START) "TILE_START_REQUESTED" else "TILE_STOP_REQUESTED")
        } catch (error: RuntimeException) {
            gate.complete(request)
            Log.e(TAG, "TILE_COMMAND_REJECTED error=${error.javaClass.simpleName}")
            showFeedback(R.string.quick_tile_error)
        }
        requestStatePublication(this, tileComponent)
        refreshTile()
    }

    private fun showFeedback(messageRes: Int) {
        Toast.makeText(applicationContext, messageRes, Toast.LENGTH_SHORT).show()
    }

    private fun refreshTile() {
        if (!listening) return
        val status = ProxyRuntimeState.uiMetrics.value.serviceStatus
        val running = ProxyService.isRunning.value
        val state = currentTileState(status, running)
        val androidState = ProxyTileStateMapper.androidState(state)
        Log.i(TAG, "TILE_PUBLISH_ATTEMPT state=$androidState status=${status.name} running=$running component=$logComponent")
        val tile = qsTile
        if (tile == null) {
            // Android obtains this object during onBind, not each getQsTile call.
            Log.i(TAG, "TILE_PUBLISH_NO_TILE state=$androidState component=$logComponent")
            return
        }
        val decision = if (state.clickAction == ProxyTileClickAction.START &&
            status == ProxyServiceStatus.STOPPED
        ) {
            ProxyTileStartPolicy.startDecision(this)
        } else {
            null
        }
        val subtitle = when {
            status == ProxyServiceStatus.RECONNECTING && state.clickAction == ProxyTileClickAction.STOP ->
                R.string.notification_status_reconnecting
            state.transitioning -> R.string.quick_tile_transitioning
            state.active -> R.string.quick_tile_on
            status == ProxyServiceStatus.ERROR -> R.string.quick_tile_error
            decision != null -> feedbackFor(decision)
            else -> R.string.quick_tile_off
        }
        tile.state = androidState
        val label = getString(tileLabelRes)
        tile.label = label
        tile.icon = Icon.createWithResource(this, R.drawable.ic_quick_settings_tile)
        tile.contentDescription = label + ": " + getString(subtitle)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = getString(subtitle)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            tile.stateDescription = getString(subtitle)
        }
        try {
            tile.updateTile()
            lastPublishedAction = state.clickAction
            publicationRequests[tileComponent]?.submitted(androidState)
            Log.i(TAG, "TILE_PUBLISH_SUBMITTED state=$androidState component=$logComponent")
        } catch (error: RuntimeException) {
            Log.w(TAG, "TILE_PUBLISH_REJECTED state=$androidState error=${error.javaClass.simpleName} component=$logComponent")
        }
    }

    override fun onDestroy() {
        listeningJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        internal const val TAG = "ProxyQuickSettingsTile"
        // Accessed only from main-thread TileService/ProxyService lifecycle callbacks.
        private val publicationRequests = mutableMapOf<ComponentName, ProxyTilePublicationRequests>()

        private fun currentTileState(status: ProxyServiceStatus, running: Boolean): ProxyTileState {
            val direction = ProxyTileCommandGate.shared.pending.value?.direction
            return ProxyTileStateMapper.resolve(status, running,
                preparingStart = direction == ProxyTileClickAction.START,
                stopping = direction == ProxyTileClickAction.STOP)
        }

        internal fun requestStatePublication(context: Context) {
            ProxyTileComponents.publicationTargets.forEach { service ->
                requestStatePublication(context, ComponentName(context, service))
            }
        }

        private fun requestStatePublication(context: Context, component: ComponentName) {
            val app = context.applicationContext
            val requests = publicationRequests.getOrPut(component) {
                val handler = Handler(Looper.getMainLooper())
                val name = component.className.substringAfterLast('.')
                ProxyTilePublicationRequests(
                    schedule = { delay, task -> handler.postDelayed({ task() }, delay) },
                    requestListening = { state, attempt ->
                        Log.i(TAG, "TILE_LISTENING_REQUEST state=$state attempt=$attempt component=$name")
                        runCatching { requestListeningState(app, component) }
                            .onFailure { error ->
                                Log.w(TAG, "TILE_LISTENING_REJECTED error=${error.javaClass.simpleName} component=$name")
                            }
                    },
                )
            }
            val status = ProxyRuntimeState.uiMetrics.value.serviceStatus
            requests.request(ProxyTileStateMapper.androidState(currentTileState(status, ProxyService.isRunning.value)))
        }

        internal fun feedbackFor(decision: ProxyTileStartDecision): Int = when (decision) {
            ProxyTileStartDecision.SETUP_REQUIRED,
            ProxyTileStartDecision.FRONTEND_INVALID -> R.string.quick_tile_setup
            ProxyTileStartDecision.CONFIRMATION_MISSING -> R.string.quick_tile_confirm_required
            ProxyTileStartDecision.VALIDATION_FAILED -> R.string.quick_tile_error
            ProxyTileStartDecision.NETWORK_CHANGED,
            ProxyTileStartDecision.ROUTE_POLICY_CHANGED,
            ProxyTileStartDecision.AWG_CHANGED,
            ProxyTileStartDecision.CONFIG_CHANGED -> R.string.quick_tile_config_changed
            ProxyTileStartDecision.READY -> R.string.quick_tile_off
        }
    }
}

/** Fresh SystemUI component; not a new proxy service or separate runtime. */
class ProxyQuickSettingsTileV2Service : ProxyQuickSettingsTileService() {
    override val tileLabelRes: Int get() = R.string.quick_tile_title
}
