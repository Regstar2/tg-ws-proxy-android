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

    @Test fun removeOnlyShowsTheEditorStepAndIgnoresAStaleAddCallback() {
        val actions = QuickSettingsTileActions()
        val messages = mutableListOf<Int?>()
        var complete: ((QuickSettingsAddOutcome) -> Unit)? = null
        actions.add(true, { messages += it }) { complete = it }
        assertEquals(listOf<Int?>(null), messages)
        actions.remove({ messages += it })
        requireNotNull(complete)(QuickSettingsAddOutcome.ADDED)
        assertEquals(listOf(null, R.string.quick_tile_manual_remove), messages)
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
