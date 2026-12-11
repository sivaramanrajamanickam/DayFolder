package app.dayfolder

import android.app.Application
import android.os.Build
import app.dayfolder.system.Notifications
import app.dayfolder.system.Reminders
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DayFolderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        installCrashCatcher()
        Notifications.ensureChannels(this)
        Reminders.schedule(this)
        Thread { runCatching { app.dayfolder.data.DayStore.purgeExpiredBin() } }.start()
    }

    /** Saves any crash to a file so the next launch can show it on the crash report screen. */
    private fun installCrashCatcher() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                val report = buildString {
                    appendLine("Day Folder ${BuildConfigInfo.version(this@DayFolderApp)}")
                    appendLine("Time: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date())}")
                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                    appendLine("Thread: ${thread.name}")
                    appendLine()
                    append(sw.toString())
                }
                crashFile(this).writeText(report)
            }
            previous?.uncaughtException(thread, error)
        }
    }

    companion object {
        fun crashFile(app: android.content.Context) = File(app.filesDir, "last_crash.txt")
    }
}

object BuildConfigInfo {
    fun version(ctx: android.content.Context): String = runCatching {
        @Suppress("DEPRECATION")
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"
    }.getOrDefault("?")
}
