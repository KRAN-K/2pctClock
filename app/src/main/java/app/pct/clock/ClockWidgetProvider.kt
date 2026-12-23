package app.pct.clock

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle

class ClockWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        appWidgetIds.forEach { WidgetRenderer.render(context, appWidgetManager, it) }
        ClockEngineService.sync(context)
        Ticker.schedule(context)
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        WidgetRenderer.render(context, appWidgetManager, appWidgetId)
        ClockEngineService.sync(context, refresh = true)
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        SettingsStore.delete(context, appWidgetIds)
    }

    override fun onEnabled(context: Context) {
        Ticker.schedule(context)
    }

    override fun onDisabled(context: Context) {
        Ticker.cancel(context)
        context.stopService(Intent(context, ClockEngineService::class.java))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            AppWidgetManager.ACTION_APPWIDGET_UPDATE -> Unit // handled by onUpdate
            Ticker.ACTION_TICK -> Ticker.onTick(context)
            ClockEngineService.ACTION_WATCHDOG -> {
                val interactive = context.getSystemService(android.os.PowerManager::class.java)?.isInteractive ?: false
                val stale = System.currentTimeMillis() - ClockEngineService.lastFrameAt > 5_000L
                if (interactive && stale) {
                    WidgetRenderer.updateAll(context)
                    ClockEngineService.sync(context)
                }
                ClockEngineService.scheduleWatchdog(context)
            }
            else -> {
                WidgetRenderer.updateAll(context)
                ClockEngineService.sync(context)
            }
        }
    }
}
