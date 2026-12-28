package com.amurcanov.tgwsproxy

import android.app.StatusBarManager
import org.junit.Assert.assertEquals
import org.junit.Test

class QuickSettingsTileMigrationTest {
    @Test fun newTileIsTheAddTargetAndLegacyClassRemainsASeparatePublicationTarget() {
        val current = "com.amurcanov.tgwsproxy.ProxyQuickSettingsTileV2Service"
        val legacy = "com.amurcanov.tgwsproxy.ProxyQuickSettingsTileService"
        assertEquals(current, ProxyTileComponents.current.name)
        assertEquals(listOf(current, legacy), ProxyTileComponents.publicationTargets.map { it.name })
    }

    @Test fun onlySuccessfulSystemCallbacksAreReportedAsAdded() {
        assertEquals(QuickSettingsAddOutcome.ADDED,
            quickSettingsAddOutcome(StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED))
        assertEquals(QuickSettingsAddOutcome.ALREADY_ADDED,
            quickSettingsAddOutcome(StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED))
        assertEquals(QuickSettingsAddOutcome.NOT_ADDED,
            quickSettingsAddOutcome(StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED))
        assertEquals(QuickSettingsAddOutcome.MANUAL,
            quickSettingsAddOutcome(StatusBarManager.TILE_ADD_REQUEST_ERROR_NO_STATUS_BAR_SERVICE))
    }
}
