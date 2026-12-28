package com.amurcanov.tgwsproxy

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

class ProxyService : Service() {

    private val startupWakeLock = ProxyStartupWakeLock(
        createHandle = ::createStartupWakeLockHandle,
        onFailure = { error ->
            Log.w("ProxyService", "Startup wake lock operation failed: " + error.javaClass.simpleName)
        },
    )
    private var metricsJob: Job? = null
    private var tilePublicationJob: Job? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    // Native frontend commands must never overlap, including start/stop/reconfigure.
    private val commandDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val commandScope = CoroutineScope(SupervisorJob() + commandDispatcher)
    private val pendingCommands = AtomicInteger()
    private val networkRecoveryGeneration = AtomicLong()
    private lateinit var networkChangeMonitor: NetworkChangeMonitor
    // Updated only on Android's main-thread service command callback.
    private var restartRequested = false
    private var allowTileConfirmation = false
    private val speedSampler = SpeedSampler()
    private val notificationUpdateGate = ProxyNotificationUpdateGate()
    private var foregroundNotificationActive = false
    private var currentFrontend: LocalProxyFrontend = localProxyFrontendFor(LocalProxyFrontendType.DEFAULT)

    companion object {
        @Volatile internal var activeWidgetLink: String? = null
            private set
        const val ACTION_START = "com.amurcanov.tgwsproxy.START"
        const val ACTION_STOP = "com.amurcanov.tgwsproxy.STOP"
        const val ACTION_RECONNECT = "com.amurcanov.tgwsproxy.RECONNECT"
        const val ACTION_RECONFIGURE = "com.amurcanov.tgwsproxy.RECONFIGURE"
        const val EXTRA_PORT = "EXTRA_PORT"
        const val EXTRA_IPS = "EXTRA_IPS"
        const val EXTRA_POOL_SIZE = "EXTRA_POOL_SIZE"
        internal const val EXTRA_TILE_REQUEST = "EXTRA_TILE_REQUEST"

        const val NOTIFICATION_ID = 3
        const val CHANNEL_STATUS_ID = "tgwsproxy_service_status_v3"
        const val CHANNEL_ALERTS_ID = "tgwsproxy_alerts_v3"

        private val LEGACY_CHANNEL_IDS = listOf(
            "proxy_status",
            "proxy_alerts",
            "tgwsproxy_service_status_v2",
            "tgwsproxy_alerts_v2",
        )
        private val LEGACY_NOTIFICATION_IDS = listOf(1, 2)

        private const val PREFS = PROXY_PREFS_NAME
        private const val KEY_NOTIFICATION_CHANNELS_MIGRATED = "notification_channels_v3_migrated"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning

        private var lastPort: Int = DEFAULT_LOCAL_PROXY_PORT
        private var lastIps: String = ""
        private var lastPoolSize: Int = 4
        private var lastFrontendType: LocalProxyFrontendType = LocalProxyFrontendType.DEFAULT
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        PersistentLogStore.initIfNeeded(this)
        networkChangeMonitor = NetworkChangeMonitor(this, ::enqueueNetworkRecovery)
        networkChangeMonitor.start()
        tilePublicationJob = serviceScope.launch {
            tileLifecycleChanges(ProxyRuntimeState.uiMetrics, isRunning, ProxyTileCommandGate.shared.pending)
                .collect { ProxyQuickSettingsTileService.requestStatePublication(this@ProxyService) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val command = ProxyServiceCommand.resolve(intent != null, intent?.action)
        if (command == null) {
            // Invalid commands cannot change the restart policy of an existing service.
            if (!_isRunning.value && pendingCommands.get() == 0) stopSelfResult(startId)
            return if (restartRequested) START_STICKY else START_NOT_STICKY
        }
        val tileRequestId = intent?.getStringExtra(EXTRA_TILE_REQUEST)
        val tileGate = ProxyTileCommandGate.shared
        val tileRequest = tileRequestId?.let { id ->
            val direction = when (command) {
                ProxyServiceCommand.START -> ProxyTileClickAction.START
                ProxyServiceCommand.STOP -> ProxyTileClickAction.STOP
                else -> ProxyTileClickAction.NONE
            }
            tileGate.receive(id, direction, SystemClock.uptimeMillis())
        }
        if (tileRequestId != null && tileRequest == null) {
            return rejectStaleTileRequest(command, startId)
        }
        restartRequested = command.restartRequested(restartRequested)
        if (command == ProxyServiceCommand.STOP) {
            networkChangeMonitor.discardPendingRecovery()
            networkRecoveryGeneration.incrementAndGet()
        }
        // startForegroundService must be acknowledged before an earlier native command completes.
        if (command != ProxyServiceCommand.STOP && !_isRunning.value) {
            ProxyRuntimeState.update { it.copy(serviceStatus = ProxyServiceStatus.STARTING) }
            try {
                startForegroundWithNotification()
            } catch (error: RuntimeException) {
                AppLogger.e(
                    context = this,
                    category = AppLogCategory.APP,
                    message = "PROXY_FOREGROUND_START_FAILED",
                    details = mapOf("command" to command.name, "error" to error.javaClass.simpleName),
                )
                ProxyRuntimeState.update { it.copy(serviceStatus = ProxyServiceStatus.ERROR) }
                tileRequest?.let(tileGate::complete)
                stopSelfResult(startId)
                return START_NOT_STICKY
            }
        }
        pendingCommands.incrementAndGet()
        commandScope.launch {
            try {
                when (command) {
                    ProxyServiceCommand.RESTORE -> {
                        allowTileConfirmation = false
                        if (!_isRunning.value) restoreProxy()
                    }
                    ProxyServiceCommand.START -> {
                        val commandIntent = requireNotNull(intent)
                        if (tileRequest != null && !commandIntent.hasExtra(EXTRA_PORT)) {
                            startFromTile()
                            return@launch
                        }
                        // Only an explicitly validated UI start can establish first-run tile trust.
                        allowTileConfirmation = commandIntent.hasExtra(EXTRA_PORT)
                        loadLastConfig()
                        logAction("start")
                        val port = commandIntent.getIntExtra(EXTRA_PORT, lastPort)
                        val ips = commandIntent.getStringExtra(EXTRA_IPS).orEmpty().ifBlank { lastIps }
                        val poolSize = commandIntent.getIntExtra(EXTRA_POOL_SIZE, lastPoolSize)
                        val frontendType = lastFrontendType
                        if (port !in 1..65535 || poolSize <= 0 ||
                            (frontendType == LocalProxyFrontendType.SOCKS5 && ips.isBlank())
                        ) {
                            ProxyRuntimeState.update { it.copy(serviceStatus = ProxyServiceStatus.ERROR) }
                            stopForegroundServiceNotification()
                        } else {
                            startProxy(port, ips, poolSize, frontendType)
                        }
                    }
                    ProxyServiceCommand.STOP -> {
                        allowTileConfirmation = false
                        logAction("stop")
                        stopProxy()
                    }
                    ProxyServiceCommand.RECONNECT -> {
                        allowTileConfirmation = false
                        logAction("reconnect")
                        reconnectProxy()
                    }
                    ProxyServiceCommand.RECONFIGURE -> {
                        // A queued network change must not revive an explicitly stopped proxy.
                        if (!_isRunning.value) {
                            stopForegroundServiceNotification()
                            ProxyRuntimeState.reset()
                            return@launch
                        }
                        val commandIntent = requireNotNull(intent)
                        allowTileConfirmation = commandIntent.hasExtra(EXTRA_PORT)
                        loadLastConfig()
                        logAction("reconfigure")
                        val port = commandIntent.getIntExtra(EXTRA_PORT, lastPort)
                        val ips = commandIntent.getStringExtra(EXTRA_IPS).orEmpty().ifBlank { lastIps }
                        val poolSize = commandIntent.getIntExtra(EXTRA_POOL_SIZE, lastPoolSize)
                        if (port in 1..65535 && poolSize > 0 &&
                            (lastFrontendType != LocalProxyFrontendType.SOCKS5 || ips.isNotBlank())
                        ) reconfigureProxy(port, ips, poolSize, lastFrontendType)
                    }
                }
            } catch (error: Exception) {
                activeWidgetLink = null
                _isRunning.value = false
                ProxyRuntimeState.update { it.copy(serviceStatus = ProxyServiceStatus.ERROR) }
                stopForegroundServiceNotification()
                AppLogger.e(
                    context = this@ProxyService,
                    category = AppLogCategory.APP,
                    message = "PROXY_COMMAND_FAILED",
                    details = mapOf("error" to error.javaClass.simpleName),
                )
            }
        }.invokeOnCompletion {
            // Runs even if onDestroy cancels a queued job before its body starts.
            tileRequest?.let(tileGate::complete)
            if (pendingCommands.decrementAndGet() == 0 && !_isRunning.value) stopSelfResult(startId)
        }
        return if (restartRequested) START_STICKY else START_NOT_STICKY
    }

    private fun rejectStaleTileRequest(command: ProxyServiceCommand, startId: Int): Int {
        Log.i(ProxyQuickSettingsTileService.TAG, "TILE_COMMAND_STALE")
        if (command == ProxyServiceCommand.START && !_isRunning.value) {
            // A late startForegroundService still has Android's foreground obligation.
            // Acknowledge it without changing route policy, native state or restart policy.
            runCatching { startForegroundWithNotification() }.onFailure { error ->
                Log.w(ProxyQuickSettingsTileService.TAG, "TILE_LATE_FOREGROUND_REJECTED error=${error.javaClass.simpleName}")
            }
        }
        val cleanIfIdle: () -> Unit = {
            if (!_isRunning.value && pendingCommands.get() == 0) {
                stopForegroundServiceNotification()
                stopSelfResult(startId)
            }
        }
        if (pendingCommands.get() == 0) cleanIfIdle()
        else commandScope.launch { cleanIfIdle() }
        return if (restartRequested) START_STICKY else START_NOT_STICKY
    }

    private fun startFromTile() {
        // An external start that was already queued may have won. Do not restart it,
        // and never turn a stale start request into a stop.
        if (_isRunning.value) return
        val startedAt = SystemClock.elapsedRealtime()
        val check = ProxyTileStartPolicy.startCheck(this)
        Log.i(ProxyQuickSettingsTileService.TAG, "TILE_START_PREPARED elapsed_ms=${SystemClock.elapsedRealtime() - startedAt}")
        val config = check.saved
        if (check.decision != ProxyTileStartDecision.READY || config == null || !config.isSufficientForStart()) {
            val reason = if (check.decision == ProxyTileStartDecision.READY)
                ProxyTileStartDecision.VALIDATION_FAILED else check.decision
            Log.w(ProxyQuickSettingsTileService.TAG, "TILE_START_REJECTED reason=${reason.name}")
            ProxyRuntimeState.reset()
            stopForegroundServiceNotification()
            serviceScope.launch {
                android.widget.Toast.makeText(applicationContext,
                    ProxyQuickSettingsTileService.feedbackFor(reason), android.widget.Toast.LENGTH_SHORT).show()
            }
            return
        }
        allowTileConfirmation = false
        logAction("tile_start")
        startProxy(config.port, config.runtimeConfig, config.poolSize, config.frontendType)
    }

    private fun enqueueNetworkRecovery() {
        if (!restartRequested) return
        val generation = networkRecoveryGeneration.get()
        commandScope.launch {
            if (generation != networkRecoveryGeneration.get() || !_isRunning.value) return@launch
            val preferences = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            runCatching {
                val config = ProxyRuntimeConfigFactory.fromPreferences(preferences).build(this@ProxyService)
                if (config == null || config.ips.isBlank()) return@runCatching
                if (generation != networkRecoveryGeneration.get()) return@runCatching
                // Clear connection timeouts only. Provider restrictions and rate limits survive.
                NativeProxy.resetNetworkTimeouts()
                logAction("network_recovered")
                reconfigureProxy(lastPort, config.ips, lastPoolSize, currentFrontend.type)
            }.onFailure { error ->
                AppLogger.w(
                    context = this@ProxyService,
                    category = AppLogCategory.APP,
                    message = "PROXY_NETWORK_RECOVERY_FAILED",
                    details = mapOf("error" to error.javaClass.simpleName),
                )
            }
        }
    }

    private fun restoreProxy() {
        logAction("system_restore")
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val current = ProxyRuntimeConfigFactory.fromPreferences(prefs).build(this)
        val config = current?.let {
            ProxySavedConfig(
                port = it.port,
                runtimeConfig = it.ips,
                poolSize = it.poolSize,
                frontendType = LocalProxyFrontendRepository(prefs).load(),
            )
        }
        // Never restore stale route tokens or start with an invalid configuration.
        if (config == null || !config.isSufficientForStart() || config.runtimeConfig.isBlank()) {
            ProxyRuntimeState.update { it.copy(serviceStatus = ProxyServiceStatus.ERROR) }
            stopForegroundServiceNotification()
            AppLogger.w(
                context = this,
                category = AppLogCategory.APP,
                message = "PROXY_SYSTEM_RESTORE_INVALID_CONFIG",
            )
            return
        }
        startProxy(config.port, config.runtimeConfig, config.poolSize, config.frontendType)
    }

    private fun saveLastConfig(
        port: Int,
        ips: String,
        poolSize: Int,
        frontendType: LocalProxyFrontendType,
    ) {
        val config = ProxySavedConfig(
            port = port,
            runtimeConfig = ips,
            poolSize = poolSize,
            frontendType = frontendType,
        )
        ProxySavedConfigStore(getSharedPreferences(PREFS, Context.MODE_PRIVATE)).save(config)
        applyLastConfig(config)
    }

    private fun loadLastConfig() {
        val config = ProxySavedConfigStore(
            getSharedPreferences(PREFS, Context.MODE_PRIVATE),
        ).load()
        applyLastConfig(config)
    }

    private fun applyLastConfig(config: ProxySavedConfig) {
        lastPort = config.port
        lastIps = config.runtimeConfig
        lastPoolSize = config.poolSize
        lastFrontendType = config.frontendType
    }

    private fun startProxy(
        port: Int,
        ips: String,
        poolSize: Int,
        frontendType: LocalProxyFrontendType,
    ) {
        val frontend = localProxyFrontendFor(frontendType)
        val config = buildFrontendConfig(frontendType, port, ips, poolSize)
        logFrontendSelected(frontendType, config)
        if (frontendType == LocalProxyFrontendType.MTPROTO_EXPERIMENTAL) {
            startMtProtoProxy(frontend, config)
            return
        }

        startSocks5Proxy(port, ips, poolSize, frontendType, frontend, config)
    }

    private fun startSocks5Proxy(
        port: Int,
        ips: String,
        poolSize: Int,
        frontendType: LocalProxyFrontendType,
        frontend: LocalProxyFrontend,
        config: LocalProxyFrontendConfig,
    ) {
        if (_isRunning.value &&
            currentFrontend.type == frontendType &&
            ips == lastIps && port == lastPort && poolSize == lastPoolSize &&
            frontendType == lastFrontendType
        ) {
            updateNotification()
            return
        }
        if (_isRunning.value) {
            stopNativeOnly()
            activeWidgetLink = null
            _isRunning.value = false
        }
        ProxyRuntimeState.update { it.copy(serviceStatus = ProxyServiceStatus.STARTING) }
        startForegroundWithNotification()
        currentFrontend = frontend
        val result = runCatching {
            startupWakeLock.duringStartup { frontend.start(config.copy(runtimeConfig = nativeTokens(config.runtimeConfig))) }
        }.getOrElse { error ->
            LocalProxyFrontendStartResult(
                state = LocalProxyFrontendState(frontend.type, LocalProxyFrontendStatus.FAILED),
                errorCode = error.javaClass.simpleName,
            )
        }
        logFrontendStartResult(result)
        if (result.state.status != LocalProxyFrontendStatus.RUNNING) {
            handleFrontendStartFailure(frontend, result, wasRunning = false, port = config.port)
            return
        }
        saveLastConfig(port, ips, poolSize, frontendType)
        if (allowTileConfirmation) ProxyTileStartPolicy.confirmSuccessfulStart(this)
        speedSampler.reset()
        activeWidgetLink = WidgetProxyDelivery.endpoint(frontendType, config)
        _isRunning.value = true
        ProxyRuntimeState.update { it.copy(serviceStatus = ProxyServiceStatus.RUNNING) }
        startMetricsLoop()
        updateNotification(force = true)
    }

    private fun startMtProtoProxy(
        frontend: LocalProxyFrontend,
        config: LocalProxyFrontendConfig,
    ) {
        val wasRunning = _isRunning.value
        if (!wasRunning) {
            ProxyRuntimeState.update {
                it.copy(serviceStatus = ProxyServiceStatus.STARTING)
            }
            startForegroundWithNotification()
        }

        val result = runCatching {
            startupWakeLock.duringStartup { frontend.start(config.copy(runtimeConfig = nativeTokens(config.runtimeConfig))) }
        }.getOrElse { error ->
            LocalProxyFrontendStartResult(
                state = LocalProxyFrontendState(
                    type = frontend.type,
                    status = LocalProxyFrontendStatus.FAILED,
                ),
                message = "Proxy frontend start failed unexpectedly (${error.javaClass.simpleName}).",
                errorCode = "UNEXPECTED_EXCEPTION",
            )
        }
        logFrontendStartResult(result)
        if (result.state.status != LocalProxyFrontendStatus.RUNNING) {
            handleFrontendStartFailure(frontend, result, wasRunning, port = config.port)
            return
        }

        if (wasRunning) {
            stopNativeOnly()
        }
        saveLastConfig(
            config.port,
            config.runtimeConfig,
            config.poolSize,
            LocalProxyFrontendType.MTPROTO_EXPERIMENTAL,
        )
        if (allowTileConfirmation) ProxyTileStartPolicy.confirmSuccessfulStart(this)
        speedSampler.reset()
        currentFrontend = frontend
        activeWidgetLink = WidgetProxyDelivery.endpoint(LocalProxyFrontendType.MTPROTO_EXPERIMENTAL, config)
        val confirmedRuntime = readRuntimeMetrics(LocalProxyFrontendType.MTPROTO_EXPERIMENTAL)
        _isRunning.value = true
        ProxyRuntimeState.update {
            it.copy(
                runtime = confirmedRuntime,
                serviceStatus = ProxyServiceStatus.RUNNING,
            )
        }
        startMetricsLoop()
        updateNotification(force = true)
    }

    // Never pass materialized secrets through Intents, saved configs, logs or widgets.
    private fun nativeTokens(tokens: String): String {
        if ("@custom_socks5_routes=" !in tokens) return tokens
        val records = CustomSocks5ProxyRepository(getSharedPreferences(PREFS, MODE_PRIVATE)).load()
        return Socks5Auth.forNative(tokens, records, Socks5CredentialVault(this)::read)
    }

    private fun buildFrontendConfig(
        frontendType: LocalProxyFrontendType,
        port: Int,
        ips: String,
        poolSize: Int,
    ): LocalProxyFrontendConfig {
        val mtProtoConfig = if (frontendType == LocalProxyFrontendType.MTPROTO_EXPERIMENTAL) {
            MtProtoProxyConfigRepository(
                getSharedPreferences(PREFS, Context.MODE_PRIVATE),
            ).load().copy(port = port)
        } else {
            null
        }
        return LocalProxyFrontendConfig(
            host = mtProtoConfig?.host ?: DEFAULT_LOCAL_PROXY_HOST,
            port = port,
            runtimeConfig = ips,
            poolSize = poolSize,
            verbose = 1,
            mtProtoConfig = mtProtoConfig,
        )
    }

    @Synchronized
    private fun startForegroundWithNotification() {
        if (foregroundNotificationActive) return
        val snapshot = notificationSnapshot()
        val startedAtMillis = System.currentTimeMillis()
        val notification = buildNotification(snapshot, startedAtMillis)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        foregroundNotificationActive = true
        // startForeground() submitted the notification; SystemUI may display it later.
        Log.i("ProxyTileTiming", "FG_NOTIFICATION_SUBMITTED")
        notificationUpdateGate.onForegroundStarted(
            snapshot,
            wallTimeMillis = startedAtMillis,
            elapsedTimeMillis = SystemClock.elapsedRealtime(),
        )
    }

    @Synchronized
    private fun stopForegroundServiceNotification() {
        if (!foregroundNotificationActive) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        foregroundNotificationActive = false
        notificationUpdateGate.onForegroundStopped()
    }

    private fun logFrontendSelected(
        frontendType: LocalProxyFrontendType,
        config: LocalProxyFrontendConfig,
    ) {
        val details = mutableMapOf(
            "frontend" to frontendType.name,
            "host" to config.host,
            "port" to config.port.toString(),
        )
        config.mtProtoConfig?.let { mtProto ->
            details["secret"] = MtProtoSecretMasking.mask(mtProto.secret)
            details["fake_tls"] = mtProto.fakeTlsDomain.isNotBlank().toString()
            details["fake_tls_passthrough"] = mtProto.fakeTlsPassthrough.toString()
        }
        AppLogger.i(
            context = this,
            category = AppLogCategory.APP,
            message = "PROXY_FRONTEND_SELECTED",
            details = details,
        )
    }

    private fun logFrontendStartResult(result: LocalProxyFrontendStartResult) {
        val details = mapOf(
            "frontend" to result.state.type.name,
            "state" to result.state.status.name,
            "errorCode" to (result.errorCode ?: "none"),
        )
        val message = result.message.ifBlank { "Proxy frontend start result." }
        if (result.state.status == LocalProxyFrontendStatus.RUNNING) {
            AppLogger.i(
                context = this,
                category = AppLogCategory.APP,
                message = message,
                details = details,
            )
        } else {
            AppLogger.w(
                context = this,
                category = AppLogCategory.APP,
                message = message,
                details = details,
            )
        }
    }

    private fun handleFrontendStartFailure(
        frontend: LocalProxyFrontend,
        result: LocalProxyFrontendStartResult,
        wasRunning: Boolean,
        port: Int,
    ) {
        ProxyStartFeedback.report(result.errorCode, port)
        val message = result.message.ifBlank { "Proxy frontend start failed: ${frontend.type}" }
        Log.w("ProxyService", message)
        if (!wasRunning) {
            activeWidgetLink = null
            _isRunning.value = false
            ProxyRuntimeState.update {
                it.copy(serviceStatus = ProxyServiceStatus.ERROR)
            }
            stopForegroundServiceNotification()
        } else {
            updateNotification()
        }
    }

    private fun reconnectProxy() {
        if (!_isRunning.value) {
            loadLastConfig()
            if (lastFrontendType == LocalProxyFrontendType.MTPROTO_EXPERIMENTAL || lastIps.isNotBlank()) {
                startProxy(lastPort, lastIps, lastPoolSize, lastFrontendType)
            }
            return
        }
        val type = currentFrontend.type
        if (type == LocalProxyFrontendType.MTPROTO_EXPERIMENTAL) {
            // Native MTProto start cannot rebind the port while the old listener is active.
            stopProxy()
            startProxy(lastPort, lastIps, lastPoolSize, type)
            return
        }
        restartSocks5(
            localProxyFrontendFor(type),
            buildFrontendConfig(type, lastPort, lastIps, lastPoolSize),
            saveConfig = false,
        )
    }

    private fun reconfigureProxy(
        port: Int,
        ips: String,
        poolSize: Int,
        frontendType: LocalProxyFrontendType,
    ) {
        if (frontendType == LocalProxyFrontendType.MTPROTO_EXPERIMENTAL &&
            _isRunning.value && currentFrontend.type == frontendType &&
            port == lastPort && poolSize == lastPoolSize
        ) {
            // Apply only to future outbound MTProto sessions. The listener and
            // established sockets continue running under the previous snapshots.
            val applied = runCatching { NativeProxy.updateMtProtoRoutePolicy(nativeTokens(ips)) }.getOrDefault(-1)
            val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val profileType = NetworkProfileProvider.current(this).type
            ReconfigureStatusStore.save(prefs, ReconfigureStatus(
                type = if (applied == 0) ReconfigureStatusType.SUCCESS else ReconfigureStatusType.FAILED,
                networkType = profileType,
                message = if (applied == 0) "hot_policy_updated" else "native_hot_policy_update_failed",
                updatedAtMs = System.currentTimeMillis(),
            ))
            if (applied == 0) {
                saveLastConfig(port, ips, poolSize, frontendType)
                // Native hot apply completed: refresh app state and notification immediately.
                // Existing MTProto sockets keep their last actual backend until reconnect.
                val runtime = readRuntimeMetrics(frontendType)
                val configuredFirst = ips.split(',')
                    .firstOrNull { it.startsWith("@route_order=") }
                    ?.substringAfter('=')
                    ?.substringBefore('|')
                    .orEmpty()
                ProxyRuntimeState.update {
                    it.copy(runtime = runtime, configuredRouteKind = configuredFirst)
                }
                updateNotification(force = true)
            } else {
                Log.e("TgWsProxy", "MTProto route policy hot-update rejected; existing sessions preserved")
            }
            return
        }
        if (frontendType == LocalProxyFrontendType.MTPROTO_EXPERIMENTAL || !_isRunning.value) {
            startProxy(port, ips, poolSize, frontendType)
            return
        }
        if (currentFrontend.type == frontendType &&
            port == lastPort && ips == lastIps && poolSize == lastPoolSize &&
            frontendType == lastFrontendType
        ) {
            updateNotification()
            return
        }
        restartSocks5(
            localProxyFrontendFor(frontendType),
            buildFrontendConfig(frontendType, port, ips, poolSize),
            saveConfig = true,
        )
    }

    private fun restartSocks5(
        frontend: LocalProxyFrontend,
        config: LocalProxyFrontendConfig,
        saveConfig: Boolean,
    ) {
        ProxyRuntimeState.update { it.copy(serviceStatus = ProxyServiceStatus.RECONNECTING) }
        updateNotification(force = true)
        stopNativeOnly()
        activeWidgetLink = null
        _isRunning.value = false
        Thread.sleep(400)
        currentFrontend = frontend
        val result = runCatching {
            startupWakeLock.duringStartup { frontend.start(config.copy(runtimeConfig = nativeTokens(config.runtimeConfig))) }
        }.getOrElse { error ->
            LocalProxyFrontendStartResult(
                state = LocalProxyFrontendState(frontend.type, LocalProxyFrontendStatus.FAILED),
                errorCode = error.javaClass.simpleName,
            )
        }
        logFrontendStartResult(result)
        if (result.state.status != LocalProxyFrontendStatus.RUNNING) {
            handleFrontendStartFailure(frontend, result, wasRunning = false, port = config.port)
            return
        }
        if (saveConfig) {
            saveLastConfig(config.port, config.runtimeConfig, config.poolSize, frontend.type)
        }
        if (allowTileConfirmation) ProxyTileStartPolicy.confirmSuccessfulStart(this)
        speedSampler.reset()
        activeWidgetLink = WidgetProxyDelivery.endpoint(frontend.type, config)
        _isRunning.value = true
        ProxyRuntimeState.update { it.copy(serviceStatus = ProxyServiceStatus.RUNNING) }
        startMetricsLoop()
        updateNotification(force = true)
    }

    private fun stopNativeOnly() {
        val exported = currentFrontend.stop()
        if (!exported.isNullOrBlank()) {
            AdaptiveRouteStatsRepository(
                getSharedPreferences(PREFS, Context.MODE_PRIVATE),
            ).mergeFromNative(exported)
        }
    }

    private fun stopProxy() {
        startupWakeLock.releaseCurrent()
        metricsJob?.cancel()
        metricsJob = null
        runCatching { stopNativeOnly() }
        PersistentLogStore.flushAsync()
        activeWidgetLink = null
        _isRunning.value = false
        ProxyRuntimeState.reset()
        stopForegroundServiceNotification()
    }

    private fun startMetricsLoop() {
        metricsJob?.cancel()
        metricsJob = serviceScope.launch(Dispatchers.IO) {
            val polling = ProxyMetricsPolling()
            val immediateDemand = MutableStateFlow(true)
            val demandWatcher = launch {
                combine(displayInteractive(), ProxyRuntimeState.metricsSubscriberCount) { interactive, subscribers ->
                    interactive || subscribers > 0
                }.collect { immediateDemand.value = it }
            }
            var lastBytesUp: Long? = null
            var lastBytesDown: Long? = null
            var lastBytesAtMs: Long? = null
            while (isActive && _isRunning.value) {
                polling.interval(immediateDemand.value).awaitSample(immediateDemand)
                if (!isActive || !_isRunning.value) break
                val runtime = readRuntimeMetrics(currentFrontend.type)
                if (!isActive || !_isRunning.value) break
                polling.observe(
                    ProxyMetricsActivity(
                        running = runtime.running,
                        mode = runtime.mode,
                        route = runtime.currentRouteKind,
                        transport = runtime.transportType,
                        generation = runtime.policyGeneration,
                        activeConnections = runtime.activeConnections,
                        totalConnections = runtime.totalConnections,
                        bytesUp = runtime.bytesUp,
                        bytesDown = runtime.bytesDown,
                        lastError = runtime.lastError,
                    ),
                )
                // Use real elapsed time across sleep and sampling changes for both signals.
                val now = SystemClock.elapsedRealtime()
                runCatching {
                    val prevUp = lastBytesUp
                    val prevDown = lastBytesDown
                    val prevAt = lastBytesAtMs
                    if (prevUp != null && prevDown != null && prevAt != null) {
                        val dt = now - prevAt
                        val upDelta = (runtime.bytesUp - prevUp).coerceAtLeast(0L)
                        val downDelta = (runtime.bytesDown - prevDown).coerceAtLeast(0L)
                        if (isMetricsTransferBurst(upDelta, dt)) {
                            AppLogger.i(
                                context = this@ProxyService,
                                category = AppLogCategory.TG,
                                message = "TG_LARGE_UPLOAD_DETECTED",
                                details = mapOf(
                                    "bytes" to upDelta.toString(),
                                    "durationMs" to dt.toString(),
                                ),
                            )
                        }
                        if (isMetricsTransferBurst(downDelta, dt)) {
                            AppLogger.i(
                                context = this@ProxyService,
                                category = AppLogCategory.TG,
                                message = "TG_LARGE_DOWNLOAD_DETECTED",
                                details = mapOf(
                                    "bytes" to downDelta.toString(),
                                    "durationMs" to dt.toString(),
                                ),
                            )
                        }
                    }
                    lastBytesUp = runtime.bytesUp
                    lastBytesDown = runtime.bytesDown
                    lastBytesAtMs = now
                }
                val (downBps, upBps) = speedSampler.sample(runtime, nowMs = now)
                val previousRoute = ProxyRuntimeState.uiMetrics.value.runtime.currentRouteKind
                val confirmedRouteChanged = runtime.currentRouteKind.isNotBlank() &&
                    runtime.currentRouteKind != previousRoute
                ProxyRuntimeState.recordSample(runtime, downBps, upBps)
                launch(Dispatchers.Main) {
                    // Show a newly connected backend promptly; regular speed/status
                    // refreshes remain throttled by ProxyNotificationUpdateGate.
                    updateNotification(force = confirmedRouteChanged)
                }
            }
            demandWatcher.cancel()
        }
    }

    /** The receiver exists only for a running metrics loop; registration failures keep fast sampling. */
    private fun displayInteractive(): Flow<Boolean> = callbackFlow {
        val power = getSystemService(PowerManager::class.java)
        fun publish() {
            trySend(runCatching { power?.isInteractive ?: true }.getOrDefault(true))
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == Intent.ACTION_SCREEN_ON || intent.action == Intent.ACTION_SCREEN_OFF) publish()
            }
        }
        val registered = runCatching {
            ContextCompat.registerReceiver(
                this@ProxyService, receiver,
                IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) },
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }.isSuccess
        if (registered) publish() else trySend(true)
        awaitClose {
            if (registered) runCatching { unregisterReceiver(receiver) }
        }
    }

    private fun readRuntimeMetrics(frontendType: LocalProxyFrontendType): ProxyRuntimeMetrics {
        return when (frontendType) {
            LocalProxyFrontendType.SOCKS5 -> {
                val status = NativeProxy.getProxyStatus()
                ProxyRuntimeMetrics.parseStatus(status) ?: ProxyRuntimeMetrics(running = true)
            }
            LocalProxyFrontendType.MTPROTO_EXPERIMENTAL -> {
                val status = NativeProxy.getMtProtoProxyStatus()
                status
                    ?.let { MtProtoNativeStatus.parse(it) }
                    ?.let(ProxyRuntimeMetrics::fromMtProtoStatus)
                    ?: ProxyRuntimeMetrics(running = true, mode = "mtproto")
            }
        }
    }

    private fun notificationSnapshot(): ProxyNotificationSnapshot {
        val prefs = NotificationPreferences.load(this)
        val ui = ProxyRuntimeState.uiMetrics.value
        return ProxyNotificationSnapshot(
            title = getString(R.string.app_name),
            contentText = notificationContentText(prefs, ui),
            expandedText = notificationExpandedText(prefs, ui),
            displayMode = prefs.displayMode,
            actionsEnabled = prefs.notificationActionsEnabled,
            proxyRunning = _isRunning.value,
        )
    }

    private fun buildNotification(
        snapshot: ProxyNotificationSnapshot,
        startedAtMillis: Long,
    ): android.app.Notification {
        return ProxyNotificationBuilder.build(
            context = this,
            displayMode = snapshot.displayMode,
            notificationActionsEnabled = snapshot.actionsEnabled,
            title = snapshot.title,
            contentText = snapshot.contentText,
            expandedText = snapshot.expandedText,
            startedAtMillis = startedAtMillis,
            contentIntent = openAppPendingIntent(),
            actions = buildActions(),
        )
    }

    @Synchronized
    private fun updateNotification(force: Boolean = false) {
        if (!foregroundNotificationActive) return
        val snapshot = notificationSnapshot()
        val elapsedTimeMillis = SystemClock.elapsedRealtime()
        if (!notificationUpdateGate.shouldPublish(snapshot, elapsedTimeMillis, force)) return
        val startedAtMillis = notificationUpdateGate.startedAtMillis ?: return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(snapshot, startedAtMillis))
        notificationUpdateGate.onPublished(snapshot, elapsedTimeMillis)
    }

    private fun notificationContentText(
        prefs: NotificationPreferences,
        ui: ProxyUiMetrics,
    ): String {
        val status = when (ui.serviceStatus) {
            ProxyServiceStatus.STOPPED -> getString(R.string.notification_status_stopped)
            ProxyServiceStatus.STARTING -> getString(R.string.notification_status_starting)
            ProxyServiceStatus.RECONNECTING -> getString(R.string.notification_status_reconnecting)
            ProxyServiceStatus.ERROR -> getString(R.string.notification_status_error)
            ProxyServiceStatus.RUNNING -> getString(
                R.string.notification_status_connected,
                ui.runtime.modeLabel(this),
                ui.runtime.routeLabel(this),
            )
        }
        // Show the applied priority immediately, without claiming an already
        // established MTProto session switched its actual transport.
        val configured = ui.configuredRouteKind.takeIf {
            ui.serviceStatus == ProxyServiceStatus.RUNNING && it.isNotBlank()
        }?.let { route ->
            getString(
                R.string.notification_configured_priority,
                RouteDisplayNames.routeLabel(this, route),
            )
        }
        val statusWithPriority = if (configured == null) status else "$status · $configured"
        if (!prefs.showMetricsInNotification || prefs.displayMode == NotificationDisplayMode.MINIMAL) {
            return statusWithPriority
        }
        if (ui.serviceStatus != ProxyServiceStatus.RUNNING) {
            return statusWithPriority
        }
        val speed = when (prefs.displayMode) {
            NotificationDisplayMode.COMPACT ->
                ConnectionMetricsFormatter.formatSpeedPairCompact(
                    ui.downloadBps,
                    ui.uploadBps,
                    getString(R.string.metrics_idle),
                )
            else ->
                ConnectionMetricsFormatter.formatSpeedPair(
                    ui.downloadBps,
                    ui.uploadBps,
                    getString(R.string.metrics_idle),
                )
        }
        return "$statusWithPriority · $speed"
    }

    private fun notificationExpandedText(
        prefs: NotificationPreferences,
        ui: ProxyUiMetrics,
    ): String? {
        if (prefs.displayMode != NotificationDisplayMode.NORMAL || !prefs.showMetricsInNotification) {
            return null
        }
        if (ui.serviceStatus != ProxyServiceStatus.RUNNING) {
            return null
        }
        val lines = mutableListOf<String>()
        lines += getString(R.string.notification_line_mode, ui.runtime.modeLabel(this))
        lines += getString(R.string.notification_line_route, ui.runtime.routeLabel(this))
        if (ui.configuredRouteKind.isNotBlank()) {
            lines += getString(
                R.string.notification_configured_priority,
                RouteDisplayNames.routeLabel(this, ui.configuredRouteKind),
            )
        }
        val speed = ConnectionMetricsFormatter.formatSpeedPair(
            ui.downloadBps,
            ui.uploadBps,
            getString(R.string.metrics_idle),
        )
        lines += getString(R.string.notification_line_speed, speed)
        if (ui.runtime.mode == "mtproto") {
            lines += getString(
                R.string.notification_line_connect_time,
                ConnectionMetricsFormatter.formatLatency(ui.runtime.lastConnectTimeMs),
            )
        } else {
            lines += getString(
                R.string.notification_line_latency,
                ConnectionMetricsFormatter.formatLatency(ui.runtime.lastLatencyMs),
            )
        }
        lines += getString(R.string.notification_line_connections, ui.runtime.activeConnections)
        if (ui.runtime.lastError.isNotBlank()) {
            lines += getString(R.string.notification_line_last_error, ui.runtime.lastError)
        }
        return lines.joinToString("\n")
    }

    private fun buildActions(): List<NotificationCompat.Action> {
        val actions = mutableListOf<NotificationCompat.Action>()
        if (_isRunning.value) {
            actions += action(
                requestCode = 10,
                title = getString(R.string.notification_action_stop),
                action = ACTION_STOP,
            )
            actions += action(
                requestCode = 11,
                title = getString(R.string.notification_action_reconnect),
                action = ACTION_RECONNECT,
            )
        } else {
            actions += action(
                requestCode = 12,
                title = getString(R.string.notification_action_start),
                action = ACTION_START,
            )
        }
        actions += openAppAction()
        return actions
    }

    private fun action(requestCode: Int, title: String, action: String): NotificationCompat.Action {
        val intent = Intent(this, ProxyService::class.java).apply { this.action = action }
        val pending = PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Action.Builder(0, title, pending).build()
    }

    private fun openAppAction(): NotificationCompat.Action {
        return NotificationCompat.Action.Builder(
            0,
            getString(R.string.notification_action_open),
            openAppPendingIntent(),
        ).build()
    }

    private fun openAppPendingIntent(): PendingIntent {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_OPEN_STATUS, true)
        }
        return PendingIntent.getActivity(
            this,
            20,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun logAction(action: String) {
        AppLogger.i(
            context = this,
            category = AppLogCategory.APP,
            message = "NOTIFICATION_ACTION action=$action",
        )
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return
        }
        val manager = getSystemService(NotificationManager::class.java) ?: return
        migrateLegacyNotificationChannels(manager)
        val status = NotificationChannel(
            CHANNEL_STATUS_ID,
            getString(R.string.notification_channel_status),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel_status_desc)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
        }
        val alerts = NotificationChannel(
            CHANNEL_ALERTS_ID,
            getString(R.string.notification_channel_alerts),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = getString(R.string.notification_channel_alerts_desc)
        }
        manager.createNotificationChannel(status)
        manager.createNotificationChannel(alerts)
    }

    private fun migrateLegacyNotificationChannels(manager: NotificationManager) {
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_NOTIFICATION_CHANNELS_MIGRATED, false)) {
            return
        }
        LEGACY_CHANNEL_IDS.forEach { manager.deleteNotificationChannel(it) }
        LEGACY_NOTIFICATION_IDS.forEach { manager.cancel(it) }
        manager.cancelAll()
        prefs.edit().putBoolean(KEY_NOTIFICATION_CHANNELS_MIGRATED, true).apply()
        Log.i(
            "TgWsProxy",
            "Migrated notification channels to $CHANNEL_STATUS_ID (removed legacy MIUI cache)",
        )
    }

    private fun createStartupWakeLockHandle(): ProxyStartupWakeLock.Handle? {
        val powerManager = getSystemService(PowerManager::class.java) ?: return null
        val wakeLock = powerManager.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "TgWsProxy::ServiceWakeLock")
        wakeLock.setReferenceCounted(false)
        return object : ProxyStartupWakeLock.Handle {
            override fun acquire(timeoutMs: Long) = wakeLock.acquire(timeoutMs)
            override fun release() = wakeLock.release()
        }
    }

    override fun onDestroy() {
        tilePublicationJob?.cancel()
        commandScope.cancel()
        startupWakeLock.close()
        networkChangeMonitor.stop()
        networkRecoveryGeneration.incrementAndGet()
        metricsJob?.cancel()
        if (_isRunning.value) {
            runCatching { stopNativeOnly() }
        }
        activeWidgetLink = null
        _isRunning.value = false
        ProxyRuntimeState.reset()
        ProxyQuickSettingsTileService.requestStatePublication(this)
        commandDispatcher.close()
        PersistentLogStore.flushAsync()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
