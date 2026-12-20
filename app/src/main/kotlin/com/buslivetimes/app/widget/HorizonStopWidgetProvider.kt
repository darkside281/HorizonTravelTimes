package com.buslivetimes.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.buslivetimes.app.MainActivity
import com.buslivetimes.app.R
import com.buslivetimes.app.data.AppPreferences
import com.buslivetimes.app.data.TflTransitClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class HorizonStopWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        scope.launch {
            try {
                updateAllWidgets(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, HorizonStopWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val pendingResult = goAsync()
            scope.launch {
                try {
                    updateAllWidgets(context, mgr, ids)
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.buslivetimes.app.ACTION_WIDGET_REFRESH"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun triggerRefresh(context: Context) {
            val intent = Intent(context, HorizonStopWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            context.sendBroadcast(intent)
        }

        private suspend fun updateAllWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val savedStops = AppPreferences.loadSavedStops(context)
            val pinnedId = AppPreferences.getWidgetStopId(context)
            val stop = savedStops.firstOrNull { it.id == pinnedId } ?: savedStops.firstOrNull()

            val openAppIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val refreshIntent = PendingIntent.getBroadcast(
                context,
                1,
                Intent(context, HorizonStopWidgetProvider::class.java).apply {
                    action = ACTION_REFRESH
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val rowIds = listOf(
                Triple(R.id.widget_row_1, R.id.widget_route_1, Pair(R.id.widget_dest_1, R.id.widget_eta_1)),
                Triple(R.id.widget_row_2, R.id.widget_route_2, Pair(R.id.widget_dest_2, R.id.widget_eta_2)),
                Triple(R.id.widget_row_3, R.id.widget_route_3, Pair(R.id.widget_dest_3, R.id.widget_eta_3))
            )

            if (stop == null) {
                val views = RemoteViews(context.packageName, R.layout.widget_horizon_stop).apply {
                    setOnClickPendingIntent(R.id.widget_root, openAppIntent)
                    setOnClickPendingIntent(R.id.widget_refresh_btn, refreshIntent)
                    setTextViewText(R.id.widget_stop_name, "Horizon Travel Times")
                    setTextViewText(R.id.widget_updated_text, "No pinned stop yet")
                    setTextViewText(R.id.widget_empty_text, "Save a stop in the app to see live departures here.")
                    setViewVisibility(R.id.widget_empty_text, View.VISIBLE)
                    rowIds.forEach { setViewVisibility(it.first, View.GONE) }
                }
                appWidgetIds.forEach { appWidgetManager.updateAppWidget(it, views) }
                return
            }

            val arrivalsResult = TflTransitClient.fetchLiveArrivals(stop)
            val arrivals = arrivalsResult.getOrDefault(emptyList())
                .sortedBy { it.etaSeconds }
                .take(3)
            val timeNow = SimpleDateFormat("HH:mm", Locale.UK).format(Date())
            val title = buildString {
                append(stop.name)
                if (!stop.stopLetter.isNullOrBlank()) append(" (${stop.stopLetter})")
            }

            val views = RemoteViews(context.packageName, R.layout.widget_horizon_stop).apply {
                setOnClickPendingIntent(R.id.widget_root, openAppIntent)
                setOnClickPendingIntent(R.id.widget_refresh_btn, refreshIntent)
                setTextViewText(R.id.widget_stop_name, title)
                setTextViewText(
                    R.id.widget_updated_text,
                    if (arrivalsResult.isSuccess) "Updated $timeNow • Live TfL" else "Offline • Tap refresh"
                )

                if (arrivals.isEmpty()) {
                    setTextViewText(
                        R.id.widget_empty_text,
                        if (arrivalsResult.isSuccess) "No live departures due right now." else "Could not reach TfL. Tap refresh."
                    )
                    setViewVisibility(R.id.widget_empty_text, View.VISIBLE)
                    rowIds.forEach { setViewVisibility(it.first, View.GONE) }
                } else {
                    setViewVisibility(R.id.widget_empty_text, View.GONE)
                    rowIds.forEachIndexed { idx, (rowId, routeId, destEta) ->
                        val item = arrivals.getOrNull(idx)
                        if (item == null) {
                            setViewVisibility(rowId, View.GONE)
                        } else {
                            setViewVisibility(rowId, View.VISIBLE)
                            setTextViewText(routeId, item.routeNumber)
                            setTextViewText(destEta.first, item.destination)
                            val etaLabel = when {
                                item.etaSeconds <= 45 -> "DUE"
                                else -> "${(item.etaSeconds / 60).coerceAtLeast(1)} min"
                            }
                            setTextViewText(destEta.second, etaLabel)
                        }
                    }
                }
            }
            appWidgetIds.forEach { appWidgetManager.updateAppWidget(it, views) }
        }
    }
}
