package com.amurcanov.tgwsproxy

import org.junit.Assert.assertEquals
import org.junit.Test

class QuickSettingsTileMigrationTest {
    @Test fun currentTileAndLegacyRemainSeparatePublicationTargets() {
        val current = "com.amurcanov.tgwsproxy.ProxyQuickSettingsTileV2Service"
        val legacy = "com.amurcanov.tgwsproxy.ProxyQuickSettingsTileService"
        assertEquals(current, ProxyTileComponents.current.name)
        assertEquals(listOf(current, legacy), ProxyTileComponents.publicationTargets.map { it.name })
    }
}
