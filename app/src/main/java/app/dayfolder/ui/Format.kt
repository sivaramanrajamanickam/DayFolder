package app.dayfolder.ui

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
import app.dayfolder.data.DayStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

fun sizeText(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.0f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    else -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
}

fun ageText(time: Long): String {
    val dayStart = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val days = if (time >= dayStart) 0 else ((dayStart - time) / 86_400_000L + 1).toInt()
    return when (days) {
        0 -> "today"
        1 -> "yesterday"
        else -> "$days days ago"
    }
}

fun timeText(time: Long): String {
    val fmt = if (ageText(time) == "today") "h:mm a" else "d MMM, h:mm a"
    return SimpleDateFormat(fmt, Locale.getDefault()).format(Date(time))
}

fun todayTitle(): String = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date())

fun emojiFor(file: File): String {
    val m = DayStore.mimeOf(file)
    return when {
        m.startsWith("image/") -> "🖼️"
        m.startsWith("video/") -> "🎬"
        m.startsWith("audio/") -> "🎵"
        m == "application/pdf" -> "📕"
        m.contains("zip") || m.contains("rar") || m.contains("7z") || m.contains("tar") -> "🗜️"
        m.contains("word") || m.contains("document") || m.startsWith("text/") -> "📝"
        m.contains("sheet") || m.contains("excel") || m.contains("csv") -> "📊"
        m.contains("presentation") || m.contains("powerpoint") -> "📽️"
        m.contains("android.package") -> "📦"
        else -> "📄"
    }
}

fun fileUri(ctx: Context, file: File) = FileProvider.getUriForFile(ctx, DayStore.FILES_AUTHORITY, file)

fun openFile(ctx: Context, file: File) {
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(fileUri(ctx, file), DayStore.mimeOf(file))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        ctx.startActivity(Intent.createChooser(intent, "Open with"))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(ctx, "No app can open this file", Toast.LENGTH_SHORT).show()
    }
}

fun shareFile(ctx: Context, file: File) {
    val intent = Intent(Intent.ACTION_SEND)
        .setType(DayStore.mimeOf(file))
        .putExtra(Intent.EXTRA_STREAM, fileUri(ctx, file))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(intent, "Share ${file.name}"))
}

fun copyText(ctx: Context, label: String, text: String) {
    val cm = ctx.getSystemService(ClipboardManager::class.java)
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(ctx, "Copied", Toast.LENGTH_SHORT).show()
}

fun toast(ctx: Context, text: String) = Toast.makeText(ctx, text, Toast.LENGTH_SHORT).show()

/** Path as people see it in a file manager, e.g. "Download/Day Folder/11 Dec - passport". */
fun friendlyPath(dir: File): String =
    dir.absolutePath.substringAfter(DayStore.downloadsDir().parentFile!!.absolutePath + "/")
