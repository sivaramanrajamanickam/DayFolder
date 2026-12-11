package app.dayfolder.system

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.database.ContentObserver
import android.os.Build
import android.os.FileObserver
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.dayfolder.MainActivity
import app.dayfolder.R
import app.dayfolder.data.DayStore

/**
 * While a day folder is "open", watches the Download folder and moves new downloads
 * (from Chrome or any app) into it. Shows a small ongoing notification so Android keeps it alive.
 */
class CatchService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var fileObserver: FileObserver? = null
    private var mediaObserver: ContentObserver? = null
    private var movedToday = 0

    private val sweep = Runnable { doSweep() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        Notifications.ensureChannels(this)
        startInForeground()
        watch()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (DayStore.activeFolder(this) == null || !DayStore.catchEnabled(this) || !DayStore.hasStorageAccess(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        startInForeground()
        schedule(300)
        return START_STICKY
    }

    private fun startInForeground() {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(this, Notifications.CATCH_ID, buildNotification(), type)
    }

    private fun buildNotification(): Notification {
        val folder = DayStore.activeFolder(this)?.name ?: "your day folder"
        val open = PendingIntent.getActivity(
            this, 1, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = if (movedToday > 0) "Moved $movedToday file${if (movedToday == 1) "" else "s"} so far" else "New downloads go here automatically"
        return NotificationCompat.Builder(this, Notifications.CATCH_CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_folder)
            .setContentTitle("Catching downloads into “$folder”")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    @Suppress("DEPRECATION")
    private fun watch() {
        val dir = DayStore.downloadsDir()
        val mask = FileObserver.CLOSE_WRITE or FileObserver.MOVED_TO or FileObserver.CREATE
        fileObserver = (if (Build.VERSION.SDK_INT >= 29) object : FileObserver(dir, mask) {
            override fun onEvent(event: Int, path: String?) = schedule(3_000)
        } else object : FileObserver(dir.absolutePath, mask) {
            override fun onEvent(event: Int, path: String?) = schedule(3_000)
        }).also { it.startWatching() }

        // On newer Android, Chrome saves through the media store, which FileObserver may not see.
        mediaObserver = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) = schedule(3_000)
        }.also {
            val uri = if (Build.VERSION.SDK_INT >= 29) MediaStore.Downloads.EXTERNAL_CONTENT_URI
            else MediaStore.Files.getContentUri("external")
            contentResolver.registerContentObserver(uri, true, it)
            if (Build.VERSION.SDK_INT >= 29) {
                contentResolver.registerContentObserver(MediaStore.Files.getContentUri("external"), true, it)
            }
        }
    }

    private fun schedule(delayMs: Long) {
        handler.removeCallbacks(sweep)
        handler.postDelayed(sweep, delayMs)
    }

    private fun doSweep() {
        if (DayStore.activeFolder(this) == null || !DayStore.catchEnabled(this)) { stopSelf(); return }
        Thread {
            val (moved, pending) = runCatching { DayStore.sweepDownloads(this) }.getOrDefault(0 to false)
            handler.post {
                if (moved > 0) {
                    movedToday += moved
                    ContextCompat.getSystemService(this, android.app.NotificationManager::class.java)
                        ?.notify(Notifications.CATCH_ID, buildNotification())
                }
                if (pending) schedule(4_000) // a download is still in progress; look again soon
            }
        }.start()
    }

    override fun onDestroy() {
        handler.removeCallbacks(sweep)
        fileObserver?.stopWatching()
        mediaObserver?.let { contentResolver.unregisterContentObserver(it) }
        super.onDestroy()
    }

    companion object {
        /** Starts or stops the catcher to match the current settings. Safe to call any time. */
        fun sync(ctx: Context) {
            val want = DayStore.activeFolder(ctx) != null && DayStore.catchEnabled(ctx) && DayStore.hasStorageAccess(ctx)
            val intent = Intent(ctx, CatchService::class.java)
            if (want) {
                runCatching { ContextCompat.startForegroundService(ctx, intent) }
            } else {
                ctx.stopService(intent)
            }
        }
    }
}
