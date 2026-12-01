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
        assertTrue(ProxyServiceCommand.RESTORE.restartAfterProcessDeath)
        assertNull(ProxyServiceCommand.resolve(true, null))
        assertNull(ProxyServiceCommand.resolve(true, "unknown"))
    }

    @Test
    fun startReconnectAndReconfigureRemainSticky() {
        val commands = mapOf(
            ProxyService.ACTION_START to ProxyServiceCommand.START,
            ProxyService.ACTION_RECONNECT to ProxyServiceCommand.RECONNECT,
            ProxyService.ACTION_RECONFIGURE to ProxyServiceCommand.RECONFIGURE,
        )
        commands.forEach { (action, command) ->
            assertEquals(command, ProxyServiceCommand.resolve(true, action))
            assertTrue(command.restartAfterProcessDeath)
        }
    }

    @Test
    fun explicitStopDoesNotRequestSystemRestart() {
        assertEquals(ProxyServiceCommand.STOP, ProxyServiceCommand.resolve(true, ProxyService.ACTION_STOP))
        assertFalse(ProxyServiceCommand.STOP.restartAfterProcessDeath)
    }
}
