package com.amurcanov.tgwsproxy

import android.content.Context
import android.content.ContextWrapper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WidgetInstanceStoreTest {
    @Test fun outOfOrderPinConfirmationsAndDuplicateClientsAreIndependent() {
        // Use the test APK's preferences, never those of the installed app.
        val tests = InstrumentationRegistry.getInstrumentation().context
        val context = object : ContextWrapper(tests) {
            override fun getSharedPreferences(name: String, mode: Int) =
                tests.getSharedPreferences("duplicate-widget-test-$name", mode)
        }
        val preferences = context.getSharedPreferences("widget_instances_v1", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        try {
            val store = WidgetInstanceStore(context)
            val ids = intArrayOf(21, 22, 23)
            val first = requireNotNull(store.beginPin("telegram"))
            val duplicate = requireNotNull(store.beginPin("telegram"))
            val other = requireNotNull(store.beginPin("alternative", WidgetMode.TOGGLE))
            val cancelled = requireNotNull(store.beginPin("cancelled"))
            store.cancelPin(cancelled)

            store.confirmPin(other, 23, ids)
            store.confirmPin(cancelled, 22, ids) // stale result cannot claim a pending widget
            store.confirmPin(duplicate, 22, ids)
            store.confirmPin(first, 21, ids)
            assertFalse(store.isPending(first))
            assertEquals(mapOf(21 to "telegram", 22 to "telegram", 23 to "alternative"), store.selections(ids))
            assertEquals(WidgetMode.TOGGLE, store.mode(23))
            assertEquals(WidgetMode.APPLY, store.mode(21))
            assertTrue(store.bind(21, "alternative", ids))
            store.delete(intArrayOf(23))

            // Read via a new instance, as after process recreation.
            assertEquals(mapOf(21 to "alternative", 22 to "telegram"), WidgetInstanceStore(context).selections(ids))
        } finally {
            preferences.edit().clear().commit()
        }
    }

    @Test fun captionsAreOptionalPerIdAndMoveWithTheirOwnWidgetOnRestore() {
        val tests = InstrumentationRegistry.getInstrumentation().context
        val context = object : ContextWrapper(tests) {
            override fun getSharedPreferences(name: String, mode: Int) =
                tests.getSharedPreferences("widget-caption-test-$name", mode)
        }
        val preferences = context.getSharedPreferences("widget_instances_v1", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        try {
            val store = WidgetInstanceStore(context)
            val ids = intArrayOf(21, 22)
            assertTrue(store.bind(21, "telegram", ids))
            assertTrue(store.bind(22, "telegram", ids))
            assertNull(store.caption(21))
            assertTrue(store.configure(21, "telegram", "  Работа  ", ids, WidgetMode.TOGGLE))
            assertTrue(store.configure(22, "telegram", "Друзья", ids))
            assertTrue(store.bind(21, "alternative", ids))
            assertFalse(store.configure(31, "telegram", "Do not save", ids))
            assertEquals("Работа", store.caption(21))
            assertEquals("Друзья", store.caption(22))
            assertNull(store.caption(31))

            val newIds = intArrayOf(31, 32)
            store.restore(ids, newIds)
            assertEquals(mapOf(31 to "alternative", 32 to "telegram"), WidgetInstanceStore(context).selections(newIds))
            assertEquals("Работа", store.caption(31))
            assertEquals(WidgetMode.TOGGLE, store.mode(31))
            assertEquals(WidgetMode.APPLY, store.mode(32))
            assertEquals(WidgetMode.APPLY, store.mode(21))
            assertEquals("Друзья", store.caption(32))
            assertNull(store.caption(21))
            assertNull(store.caption(22))

            assertTrue(store.configure(31, "alternative", "", newIds))
            assertNull(store.caption(31))
            assertEquals("Друзья", store.caption(32))
            store.delete(intArrayOf(32))
            assertNull(store.caption(32))
            assertEquals(mapOf(31 to "alternative"), store.selections(newIds))
        } finally {
            preferences.edit().clear().commit()
        }
    }
}
