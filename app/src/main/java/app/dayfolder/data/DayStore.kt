package app.dayfolder.data

import android.Manifest
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.ContextCompat
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** One temporary folder inside Download/Day Folder. */
data class DayFolder(
    val dir: File,
    val created: Long,
    val fileCount: Int,
    val bytes: Long,
) {
    val name: String get() = dir.name
}

/**
 * Everything about the day folders on disk. Folders are plain directories in the shared
 * Download folder so every browser, file picker and file manager can see them.
 */
object DayStore {
    const val DOCS_AUTHORITY = "app.dayfolder.documents"
    const val FILES_AUTHORITY = "app.dayfolder.files"

    fun prefs(ctx: Context): SharedPreferences =
        ctx.getSharedPreferences("dayfolder", Context.MODE_PRIVATE)

    fun downloadsDir(): File =
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)

    fun baseDir(): File = File(downloadsDir(), "Day Folder")

    fun hasStorageAccess(ctx: Context): Boolean = when {
        Build.VERSION.SDK_INT >= 30 -> Environment.isExternalStorageManager()
        else -> ContextCompat.checkSelfPermission(
            ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }

    // ---------- folders ----------

    fun folders(ctx: Context): List<DayFolder> {
        val dirs = baseDir().listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") } ?: return emptyList()
        val p = prefs(ctx)
        return dirs.map { dir ->
            val files = dir.walkTopDown().filter { it.isFile }.toList()
            DayFolder(
                dir = dir,
                created = p.getLong(createdKey(dir), dir.lastModified()),
                fileCount = files.size,
                bytes = files.sumOf { it.length() },
            )
        }.sortedByDescending { it.created }
    }

    fun hasFolders(): Boolean =
        baseDir().listFiles()?.any { it.isDirectory && !it.name.startsWith(".") } == true

    /** Creates e.g. "11 Dec - passport". Returns null if the folder could not be made. */
    fun createFolder(ctx: Context, label: String): File? {
        val base = baseDir()
        if (!base.exists() && !base.mkdirs()) return null
        val day = SimpleDateFormat("d MMM", Locale.getDefault()).format(Date())
        val clean = label.trim().replace(Regex("[\\\\/:*?\"<>|]"), " ").replace(Regex("\\s+"), " ").take(40).trim()
        val stem = if (clean.isEmpty()) day else "$day - $clean"
        var dir = File(base, stem)
        var n = 2
        while (dir.exists()) dir = File(base, "$stem ($n)").also { n++ }
        if (!dir.mkdirs()) return null
        prefs(ctx).edit().putLong(createdKey(dir), System.currentTimeMillis()).apply()
        notifyPickers(ctx)
        return dir
    }

    fun renameFolder(ctx: Context, dir: File, newLabel: String): File? {
        val clean = newLabel.trim().replace(Regex("[\\\\/:*?\"<>|]"), " ").take(60).trim()
        if (clean.isEmpty()) return null
        val target = File(dir.parentFile, clean)
        if (target.exists() || !dir.renameTo(target)) return null
        val p = prefs(ctx)
        val created = p.getLong(createdKey(dir), dir.lastModified())
        p.edit().remove(createdKey(dir)).putLong(createdKey(target), created).apply()
        if (activeFolder(ctx)?.absolutePath == dir.absolutePath) setActiveFolder(ctx, target)
        val prefix = dir.absolutePath + File.separator
        setStarred(ctx, starred(ctx).map { if (it.startsWith(prefix)) target.absolutePath + File.separator + it.removePrefix(prefix) else it }.toSet())
        scan(ctx, target.walkTopDown().filter { it.isFile }.map { it.absolutePath }.toList())
        notifyPickers(ctx)
        return target
    }

    /**
     * Only ever called after the user confirmed in the app. Starred files are moved to the permanent
     * Starred folder; everything else goes to the Recently deleted bin for 7 days.
     */
    fun deleteFolder(ctx: Context, dir: File): Boolean {
        val touched = mutableListOf<String>()
        val stars = starred(ctx)
        val bin = File(trashDir(), "${System.currentTimeMillis()}__${dir.name}")
        dir.walkTopDown().filter { it.isFile }.toList().forEach { f ->
            val rel = f.relativeTo(dir).path
            val target = if (f.absolutePath in stars) uniqueFile(File(starredDir(), dir.name).also { it.mkdirs() }, f.name)
            else File(bin, rel).also { it.parentFile?.mkdirs() }
            if (moveFile(f, target)) { touched += f.absolutePath; touched += target.absolutePath }
        }
        File(trashDir(), ".nomedia").let { if (!it.exists()) runCatching { it.createNewFile() } }
        val ok = dir.deleteRecursively()
        setStarred(ctx, stars.filterNot { it.startsWith(dir.absolutePath + File.separator) }.toSet())
        prefs(ctx).edit().remove(createdKey(dir)).apply()
        if (activeFolder(ctx)?.absolutePath == dir.absolutePath) setActiveFolder(ctx, null)
        scan(ctx, touched.filterNot { it.startsWith(trashDir().absolutePath) })
        notifyPickers(ctx)
        return ok
    }

    /** Moves one (unstarred) file to the bin. */
    fun deleteFile(ctx: Context, file: File): Boolean {
        if (file.absolutePath in starred(ctx)) return false
        val folder = file.parentFile?.name ?: "files"
        val target = File(File(trashDir(), "${System.currentTimeMillis()}__$folder"), file.name)
        target.parentFile?.mkdirs()
        val ok = moveFile(file, target)
        scan(ctx, listOf(file.absolutePath))
        notifyPickers(ctx)
        return ok
    }

    // ---------- starred (kept forever) ----------

    /** Permanent home for starred files from deleted folders: Download/Day Folder Starred. */
    fun starredDir(): File = File(downloadsDir(), "Day Folder Starred")

    fun starred(ctx: Context): Set<String> = prefs(ctx).getStringSet("starred", emptySet())!!.toSet()

    private fun setStarred(ctx: Context, set: Set<String>) = prefs(ctx).edit().putStringSet("starred", set).apply()

    fun toggleStar(ctx: Context, file: File) {
        val s = starred(ctx)
        setStarred(ctx, if (file.absolutePath in s) s - file.absolutePath else s + file.absolutePath)
    }

    // ---------- Recently deleted bin (7 days) ----------

    const val BIN_DAYS = 7
    fun trashDir(): File = File(baseDir(), ".bin")

    data class BinEntry(val dir: File, val folderName: String, val deletedAt: Long, val fileCount: Int, val bytes: Long) {
        val expiresAt: Long get() = deletedAt + BIN_DAYS * 24L * 3600 * 1000
    }

    fun binEntries(): List<BinEntry> = trashDir().listFiles()?.filter { it.isDirectory }?.mapNotNull { d ->
        val at = d.name.substringBefore("__").toLongOrNull() ?: return@mapNotNull null
        val files = d.walkTopDown().filter { it.isFile }.toList()
        BinEntry(d, d.name.substringAfter("__"), at, files.size, files.sumOf { it.length() })
    }?.sortedByDescending { it.deletedAt } ?: emptyList()

    fun restore(ctx: Context, entry: BinEntry): File? {
        val base = baseDir()
        var dest = File(base, entry.folderName)
        var n = 2
        while (dest.exists()) dest = File(base, "${entry.folderName} ($n)").also { n++ }
        if (!entry.dir.renameTo(dest)) {
            dest.mkdirs()
            entry.dir.walkTopDown().filter { it.isFile }.forEach { f ->
                val t = File(dest, f.relativeTo(entry.dir).path); t.parentFile?.mkdirs(); moveFile(f, t)
            }
            entry.dir.deleteRecursively()
        }
        prefs(ctx).edit().putLong(createdKey(dest), System.currentTimeMillis()).apply()
        scan(ctx, dest.walkTopDown().filter { it.isFile }.map { it.absolutePath }.toList())
        notifyPickers(ctx)
        return dest
    }

    fun emptyBinEntry(entry: BinEntry) = entry.dir.deleteRecursively()

    /** Removes bin entries older than 7 days. These were already confirmed for deletion by the user. */
    fun purgeExpiredBin() {
        val now = System.currentTimeMillis()
        binEntries().filter { it.expiresAt < now }.forEach { it.dir.deleteRecursively() }
    }

    private fun moveFile(from: File, to: File): Boolean =
        from.renameTo(to) || (copy(from, to) && from.delete())

    fun files(dir: File): List<File> =
        dir.listFiles()?.filter { it.isFile && !it.name.startsWith(".") }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()

    private fun createdKey(dir: File) = "created:" + dir.name

    // ---------- active folder (where new downloads are caught) ----------

    fun activeFolder(ctx: Context): File? =
        prefs(ctx).getString("active", null)?.let(::File)?.takeIf { it.isDirectory }

    fun setActiveFolder(ctx: Context, dir: File?) {
        prefs(ctx).edit().apply {
            if (dir == null) remove("active") else {
                putString("active", dir.absolutePath)
                // Only catch downloads that arrive from now on (a minute of slack for one just finishing).
                putLong("catchSince", System.currentTimeMillis() - 60_000)
            }
        }.apply()
    }

    fun catchEnabled(ctx: Context) = prefs(ctx).getBoolean("catch", true)
    fun setCatchEnabled(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("catch", on).apply()

    private val partialSuffixes = listOf(".crdownload", ".part", ".partial", ".tmp", ".download", ".opdownload")

    private fun looksFinished(f: File, now: Long): Boolean {
        val n = f.name.lowercase(Locale.ROOT)
        if (n.startsWith(".")) return false // ".pending-..." and ".trashed-..." files
        if (partialSuffixes.any { n.endsWith(it) }) return false
        if (f.length() == 0L) return false
        return now - f.lastModified() > 2_500 // still being written
    }

    /**
     * Moves files that landed directly in Download since the active folder was chosen into that folder.
     * Returns how many files were moved and whether any are still downloading.
     */
    fun sweepDownloads(ctx: Context): Pair<Int, Boolean> {
        if (!catchEnabled(ctx)) return 0 to false
        val dest = activeFolder(ctx) ?: return 0 to false
        val since = prefs(ctx).getLong("catchSince", System.currentTimeMillis())
        val now = System.currentTimeMillis()
        var pending = false
        val moved = mutableListOf<String>()
        downloadsDir().listFiles()?.forEach { f ->
            if (!f.isFile || f.lastModified() < since) return@forEach
            if (!looksFinished(f, now)) { pending = true; return@forEach }
            val target = uniqueFile(dest, f.name)
            if (f.renameTo(target) || (copy(f, target) && f.delete())) {
                moved += f.absolutePath
                moved += target.absolutePath
            }
        }
        if (moved.isNotEmpty()) {
            scan(ctx, moved)
            notifyPickers(ctx)
        }
        return moved.size / 2 to pending
    }

    /** Files that landed directly in Download today, for the manual "Grab today's downloads". */
    fun todaysDownloads(): List<File> {
        val midnight = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val now = System.currentTimeMillis()
        return downloadsDir().listFiles()
            ?.filter { it.isFile && it.lastModified() >= midnight && looksFinished(it, now) }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    fun moveInto(ctx: Context, files: List<File>, dest: File): Int {
        val touched = mutableListOf<String>()
        var count = 0
        files.forEach { f ->
            val target = uniqueFile(dest, f.name)
            if (f.renameTo(target) || (copy(f, target) && f.delete())) {
                count++; touched += f.absolutePath; touched += target.absolutePath
            }
        }
        scan(ctx, touched)
        notifyPickers(ctx)
        return count
    }

    /** Copies shared or picked files (content:// URIs) into a folder. */
    fun importUris(ctx: Context, uris: List<Uri>, dest: File): Int {
        val written = mutableListOf<String>()
        uris.forEach { uri ->
            runCatching {
                val name = displayName(ctx, uri)
                val target = uniqueFile(dest, name)
                ctx.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { input.copyTo(it) }
                    written += target.absolutePath
                }
            }
        }
        scan(ctx, written)
        notifyPickers(ctx)
        return written.size
    }

    private fun displayName(ctx: Context, uri: Uri): String {
        if (uri.scheme == "file") uri.lastPathSegment?.let { return it }
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) return c.getString(0)
        }
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(ctx.contentResolver.getType(uri))
        val stamp = SimpleDateFormat("HHmmss", Locale.ROOT).format(Date())
        return if (ext != null) "shared-$stamp.$ext" else "shared-$stamp"
    }

    fun uniqueFile(dir: File, name: String): File {
        var f = File(dir, name)
        if (!f.exists()) return f
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        val stem = name.substring(0, dot)
        val ext = name.substring(dot)
        var n = 2
        while (f.exists()) f = File(dir, "$stem ($n)$ext").also { n++ }
        return f
    }

    private fun copy(from: File, to: File): Boolean = runCatching {
        from.inputStream().use { i -> to.outputStream().use { i.copyTo(it) } }
        to.setLastModified(from.lastModified())
        true
    }.getOrDefault(false)

    // ---------- keeping pickers and Recent up to date ----------

    fun scan(ctx: Context, paths: List<String>) {
        if (paths.isEmpty()) return
        MediaScannerConnection.scanFile(ctx.applicationContext, paths.toTypedArray(), null, null)
    }

    fun notifyPickers(ctx: Context) {
        val cr = ctx.contentResolver
        cr.notifyChange(DocumentsContract.buildRootsUri(DOCS_AUTHORITY), null)
        cr.notifyChange(DocumentsContract.buildChildDocumentsUri(DOCS_AUTHORITY, "root"), null)
        cr.notifyChange(DocumentsContract.buildRecentDocumentsUri(DOCS_AUTHORITY, "root"), null)
    }

    fun mimeOf(file: File): String {
        val ext = file.extension.lowercase(Locale.ROOT)
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
    }
}
