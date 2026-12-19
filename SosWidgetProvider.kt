package de.example.sosalarm

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/**
 * Startbildschirm-Widget. Es oeffnet nur die App; ausgeloest wird der Alarm
 * ausschliesslich durch Gedrueckthalten in der App (Schutz vor Fehlalarmen).
 */
class SosWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        // Direkt eine Activity zu starten ist der zulaessige Weg. Ein Broadcast, der dann
        // startActivity() aufruft, wird ab Android 10 als Start aus dem Hintergrund blockiert.
        val open = Intent(context, MainActivity::class.java).apply {
            action = MainActivity.ACTION_OPEN_FROM_WIDGET
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.sos_widget)
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            manager.updateAppWidget(id, views)
        }
    }
}
