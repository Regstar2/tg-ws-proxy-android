package com.amurcanov.tgwsproxy

import android.service.quicksettings.Tile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class ProxyQuickSettingsTileTest {
    private fun socks(runtime: String = "@network_profile_type=wifi,@route_cf_proxy_ws=1") =
        ProxySavedConfig(
            frontendType = LocalProxyFrontendType.SOCKS5,
            port = 1443,
            runtimeConfig = runtime,
            poolSize = 4,
        )

    private fun assertTileState(
        status: ProxyServiceStatus,
        running: Boolean,
        action: ProxyTileClickAction,
        active: Boolean,
        transitioning: Boolean,
        preparingStart: Boolean = false,
        stopping: Boolean = false,
    ) {
        val state = ProxyTileStateMapper.resolve(status, running, preparingStart, stopping)
        assertEquals(action, state.clickAction)
        assertEquals(active, state.active)
        assertEquals(transitioning, state.transitioning)
    }

    @Test
    fun confirmedRunningAndStoppedStatesChooseMatchingClickActions() {
        assertTileState(
            ProxyServiceStatus.RUNNING, true,
            ProxyTileClickAction.STOP, active = true, transitioning = false,
        )
        assertTileState(
            ProxyServiceStatus.STOPPED, false,
            ProxyTileClickAction.START, active = false, transitioning = false,
        )
        assertTileState(
            ProxyServiceStatus.ERROR, false,
            ProxyTileClickAction.START, active = false, transitioning = false,
        )
    }

    @Test
    fun mismatchedRunningAndStatusNeverDispatchStopFromInactiveTile() {
        listOf(
            ProxyServiceStatus.STOPPED,
            ProxyServiceStatus.STARTING,
            ProxyServiceStatus.ERROR,
        ).forEach { status ->
            assertTileState(
                status, true,
                ProxyTileClickAction.NONE, active = false, transitioning = true,
            )
        }
        assertTileState(
            ProxyServiceStatus.RUNNING, false,
            ProxyTileClickAction.NONE, active = false, transitioning = true,
        )
    }

    @Test
    fun startIsNotClickableAndReconnectCanOnlyBeStopped() {
        assertTileState(
            ProxyServiceStatus.STOPPED, false,
            ProxyTileClickAction.NONE, active = false, transitioning = true,
            preparingStart = true,
        )
        assertTileState(
            ProxyServiceStatus.STARTING, false,
            ProxyTileClickAction.NONE, active = false, transitioning = true,
        )
        assertTileState(
            ProxyServiceStatus.RECONNECTING, true,
            ProxyTileClickAction.STOP, active = false, transitioning = true,
        )
        assertTileState(
            ProxyServiceStatus.RECONNECTING, false,
            ProxyTileClickAction.STOP, active = false, transitioning = true,
        )
    }

    @Test
    fun requestedStopBlocksTapsButKeepsAConfirmedRunningProxyHighlighted() {
        assertTileState(
            ProxyServiceStatus.RUNNING, true,
            ProxyTileClickAction.NONE, active = true, transitioning = true,
            stopping = true,
        )
        assertTileState(
            ProxyServiceStatus.STOPPED, false,
            ProxyTileClickAction.START, active = false, transitioning = false,
        )
        assertTileState(
            ProxyServiceStatus.ERROR, false,
            ProxyTileClickAction.START, active = false, transitioning = false,
        )
    }

    @Test
    fun tapDecisionRefusesOutdatedSystemUiState() {
        val running = ProxyTileStateMapper.resolve(ProxyServiceStatus.RUNNING, true)
        val stopped = ProxyTileStateMapper.resolve(ProxyServiceStatus.STOPPED, false)
        val inconsistent = ProxyTileStateMapper.resolve(ProxyServiceStatus.STOPPED, true)
        assertEquals(ProxyTileClickAction.STOP, ProxyTileStateMapper.actionForTap(running, true, running.clickAction))
        assertEquals(ProxyTileClickAction.START, ProxyTileStateMapper.actionForTap(stopped, false, stopped.clickAction))
        assertEquals(ProxyTileClickAction.NONE, ProxyTileStateMapper.actionForTap(running, false, running.clickAction))
        assertEquals(ProxyTileClickAction.NONE, ProxyTileStateMapper.actionForTap(stopped, true, stopped.clickAction))
        assertEquals(ProxyTileClickAction.STOP, ProxyTileStateMapper.actionForTap(running, null, running.clickAction))
        assertEquals(ProxyTileClickAction.NONE, ProxyTileStateMapper.actionForTap(inconsistent, false, inconsistent.clickAction))
    }

    @Test
    fun reconnectCancelNeverStartsStoppedServiceOrQueuesTwoStops() {
        for (running in listOf(false, true)) {
            val reconnect = ProxyTileStateMapper.resolve(ProxyServiceStatus.RECONNECTING, running)
            assertFalse(reconnect.active)
            assertEquals(ProxyTileClickAction.STOP, ProxyTileStateMapper.actionForTap(
                reconnect, false, ProxyTileClickAction.STOP))
            assertEquals(ProxyTileClickAction.NONE, ProxyTileStateMapper.actionForTap(
                reconnect, false, ProxyTileClickAction.START))
            assertEquals(ProxyTileClickAction.NONE,
                ProxyTileStateMapper.resolve(ProxyServiceStatus.RECONNECTING, running, stopping = true).clickAction)
        }
        val stopped = ProxyTileStateMapper.resolve(ProxyServiceStatus.STOPPED, false)
        assertEquals(ProxyTileClickAction.NONE, ProxyTileStateMapper.actionForTap(
            stopped, false, ProxyTileClickAction.STOP))
        assertEquals(ProxyTileClickAction.START, ProxyTileStateMapper.actionForTap(stopped, false, null))
    }

    @Test
    fun xiaomiDeliversRealTapsWithoutATileObjectOrInstancePublication() {
        val stopped = ProxyTileStateMapper.resolve(ProxyServiceStatus.STOPPED, false)
        val running = ProxyTileStateMapper.resolve(ProxyServiceStatus.RUNNING, true)
        val preparing = ProxyTileStateMapper.resolve(ProxyServiceStatus.STARTING, false)
        val reconnecting = ProxyTileStateMapper.resolve(ProxyServiceStatus.RECONNECTING, false)
        assertEquals(ProxyTileClickAction.START, ProxyTileStateMapper.actionForTap(stopped, null, null))
        assertEquals(ProxyTileClickAction.STOP, ProxyTileStateMapper.actionForTap(running, null, null))
        assertEquals(ProxyTileClickAction.NONE, ProxyTileStateMapper.actionForTap(preparing, null, null))
        assertEquals(ProxyTileClickAction.NONE, ProxyTileStateMapper.actionForTap(reconnecting, null, null))
        // Still reject a known stale/mismatched paint, even if a click arrives after an external stop.
        assertEquals(ProxyTileClickAction.NONE, ProxyTileStateMapper.actionForTap(stopped, true, null))
    }

    @Test
    fun delayedStatusEventsDoNotInvertTileActionDuringStartOrStop() {
        val states = listOf(
            Triple(ProxyServiceStatus.STOPPED, false, ProxyTileClickAction.START),
            Triple(ProxyServiceStatus.STARTING, false, ProxyTileClickAction.NONE),
            Triple(ProxyServiceStatus.STARTING, true, ProxyTileClickAction.NONE),
            Triple(ProxyServiceStatus.RUNNING, true, ProxyTileClickAction.STOP),
            Triple(ProxyServiceStatus.RUNNING, false, ProxyTileClickAction.NONE),
            Triple(ProxyServiceStatus.STOPPED, false, ProxyTileClickAction.START),
        )
        states.forEach { (status, running, expectedAction) ->
            assertEquals(expectedAction, ProxyTileStateMapper.resolve(status, running).clickAction)
        }
    }

    @Test
    fun reopeningQuickSettingsRecomputesStateInsteadOfReusingOldColor() {
        val initiallyActive = ProxyTileStateMapper.resolve(ProxyServiceStatus.RUNNING, true)
        assertTrue(initiallyActive.active)
        val stoppedWhileShadeClosed = ProxyTileStateMapper.resolve(ProxyServiceStatus.STOPPED, false)
        assertFalse(stoppedWhileShadeClosed.active)
        assertEquals(ProxyTileClickAction.START, stoppedWhileShadeClosed.clickAction)
        val restartedWhileShadeClosed = ProxyTileStateMapper.resolve(ProxyServiceStatus.RUNNING, true)
        assertTrue(restartedWhileShadeClosed.active)
        assertEquals(ProxyTileClickAction.STOP, restartedWhileShadeClosed.clickAction)
    }

    @Test
    fun firstUseRequiresOneSuccessfulAppStart() {
        var rebuildCalls = 0
        val check = ProxyTileStartPolicy.evaluateFreshStart(false, null) {
            rebuildCalls++
            socks()
        }
        assertEquals(ProxyTileStartDecision.SETUP_REQUIRED, check.decision)
        assertNull(check.saved)
        assertEquals(0, rebuildCalls)
    }

    @Test
    fun eachTileStartUsesNewNetworkAndRouteConfigInsteadOfLastRuntime() {
        var current = "@network_profile_type=wifi,@route_cf_proxy_ws=1"
        var calls = 0
        fun click(): ProxyTileStartCheck = ProxyTileStartPolicy.evaluateFreshStart(true, null) {
            calls++
            socks(current)
        }

        val wifi = click()
        assertEquals(ProxyTileStartDecision.READY, wifi.decision)
        assertEquals("@network_profile_type=wifi,@route_cf_proxy_ws=1", wifi.saved?.runtimeConfig)

        current = "@network_profile_type=mobile,@route_awg_warp=1,@route_cf_proxy_ws=0"
        val mobile = click()
        assertEquals(ProxyTileStartDecision.READY, mobile.decision)
        assertEquals(current, mobile.saved?.runtimeConfig)
        assertEquals(2, calls)
        assertEquals("@network_profile_type=wifi,@route_cf_proxy_ws=1", wifi.saved?.runtimeConfig)
    }

    @Test
    fun changingPreferencesDoesNotRequireAnotherInAppStart() {
        val modified = socks("@network_profile_type=wifi,@preferred_route=direct_ws")
        val check = ProxyTileStartPolicy.evaluateFreshStart(true, null) { modified }
        assertEquals(ProxyTileStartDecision.READY, check.decision)
        assertEquals(modified, check.saved)
    }

    @Test
    fun missingOrInvalidRebuiltRuntimeNeverFallsBackToSavedIps() {
        val invalid = listOf<ProxySavedConfig?>(
            null,
            socks(""),
            socks().copy(port = 0),
            socks().copy(port = 65536),
            socks().copy(poolSize = 0),
        )
        invalid.forEach { value ->
            val check = ProxyTileStartPolicy.evaluateFreshStart(true, null) { value }
            assertEquals(ProxyTileStartDecision.SETUP_REQUIRED, check.decision)
            assertNull(check.saved)
        }
    }

    @Test
    fun validMtProtoIsAllowedWithRefreshedRuntime() {
        val config = MtProtoProxyConfig(
            port = 1443,
            secret = "0123456789abcdef0123456789abcdef",
        )
        val saved = socks("@network_profile_type=mobile").copy(
            frontendType = LocalProxyFrontendType.MTPROTO_EXPERIMENTAL,
        )
        val check = ProxyTileStartPolicy.evaluateFreshStart(true, config) { saved }
        assertEquals(ProxyTileStartDecision.READY, check.decision)
        assertEquals(saved, check.saved)
    }

    @Test
    fun mtProtoRejectsInvalidOrMismatchedSettings() {
        val config = MtProtoProxyConfig(
            port = 1443,
            secret = "0123456789abcdef0123456789abcdef",
        )
        val saved = socks().copy(frontendType = LocalProxyFrontendType.MTPROTO_EXPERIMENTAL)
        val badConfigs = listOf<MtProtoProxyConfig?>(
            null,
            config.copy(port = 1444),
            config.copy(secret = ""),
            config.copy(enabled = false),
            config.copy(experimentalAcknowledged = false),
        )
        badConfigs.forEach { value ->
            val check = ProxyTileStartPolicy.evaluateFreshStart(true, value) { saved }
            assertEquals(ProxyTileStartDecision.FRONTEND_INVALID, check.decision)
            assertNull(check.saved)
        }
    }

    @Test
    fun socks5DoesNotRequireMtProtoConfiguration() {
        val check = ProxyTileStartPolicy.evaluateFreshStart(true, null) {
            socks("@network_profile_type=mobile,@route_worker_ws=1")
        }
        assertEquals(ProxyTileStartDecision.READY, check.decision)
    }

    @Test
    fun delayedTileDeliveryKeepsGateAcrossRebindAndCannotBeCompletedByAnOlderCommand() {
        val gate = ProxyTileCommandGate()
        val start = requireNotNull(gate.begin(ProxyTileClickAction.START, 1000))
        assertEquals(start, gate.pending.value)
        assertNull(gate.begin(ProxyTileClickAction.START, 3000))
        assertTrue(gate.markDispatched(start, 3000))
        assertNull(gate.receive(start.id, ProxyTileClickAction.STOP, 3500))
        assertEquals(start, gate.receive(start.id, ProxyTileClickAction.START, 4000))
        assertNull(gate.receive(start.id, ProxyTileClickAction.START, 4100))
        assertNull(gate.begin(ProxyTileClickAction.STOP, 6000))
        gate.complete(start)
        val stop = requireNotNull(gate.begin(ProxyTileClickAction.STOP, 7000))
        gate.complete(start)
        assertEquals(stop, gate.pending.value)
        gate.complete(stop)
        assertNull(gate.begin(ProxyTileClickAction.START, 7100)) // fast duplicate after completion
        assertEquals(ProxyTileClickAction.START, gate.begin(ProxyTileClickAction.START, 7301)?.direction)
    }

    @Test
    fun undeliveredDispatchExpiresButSlowReceivedCommandRetainsItsToken() {
        val gate = ProxyTileCommandGate()
        val expired = requireNotNull(gate.begin(ProxyTileClickAction.START, 1000))
        assertTrue(gate.markDispatched(expired, 1000))
        gate.expireUndelivered(expired, 10999)
        assertEquals(expired, gate.pending.value)
        gate.expireUndelivered(expired, 11000)
        assertNull(gate.pending.value)

        val retry = requireNotNull(gate.begin(ProxyTileClickAction.START, 11200))
        assertTrue(gate.markDispatched(retry, 11200))
        assertNull(gate.receive(expired.id, expired.direction, 11300))
        assertEquals(retry, gate.receive(retry.id, retry.direction, 11301))
        gate.expireUndelivered(retry, 30000)
        assertEquals(retry, gate.pending.value)
        assertNull(gate.begin(ProxyTileClickAction.STOP, 30001))
        gate.complete(retry)
        assertNull(gate.pending.value)
    }

    @Test
    fun receiveRejectsExpiredCommandEvenBeforeWatchdogRuns() {
        val gate = ProxyTileCommandGate()
        val stop = requireNotNull(gate.begin(ProxyTileClickAction.STOP, 1000))
        assertTrue(gate.markDispatched(stop, 2000))
        assertNull(gate.receive(stop.id, stop.direction, 12000))
        assertNull(gate.pending.value)
    }

    @Test
    fun experimentTargetsBothFreshComponentsOnlyInTheExactFixturePackage() {
        val old = "com.amurcanov.tgwsproxy.ProxyQuickSettingsTileService"
        val matched = "io.github.regstar2.tgwsproxy.abismoke.auth.ProxyTileV2"
        val control = "com.amurcanov.tgwsproxy.ProxyTileV2Control"
        assertEquals(listOf(old), tilePublicationClassNames("io.github.regstar2.tgwsproxy", false))
        assertEquals(listOf(old), tilePublicationClassNames("io.github.regstar2.tgwsproxy", true))
        assertEquals(listOf(old), tilePublicationClassNames("io.github.regstar2.tgwsproxy.debug", true))
        assertEquals(listOf(old), tilePublicationClassNames("io.github.regstar2.tgwsproxy.abismoke.auth", false))
        assertEquals(listOf(old, matched, control),
            tilePublicationClassNames("io.github.regstar2.tgwsproxy.abismoke.auth", true))
    }

    @Test
    fun androidHighlightMatchesConfirmedRuntimeNotTheLastCommand() {
        fun paint(status: ProxyServiceStatus, running: Boolean, stopping: Boolean = false) =
            ProxyTileStateMapper.androidState(ProxyTileStateMapper.resolve(status, running, stopping = stopping))
        assertEquals(Tile.STATE_ACTIVE, paint(ProxyServiceStatus.RUNNING, true))
        assertEquals(Tile.STATE_ACTIVE, paint(ProxyServiceStatus.RUNNING, true, stopping = true))
        assertEquals(Tile.STATE_INACTIVE, paint(ProxyServiceStatus.STOPPED, false))
        assertEquals(Tile.STATE_UNAVAILABLE, paint(ProxyServiceStatus.STARTING, false))
        assertEquals(Tile.STATE_UNAVAILABLE, paint(ProxyServiceStatus.RUNNING, false))
        assertEquals(Tile.STATE_INACTIVE, paint(ProxyServiceStatus.RECONNECTING, true))
    }

    @Test
    fun publicationRetriesMissingTileButAKnownStopSupersedesOldActiveRetries() {
        val tasks = mutableListOf<Pair<Long, () -> Unit>>()
        val requests = mutableListOf<Pair<Int, Int>>()
        val publisher = ProxyTilePublicationRequests(
            schedule = { delay, task -> tasks += delay to task },
            requestListening = { state, attempt -> requests += state to attempt },
        )
        publisher.request(Tile.STATE_ACTIVE)
        tasks.removeAt(0).second()
        publisher.request(Tile.STATE_INACTIVE)
        publisher.request(Tile.STATE_INACTIVE)
        tasks.sortedBy { it.first }.forEach { it.second() }
        assertEquals(listOf(Tile.STATE_ACTIVE to 1, Tile.STATE_INACTIVE to 1,
            Tile.STATE_INACTIVE to 2, Tile.STATE_INACTIVE to 3), requests)
    }

    @Test
    fun aMatchingSubmissionCancelsUnnecessaryListeningRetries() {
        val callbacks = mutableListOf<() -> Unit>()
        val requests = mutableListOf<Int>()
        val publisher = ProxyTilePublicationRequests(
            schedule = { _, task -> callbacks += task },
            requestListening = { _, attempt -> requests += attempt },
        )
        publisher.request(Tile.STATE_ACTIVE)
        callbacks[0]()
        publisher.submitted(Tile.STATE_INACTIVE)
        callbacks[1]()
        publisher.submitted(Tile.STATE_ACTIVE)
        callbacks[2]()
        assertEquals(listOf(1, 2), requests)
    }

    @Test
    fun listeningTileFollowsExternalStartAndStopWithoutAPendingTileTap() = runBlocking {
        val ui = MutableStateFlow(ProxyUiMetrics())
        val running = MutableStateFlow(false)
        val gate = ProxyTileCommandGate()
        val states = Channel<ProxyTileState>(Channel.UNLIMITED)
        val listener = launch(start = CoroutineStart.UNDISPATCHED) {
            tileLifecycleChanges(ui, running, gate.pending).collect {
                states.send(ProxyTileStateMapper.resolve(ui.value.serviceStatus, running.value))
            }
        }
        suspend fun expect(want: ProxyTileClickAction) = withTimeout(2000) {
            var state = states.receive()
            while (state.clickAction != want) { state = states.receive() }
            assertEquals(want == ProxyTileClickAction.STOP, state.active)
        }
        try {
            expect(ProxyTileClickAction.START)
            ui.value = ProxyUiMetrics(serviceStatus = ProxyServiceStatus.STARTING)
            expect(ProxyTileClickAction.NONE)
            running.value = true
            ui.value = ProxyUiMetrics(serviceStatus = ProxyServiceStatus.RUNNING)
            expect(ProxyTileClickAction.STOP)
            running.value = false
            ui.value = ProxyUiMetrics(serviceStatus = ProxyServiceStatus.STOPPED)
            expect(ProxyTileClickAction.START)
            assertNull(gate.pending.value)
        } finally { listener.cancel() }
    }
}
