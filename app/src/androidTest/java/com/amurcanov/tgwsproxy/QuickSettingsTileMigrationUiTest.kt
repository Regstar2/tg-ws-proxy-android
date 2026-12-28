package com.amurcanov.tgwsproxy

import android.content.ComponentName
import android.content.pm.PackageManager
import android.service.quicksettings.TileService
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuickSettingsTileMigrationUiTest {
    private val compose = createComposeRule()
    @get:Rule val rules: RuleChain = RuleChain.outerRule(ForegroundComposeHostRule()).around(compose)

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun label(id: Int) = context.getString(id)

    @Test fun addActionWaitsForAnExplicitTapAndReflectsSystemResult() {
        var requests = 0
        compose.setContent {
            MaterialTheme {
                QuickSettingsTileSettingsSection(canRequestAdd = true) { _, complete ->
                    requests += 1
                    complete(QuickSettingsAddOutcome.ALREADY_ADDED)
                }
            }
        }
        compose.runOnIdle { assertEquals(0, requests) }
        compose.onNodeWithText(label(R.string.quick_tile_manual_add)).assertDoesNotExist()
        compose.onNodeWithText(label(R.string.quick_tile_manual_remove)).assertDoesNotExist()
        compose.onNodeWithText(label(R.string.quick_tile_add_action)).performClick()
        compose.onNodeWithText(label(R.string.quick_tile_already_added)).assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, requests) }
    }

    @Test fun olderAndroidShowsManualEditorOnlyAfterAddIsTapped() {
        compose.setContent {
            MaterialTheme {
                QuickSettingsTileSettingsSection(canRequestAdd = false) { _, _ ->
                    error("Must not request a system Add dialog on this path")
                }
            }
        }
        compose.onNodeWithText(label(R.string.quick_tile_manual_add)).assertDoesNotExist()
        compose.onNodeWithText(label(R.string.quick_tile_add_action)).performClick()
        compose.onNodeWithText(label(R.string.quick_tile_manual_add)).assertIsDisplayed()
    }

    @Test fun removalOnlyShowsItsEditorStep() {
        compose.setContent {
            MaterialTheme {
                QuickSettingsTileSettingsSection(canRequestAdd = true) { _, _ ->
                    error("Remove must not dispatch the platform Add action")
                }
            }
        }
        compose.onNodeWithText(label(R.string.quick_tile_manual_remove)).assertDoesNotExist()
        compose.onNodeWithText(label(R.string.quick_tile_remove_action)).performClick()
        compose.onNodeWithText(label(R.string.quick_tile_manual_remove)).assertIsDisplayed()
        compose.onNodeWithText(label(R.string.quick_tile_added)).assertDoesNotExist()
    }

    @Test fun manifestPreservesLegacyAndRegistersTheNewTileWithDistinctLabels() {
        val pm = context.packageManager
        val current = ProxyTileComponents.currentComponent(context)
        assertEquals(context.packageName, current.packageName)
        assertEquals(ProxyQuickSettingsTileV2Service::class.java.name, current.className)
        val old = ComponentName(context, ProxyQuickSettingsTileService::class.java)
        @Suppress("DEPRECATION")
        val definitions = listOf(current, old).map { pm.getServiceInfo(it, PackageManager.GET_META_DATA) }
        for (service in definitions) {
            assertTrue(service.enabled && service.exported)
            assertEquals("android.permission.BIND_QUICK_SETTINGS_TILE", service.permission)
            assertTrue(service.metaData.getBoolean(TileService.META_DATA_ACTIVE_TILE))
            assertTrue(service.metaData.getBoolean(TileService.META_DATA_TOGGLEABLE_TILE))
        }
        assertEquals(label(R.string.quick_tile_title), definitions[0].loadLabel(pm).toString())
        assertEquals(label(R.string.quick_tile_legacy_title), definitions[1].loadLabel(pm).toString())
    }
}
