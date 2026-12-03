package com.amurcanov.tgwsproxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProxyServiceCommandTest {
    @Test
    fun nullSystemIntentRestoresServiceButEmptyExplicitIntentDoesNot() {
        assertEquals(ProxyServiceCommand.RESTORE, ProxyServiceCommand.resolve(false, null))
        assertTrue(ProxyServiceCommand.RESTORE.restartRequested(false))
        assertNull(ProxyServiceCommand.resolve(true, null))
        assertNull(ProxyServiceCommand.resolve(true, "unknown"))
    }

    @Test
    fun startAndReconnectRequestStickyRestart() {
        val commands = mapOf(
            ProxyService.ACTION_START to ProxyServiceCommand.START,
            ProxyService.ACTION_RECONNECT to ProxyServiceCommand.RECONNECT,
        )
        commands.forEach { (action, command) ->
            assertEquals(command, ProxyServiceCommand.resolve(true, action))
            assertTrue(command.restartRequested(false))
        }
    }

    @Test
    fun explicitStopDoesNotRequestSystemRestart() {
        assertEquals(ProxyServiceCommand.STOP, ProxyServiceCommand.resolve(true, ProxyService.ACTION_STOP))
        assertFalse(ProxyServiceCommand.STOP.restartRequested(true))
    }

    @Test
    fun queuedReconfigurePreservesExplicitStop() {
        val reconfigure = requireNotNull(ProxyServiceCommand.resolve(true, ProxyService.ACTION_RECONFIGURE))
        assertEquals(ProxyServiceCommand.RECONFIGURE, reconfigure)
        val stopped = ProxyServiceCommand.STOP.restartRequested(true)
        assertFalse(reconfigure.restartRequested(stopped))
        assertTrue(reconfigure.restartRequested(true))
    }
}
