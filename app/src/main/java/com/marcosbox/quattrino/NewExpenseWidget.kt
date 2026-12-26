package com.marcosbox.quattrino

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/** Tasto sulla schermata Home che apre il calcolo del conto da dividere. */
class SplitWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val open = PendingIntent.getActivity(
            context, 2,
            Intent(context, MainActivity::class.java).setAction("com.marcosbox.quattrino.SPLIT")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val views = RemoteViews(context.packageName, R.layout.widget_split).apply { setOnClickPendingIntent(R.id.widget_split, open) }
        ids.forEach { manager.updateAppWidget(it, views) }
    }
}

/** Tasto sulla schermata Home che apre direttamente un nuovo movimento. */
class NewExpenseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val open = PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java).setAction("com.marcosbox.quattrino.NEW")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val views = RemoteViews(context.packageName, R.layout.widget_new).apply { setOnClickPendingIntent(R.id.widget_new, open) }
        ids.forEach { manager.updateAppWidget(it, views) }
    }
}
