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

    @Test fun androidWithoutSystemAddShowsManualDirectionsOnlyAfterTheTap() {
        val actions = QuickSettingsTileActions()
        val messages = mutableListOf<Int?>()
        actions.add(false, { messages += it }) { error("No platform call on older Android") }
        assertEquals(listOf(R.string.quick_tile_manual_add), messages)
    }

    @Test fun olderAddCallbackCannotOverwriteTheMostRecentAddResult() {
        val actions = QuickSettingsTileActions()
        val messages = mutableListOf<Int?>()
        val callbacks = mutableListOf<(QuickSettingsAddOutcome) -> Unit>()
        repeat(2) { actions.add(true, { messages += it }) { callbacks += it } }
        callbacks[1](QuickSettingsAddOutcome.ALREADY_ADDED)
        callbacks[0](QuickSettingsAddOutcome.NOT_ADDED)
        assertEquals(listOf(null, null, R.string.quick_tile_already_added), messages)
    }

    @Test fun acceptedAddStillReportsTheActualSystemResult() {
        val actions = QuickSettingsTileActions()
        val messages = mutableListOf<Int?>()
        actions.add(true, { messages += it }) { complete -> complete(QuickSettingsAddOutcome.ALREADY_ADDED) }
        assertEquals(listOf(null, R.string.quick_tile_already_added), messages)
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
