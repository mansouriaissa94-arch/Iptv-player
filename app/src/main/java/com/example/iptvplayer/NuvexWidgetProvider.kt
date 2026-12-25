package com.example.iptvplayer

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews

class NuvexWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (id in appWidgetIds) {
            appWidgetManager.updateAppWidget(id, buildViews(context))
        }
    }

    private fun buildViews(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_nuvex)
        views.setTextViewText(
            R.id.widget_title,
            AppLocalization.text(context, "Nuvex — Favoris TV")
        )
        views.setTextViewText(
            R.id.widget_open,
            AppLocalization.text(context, "Ouvrir Nuvex")
        )
        val prefix = Profiles.favPrefix(Profiles.current(context))
        val favs = context.getSharedPreferences("fav", Context.MODE_PRIVATE)
            .getStringSet("set", null) ?: emptySet()
        val names = context.getSharedPreferences("favnames", Context.MODE_PRIVATE)
        val liveFavs = favs.mapNotNull { key ->
            if (prefix.isEmpty()) {
                if (key.contains('|')) return@mapNotNull null
            } else if (!key.startsWith(prefix)) {
                return@mapNotNull null
            }
            val raw = Profiles.stripFavPrefix(key)
            if (!raw.startsWith("live:")) return@mapNotNull null
            val name = names.getString(key, null) ?: return@mapNotNull null
            raw.removePrefix("live:") to name
        }.take(4)
        val slots = intArrayOf(R.id.slot1, R.id.slot2, R.id.slot3, R.id.slot4)
        for (i in 0..3) {
            if (i < liveFavs.size) {
                val (id, name) = liveFavs[i]
                views.setTextViewText(slots[i], name)
                views.setViewVisibility(slots[i], View.VISIBLE)
                val intent = Intent(context, MainActivity::class.java)
                    .putExtra("channelId", id)
                val pi = PendingIntent.getActivity(
                    context, id.hashCode(), intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                views.setOnClickPendingIntent(slots[i], pi)
            } else {
                views.setViewVisibility(slots[i], View.GONE)
            }
        }
        val openIntent = Intent(context, MainActivity::class.java)
        views.setOnClickPendingIntent(
            R.id.widget_open,
            PendingIntent.getActivity(
                context, 0, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        )
        return views
    }

    companion object {
        fun updateAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(
                ComponentName(context, NuvexWidgetProvider::class.java)
            )
            NuvexWidgetProvider().onUpdate(context, mgr, ids)
        }
    }
}
