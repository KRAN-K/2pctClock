package app.pct.clock

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager

/**
 * Keeps the minute hand honest without depending on the effects service.
 *
 * Android may stop that service (battery savers, memory pressure) and refuse to start it again from the
 * background, which froze the clock until you opened the settings. An exact, non-waking alarm every minute
 * still reaches the widget in that case: it costs nothing while the phone sleeps (the alarm waits for the
 * next wake-up) and redraws the clock the moment the phone is awake.
 */
object Ticker {
    const val ACTION_TICK = "app.pct.clock.TICK"

    private fun pending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 78, Intent(ctx, ClockWidgetProvider::class.java).setAction(ACTION_TICK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun hasWidgets(ctx: Context): Boolean =
        AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, ClockWidgetProvider::class.java)).isNotEmpty()

    /** Arms the alarm for the next minute boundary. Safe to call as often as you like. */
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        if (!hasWidgets(ctx)) { cancel(ctx); return }
        val now = System.currentTimeMillis()
        val at = now - now % 60_000L + 60_000L + 30L
        val pi = pending(ctx)
        val exactOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
        runCatching {
            if (exactOk) am.setExact(AlarmManager.RTC, at, pi) else am.set(AlarmManager.RTC, at, pi)
        }.onFailure { runCatching { am.set(AlarmManager.RTC, at, pi) } }
    }

    fun cancel(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java)?.cancel(pending(ctx))
    }

    /** Called when the alarm fires. */
    fun onTick(ctx: Context) {
        val awake = ctx.getSystemService(PowerManager::class.java)?.isInteractive ?: true
        val engineRecent = System.currentTimeMillis() - ClockEngineService.lastFrameAt < 20_000L
        if (awake && !engineRecent) {
            WidgetRenderer.updateAll(ctx)
            ClockEngineService.sync(ctx) // tries to bring the effects service back if it died
        }
        schedule(ctx)
    }
}
