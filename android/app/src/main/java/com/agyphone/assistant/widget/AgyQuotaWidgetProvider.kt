package com.agyphone.assistant.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.agyphone.assistant.MainActivity
import com.agyphone.assistant.R
import com.agyphone.assistant.assistant.AssistActivity
import com.agyphone.assistant.data.AppContainer

class AgyQuotaWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        AppContainer.init(context)
        for (appWidgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_WIDGET) {
            AppContainer.init(context)
            AppContainer.bridgeClient.refreshUsage(forceRefresh = true)
            requestUpdate(context)
        }
    }

    companion object {
        const val ACTION_REFRESH_WIDGET = "com.agyphone.assistant.widget.ACTION_REFRESH"

        fun requestUpdate(context: Context) {
            val appCtx = context.applicationContext
            val mgr = AppWidgetManager.getInstance(appCtx)
            val ids = mgr.getAppWidgetIds(ComponentName(appCtx, AgyQuotaWidgetProvider::class.java))
            if (ids.isEmpty()) return
            for (id in ids) {
                updateSingleWidget(appCtx, mgr, id)
            }
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
        ) {
            val settings = AppContainer.settings
            val pct5h = settings.cachedQuota5h.value
            val pctWeekly = settings.cachedQuotaWeekly.value
            val backend = settings.activeBackend.value.uppercase()

            val views = RemoteViews(context.packageName, R.layout.widget_agy_quota)
            views.setTextViewText(R.id.widget_status, backend)
            views.setTextViewText(
                R.id.widget_quota_5h_text,
                if (pct5h >= 0) "$pct5h%" else "--%",
            )
            views.setProgressBar(R.id.widget_quota_5h_bar, 100, pct5h.coerceIn(0, 100), false)

            views.setTextViewText(
                R.id.widget_quota_weekly_text,
                if (pctWeekly >= 0) "$pctWeekly%" else "--%",
            )
            views.setProgressBar(R.id.widget_quota_weekly_bar, 100, pctWeekly.coerceIn(0, 100), false)

            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE

            // Chat launch
            val chatIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            views.setOnClickPendingIntent(
                R.id.widget_btn_chat,
                PendingIntent.getActivity(context, 101, chatIntent, flags),
            )

            // Mini overlay launch (no voice auto-start)
            val miniIntent = Intent(context, AssistActivity::class.java).apply {
                putExtra(AssistActivity.EXTRA_START_VOICE, false)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            views.setOnClickPendingIntent(
                R.id.widget_btn_mini,
                PendingIntent.getActivity(context, 102, miniIntent, flags),
            )

            // Voice launch (Mini + instant voice listening)
            val voiceIntent = Intent(context, AssistActivity::class.java).apply {
                putExtra(AssistActivity.EXTRA_START_VOICE, true)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            views.setOnClickPendingIntent(
                R.id.widget_btn_voice,
                PendingIntent.getActivity(context, 103, voiceIntent, flags),
            )

            // Refresh quota tap
            val refreshIntent = Intent(context, AgyQuotaWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_WIDGET
            }
            views.setOnClickPendingIntent(
                R.id.widget_btn_refresh,
                PendingIntent.getBroadcast(context, 104, refreshIntent, flags),
            )

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
