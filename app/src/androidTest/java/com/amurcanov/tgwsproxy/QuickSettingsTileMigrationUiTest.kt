package com.amurcanov.tgwsproxy

import android.content.ComponentName
import android.content.pm.PackageManager
import android.service.quicksettings.TileService
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuickSettingsTileMigrationUiTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun label(id: Int) = context.getString(id)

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
