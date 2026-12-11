package app.dayfolder.system

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.dayfolder.MainActivity
import app.dayfolder.R

object Notifications {
    const val REVIEW_CHANNEL = "daily_review"
    const val CATCH_CHANNEL = "download_catcher"
    const val REVIEW_ID = 10
    const val CATCH_ID = 11
    const val EXTRA_REVIEW = "review"

    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(REVIEW_CHANNEL, "Daily clean-up question", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Asks once a day whether to delete your day folders"
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CATCH_CHANNEL, "Download catcher", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown while new downloads are being moved into your day folder"
                setShowBadge(false)
            }
        )
    }

    /** The daily heads-up pop-up. It only opens the review screen; nothing is deleted from here. */
    fun showReview(ctx: Context, folderCount: Int) {
        ensureChannels(ctx)
        val open = PendingIntent.getActivity(
            ctx, 2,
            Intent(ctx, MainActivity::class.java).putExtra(EXTRA_REVIEW, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val plural = if (folderCount == 1) "1 day folder" else "$folderCount day folders"
        val n = NotificationCompat.Builder(ctx, REVIEW_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_folder)
            .setContentTitle("Done for the day?")
            .setContentText("You have $plural. Tap to choose which to delete or keep.")
            .setStyle(NotificationCompat.BigTextStyle().bigText("You have $plural. Tap to choose which to delete or keep. Nothing is deleted unless you say so."))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(open)
            .addAction(0, "Review now", open)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(REVIEW_ID, n) }
    }

    fun cancelReview(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(REVIEW_ID)
}
