package com.amurcanov.tgwsproxy

import org.junit.Assert.*
import org.junit.Test

class WidgetRecoveredContractsTest {
    @Test fun eitherModeStopsTheRunningServiceWithoutOpeningTelegram() {
        for (mode in WidgetMode.values()) {
            assertEquals(WidgetTapAction.STOP, widgetTapAction(mode, ProxyTileClickAction.STOP))
            assertEquals(WidgetTapAction.NONE, widgetTapAction(mode, ProxyTileClickAction.NONE))
        }
    }

    @Test fun aStoppedProxyDispatchesDistinctStartActionsForTheTwoModes() {
        assertEquals(WidgetTapAction.START_ONLY, widgetTapAction(WidgetMode.TOGGLE, ProxyTileClickAction.START))
        assertEquals(WidgetTapAction.START_AND_APPLY, widgetTapAction(WidgetMode.APPLY, ProxyTileClickAction.START))
    }

    @Test fun missingOrUnrecognizedModeKeepsPreexistingClientWidgets() {
        assertEquals(WidgetMode.APPLY, WidgetMode.fromKey(null))
        assertEquals(WidgetMode.APPLY, WidgetMode.fromKey("old"))
        for (mode in WidgetMode.values()) assertEquals(mode, WidgetMode.fromKey(mode.key))
    }

    @Test fun multipleCopiesOfOneClientRemainIndependentAlongsideADifferentClient() {
        val ids = intArrayOf(3, 4, 5, 6)
        var bindings = emptyMap<Int, String>()
        for ((id, client) in listOf(3 to "one", 4 to "one", 5 to "two", 6 to "one")) {
            bindings = requireNotNull(WidgetInstancePolicy.withBinding(bindings, id, client, ids))
        }
        assertEquals(mapOf(3 to "one", 4 to "one", 5 to "two", 6 to "one"), bindings)
        bindings = requireNotNull(WidgetInstancePolicy.withBinding(bindings, 4, "two", ids))
        assertEquals("one", WidgetInstancePolicy.resolveTap(3, ids, bindings))
        assertEquals("two", WidgetInstancePolicy.resolveTap(4, ids, bindings))
        assertEquals("two", WidgetInstancePolicy.resolveTap(5, ids, bindings))
        assertEquals("one", WidgetInstancePolicy.resolveTap(6, ids, bindings))
        assertNull(WidgetInstancePolicy.resolveTap(null, ids, bindings))
        assertNull(WidgetInstancePolicy.resolveTap(4, intArrayOf(3, 5, 6), bindings))
        assertNull(WidgetInstancePolicy.withBinding(bindings, 7, "one", ids))
    }

    @Test fun multipleAutomaticSelectionsUseSeparateIds() {
        val ids = intArrayOf(7, 8)
        val first = requireNotNull(WidgetInstancePolicy.withBinding(emptyMap(), 7, "", ids))
        val both = requireNotNull(WidgetInstancePolicy.withBinding(first, 8, "", ids))
        assertEquals(mapOf(7 to "", 8 to ""), both)
        assertEquals("", WidgetInstancePolicy.resolveTap(8, ids, both))
    }

    @Test fun blankCaptionFollowsCurrentClientAndCustomCaptionStaysUnchanged() {
        assertNull(WidgetCaptionPolicy.normalize("  \n\t"))
        assertEquals("Custom name", WidgetCaptionPolicy.normalize("  Custom   \n name  "))
        assertEquals("Telegram X", WidgetCaptionPolicy.display(null, "Telegram X"))
        assertEquals("My work", WidgetCaptionPolicy.display("My work", "Telegram X"))
        assertEquals("Telegram", WidgetCaptionPolicy.display("", "Telegram"))
    }

    @Test fun captionLimitKeepsEntireUnicodeCodePoints() {
        val longEmojiCaption = "🚀".repeat(40)
        assertEquals("🚀".repeat(32), WidgetCaptionPolicy.limitInput(longEmojiCaption))
        assertEquals(32, WidgetCaptionPolicy.length(WidgetCaptionPolicy.limitInput(longEmojiCaption)))
    }

    @Test fun compactWidgetWrapsOnlyIfThereIsRoomForIconAndTwoLines() {
        assertFalse(WidgetCaptionPolicy.hasSpaceForTwoLines(0, 13f))
        assertFalse(WidgetCaptionPolicy.hasSpaceForTwoLines(40, 13f))
        assertTrue(WidgetCaptionPolicy.hasSpaceForTwoLines(60, 13f))
        assertFalse(WidgetCaptionPolicy.hasSpaceForTwoLines(60, 24f))
        assertTrue(WidgetCaptionPolicy.hasSpaceForTwoLines(80, 24f))
    }

    @Test fun existingBindingSurvivesLegacyMigration() {
        assertEquals(mapOf(3 to "one", 4 to "previous"),
            WidgetInstancePolicy.migrate(mapOf(3 to "one"), intArrayOf(3, 4), "previous"))
    }

    @Test fun requestRemainsScopedAndMissingEndpointDoesNotLaunch() {
        val link = "tg://socks?server=127.0.0.1&port=1443"
        assertTrue(WidgetProxyDelivery.deliver(link, "one") {
            assertEquals(WidgetProxyDelivery.Request("android.intent.action.VIEW", link, "one"), it)
            true
        })
        assertFalse(WidgetProxyDelivery.deliver(null, "one") { error("must not launch") })
    }
}
