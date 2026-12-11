package app.dayfolder.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import app.dayfolder.data.DayStore
import java.util.Calendar

object Reminders {
    const val ACTION_DAILY = "app.dayfolder.DAILY_REVIEW"

    fun hour(ctx: Context) = DayStore.prefs(ctx).getInt("remindHour", 21)
    fun minute(ctx: Context) = DayStore.prefs(ctx).getInt("remindMinute", 0)

    fun setTime(ctx: Context, hour: Int, minute: Int) {
        DayStore.prefs(ctx).edit().putInt("remindHour", hour).putInt("remindMinute", minute).apply()
        schedule(ctx)
    }

    private fun todayAt(ctx: Context): Calendar = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, hour(ctx)); set(Calendar.MINUTE, minute(ctx))
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }

    fun schedule(ctx: Context) {
        val next = todayAt(ctx)
        if (next.timeInMillis <= System.currentTimeMillis() + 30_000) next.add(Calendar.DAY_OF_YEAR, 1)
        val am = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(
            ctx, 3, Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_DAILY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (Build.VERSION.SDK_INT >= 23) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.timeInMillis, pi)
        else am.set(AlarmManager.RTC_WAKEUP, next.timeInMillis, pi)
    }

    private fun todayKey(): Int = Calendar.getInstance().let { it.get(Calendar.YEAR) * 1000 + it.get(Calendar.DAY_OF_YEAR) }

    fun markReviewed(ctx: Context) {
        DayStore.prefs(ctx).edit().putInt("reviewedDay", todayKey()).apply()
        Notifications.cancelReview(ctx)
    }

    /** True when today's reminder time has passed, folders exist, and you haven't answered today. */
    fun reviewDue(ctx: Context): Boolean =
        System.currentTimeMillis() >= todayAt(ctx).timeInMillis &&
            DayStore.prefs(ctx).getInt("reviewedDay", 0) != todayKey() &&
            DayStore.hasFolders()
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Reminders.ACTION_DAILY) {
            val count = DayStore.folders(ctx).size
            if (count > 0 && Reminders.reviewDue(ctx)) Notifications.showReview(ctx, count)
        }
        runCatching { DayStore.purgeExpiredBin() }
        Reminders.schedule(ctx)
        CatchService.sync(ctx)
    }
}
