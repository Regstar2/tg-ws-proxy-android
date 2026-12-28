package com.amurcanov.tgwsproxy

import android.content.Context
import android.os.SystemClock
import java.util.UUID

internal class WidgetInstanceStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("widget_instances_v1", Context.MODE_PRIVATE)
    fun selections(ids: IntArray) = ids.asSequence().mapNotNull { id ->
        prefs.getString("client_$id", null)?.let { id to it }
    }.toMap()
    fun mode(id: Int) = WidgetMode.fromKey(prefs.getString("mode_$id", null))
    fun caption(id: Int): String? = prefs.getString("caption_$id", null)

    fun migrateLegacy(ids: IntArray) = synchronized(lock) {
        if (ids.isNotEmpty() && !prefs.getBoolean("legacy_global_migrated", false)) {
            val legacy = context.getSharedPreferences(PROXY_PREFS_NAME, Context.MODE_PRIVATE)
                .getString(WIDGET_CLIENT_KEY, "").orEmpty()
            val edit = prefs.edit().putBoolean("legacy_global_migrated", true)
            WidgetInstancePolicy.migrate(selections(ids), ids, legacy).forEach { (id, value) ->
                edit.putString("client_$id", value)
            }
            edit.apply()
        }
    }
    // Each launcher confirmation carries its own token. A delayed or cancelled request
    // must not steal the client choice from a subsequent request for another instance.
    fun beginPin(selection: String, mode: WidgetMode = WidgetMode.APPLY): String? = synchronized(lock) {
        val now = SystemClock.elapsedRealtime()
        val edit = prefs.edit()
        for ((key, since) in prefs.all) {
            if (key.startsWith(PIN_TIME) && since is Long && now - since !in 0L..PIN_TTL) {
                val stale = key.removePrefix(PIN_TIME)
                edit.remove(key).remove(PIN_CLIENT + stale).remove(PIN_MODE + stale)
            }
        }
        val token = UUID.randomUUID().toString()
        token.takeIf { edit.putString(PIN_CLIENT + token, selection).putString(PIN_MODE + token, mode.key).putLong(PIN_TIME + token, now).commit() }
    }
    fun isPending(token: String) = prefs.contains(PIN_CLIENT + token)
    fun cancelPin(token: String) = synchronized(lock) { clearPin(token) }
    fun confirmPin(token: String, id: Int, ids: IntArray) = synchronized(lock) {
        // Also recognize a still-outstanding confirmation from the previous APK.
        val legacy = prefs.getString("pending_token", null) == token
        val selection = if (legacy) prefs.getString("pending_selection", null)
            else prefs.getString(PIN_CLIENT + token, null)
        if (selection != null && id in ids && !prefs.contains("client_$id")) {
            val mode = WidgetMode.fromKey(prefs.getString(PIN_MODE + token, null))
            configure(id, selection, "", ids, mode)
        }
        clearPin(token)
    }
    fun bind(id: Int, selection: String, ids: IntArray): Boolean = synchronized(lock) {
        val updated = WidgetInstancePolicy.withBinding(selections(ids), id, selection, ids) ?: return@synchronized false
        prefs.edit().putString("client_$id", updated.getValue(id)).commit()
    }
    fun configure(id: Int, selection: String, caption: String, ids: IntArray, mode: WidgetMode = mode(id)): Boolean = synchronized(lock) {
        val updated = WidgetInstancePolicy.withBinding(selections(ids), id, selection, ids) ?: return@synchronized false
        val edit = prefs.edit().putString("client_$id", updated.getValue(id)).putString("mode_$id", mode.key)
        val normalized = WidgetCaptionPolicy.normalize(caption)
        if (normalized == null) edit.remove("caption_$id") else edit.putString("caption_$id", normalized)
        edit.commit()
    }
    fun delete(ids: IntArray) = synchronized(lock) {
        val edit = prefs.edit()
        ids.forEach { edit.remove("client_$it").remove("caption_$it").remove("mode_$it") }
        edit.apply()
    }
    fun restore(oldIds: IntArray, newIds: IntArray) = synchronized(lock) {
        val old = selections(oldIds)
        val captions = oldIds.associateWith(::caption)
        val modes = oldIds.associateWith(::mode)
        val edit = prefs.edit()
        oldIds.forEach { edit.remove("client_$it").remove("caption_$it").remove("mode_$it") }
        oldIds.zip(newIds).forEach { (from, to) ->
            old[from]?.let { edit.putString("client_$to", it).putString("mode_$to", modes.getValue(from).key) }
            captions[from]?.let { edit.putString("caption_$to", it) } ?: edit.remove("caption_$to")
        }
        edit.apply()
    }
    private fun clearPin(token: String) {
        val edit = prefs.edit().remove(PIN_TIME + token).remove(PIN_CLIENT + token).remove(PIN_MODE + token)
        if (prefs.getString("pending_token", null) == token)
            edit.remove("pending_token").remove("pending_selection").remove("pending_since")
        edit.apply()
    }
    private companion object {
        val lock = Any()
        const val PIN_CLIENT = "pin_client:"
        const val PIN_MODE = "pin_mode:"
        const val PIN_TIME = "pin_time:"
        const val PIN_TTL = 24 * 60 * 60 * 1000L
    }
}
