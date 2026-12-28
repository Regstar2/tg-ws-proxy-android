package com.amurcanov.tgwsproxy

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.TypedValue
import android.widget.RemoteViews

class TelegramHomeWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = render(context, manager, ids)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, appWidgetId: Int, newOptions: Bundle) =
        render(context, manager, intArrayOf(appWidgetId))
    override fun onDeleted(context: Context, appWidgetIds: IntArray) = WidgetInstanceStore(context).delete(appWidgetIds)
    override fun onRestored(context: Context, oldWidgetIds: IntArray, newWidgetIds: IntArray) =
        WidgetInstanceStore(context).restore(oldWidgetIds, newWidgetIds)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val store = WidgetInstanceStore(context)
        when (intent.action) {
            ACTION_PIN_CONFIRMED -> {
                val token = intent.data?.lastPathSegment ?: return
                val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                if (id == AppWidgetManager.INVALID_APPWIDGET_ID) store.cancelPin(token)
                else store.confirmPin(token, id, boundIds(context))
                refreshAll(context)
            }
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                store.migrateLegacy(boundIds(context))
                refreshAll(context)
            }
        }
    }
    companion object {
        internal const val ACTION_LAUNCH = "com.amurcanov.tgwsproxy.action.LAUNCH_TELEGRAM_WIDGET"
        private const val ACTION_PIN_CONFIRMED = "com.amurcanov.tgwsproxy.action.TELEGRAM_WIDGET_PINNED"
        private fun component(context: Context) = ComponentName(context, TelegramHomeWidget::class.java)
        internal fun boundIds(context: Context) = AppWidgetManager.getInstance(context).getAppWidgetIds(component(context))
        internal fun refreshAll(context: Context) =
            render(context, AppWidgetManager.getInstance(context), boundIds(context))

        private fun render(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val store = WidgetInstanceStore(context)
            val selections = store.selections(ids)
            val clients = installedWidgetClients(context)
            val metrics = context.resources.displayMetrics
            val captionLineDp = 1.3f * TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10f, metrics) / metrics.density
            ids.forEach { id ->
                val mode = store.mode(id)
                val client = if (mode == WidgetMode.TOGGLE) context.getString(R.string.widget_proxy_caption)
                    else widgetClientName(context, selections[id], clients)
                val caption = WidgetCaptionPolicy.display(store.caption(id), client)
                val size = manager.getAppWidgetOptions(id)
                val layout = when {
                    size.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) >= 110 -> R.layout.widget_telegram_wide
                    WidgetCaptionPolicy.hasSpaceForTwoLines(
                        size.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT), captionLineDp,
                    ) -> R.layout.widget_telegram_tall
                    else -> R.layout.widget_telegram
                }
                val views = RemoteViews(context.packageName, layout)
                views.setTextViewText(R.id.widget_client_label, caption)
                val accessibility = if (mode == WidgetMode.TOGGLE) context.getString(R.string.widget_toggle_accessibility, caption)
                else if (caption == client) {
                    context.getString(R.string.widget_launcher_accessibility, client)
                } else context.getString(R.string.widget_caption_accessibility, caption, client)
                views.setContentDescription(R.id.widget_tap, accessibility)
                val intent = Intent(context, WidgetLaunchActivity::class.java).setAction(ACTION_LAUNCH)
                    .setData(Uri.Builder().scheme("tgwsproxy").authority("widget").appendPath(id.toString()).build())
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                val tap = PendingIntent.getActivity(context, id, intent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                views.setOnClickPendingIntent(R.id.widget_tap, tap)
                manager.updateAppWidget(id, views)
            }
        }
        internal fun requestPin(context: Context, clientKey: String, mode: WidgetMode = WidgetMode.APPLY): String? {
            if (mode == WidgetMode.APPLY && clientKey.isNotEmpty() && clientKey !in installedWidgetClients(context)) return null
            val manager = AppWidgetManager.getInstance(context)
            val store = WidgetInstanceStore(context)
            val token = store.beginPin(clientKey, mode) ?: return null
            val result = try {
                val intent = Intent(context, TelegramHomeWidget::class.java).setAction(ACTION_PIN_CONFIRMED)
                    .setData(Uri.Builder().scheme("tgwsproxy").authority("widget-pin").appendPath(token).build())
                val flags = PendingIntent.FLAG_ONE_SHOT or
                    (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
                val callback = PendingIntent.getBroadcast(context, 0, intent, flags)
                manager.isRequestPinAppWidgetSupported && manager.requestPinAppWidget(component(context), null, callback)
            } catch (_: IllegalStateException) { false } catch (_: SecurityException) { false }
            if (!result) store.cancelPin(token)
            return token.takeIf { result }
        }
    }
}

internal const val WIDGET_CLIENT_KEY = "telegram_home_widget_package"

internal fun installedWidgetClients(context: Context): Map<String, String> {
    val pm = context.packageManager
    return (telegramApps + "org.telegram.messenger.web").distinct().mapNotNull { pkg ->
        val launch = pm.getLaunchIntentForPackage(pkg) ?: return@mapNotNull null
        pkg to (launch.resolveActivityInfo(pm, 0)?.loadLabel(pm)?.toString() ?: pkg)
    }.toMap()
}


internal fun widgetClientName(context: Context, selection: String?, clients: Map<String, String>): String =
    selection?.let { WidgetLaunchPolicy.client(it, clients.keys.toList()) }?.let(clients::get)
        ?: context.getString(if (selection.isNullOrEmpty()) R.string.widget_client_default_name else R.string.widget_client_missing)
