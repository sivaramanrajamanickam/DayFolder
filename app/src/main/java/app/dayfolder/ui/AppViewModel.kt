package app.dayfolder.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.dayfolder.DayFolderApp
import app.dayfolder.data.DayFolder
import app.dayfolder.data.DayStore
import app.dayfolder.system.CatchService
import app.dayfolder.system.Reminders
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface Screen {
    data object Home : Screen
    data class Folder(val path: String) : Screen
    data object Bin : Screen
    data object Settings : Screen
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()

    var screen by mutableStateOf<Screen>(Screen.Home)
    var hasAccess by mutableStateOf(false); private set
    var folders by mutableStateOf<List<DayFolder>>(emptyList()); private set
    var bin by mutableStateOf<List<DayStore.BinEntry>>(emptyList()); private set
    var starred by mutableStateOf<Set<String>>(emptySet()); private set
    var active by mutableStateOf<File?>(null); private set
    var catchOn by mutableStateOf(true); private set
    var crashReport by mutableStateOf<String?>(null)
    var showReview by mutableStateOf(false)
    var pendingShare by mutableStateOf<List<Uri>>(emptyList())
    var busy by mutableStateOf(false); private set

    init {
        val f = DayFolderApp.crashFile(ctx)
        if (f.exists()) crashReport = runCatching { f.readText() }.getOrNull()
    }

    fun refresh() {
        hasAccess = DayStore.hasStorageAccess(ctx)
        catchOn = DayStore.catchEnabled(ctx)
        starred = DayStore.starred(ctx)
        viewModelScope.launch {
            val (f, b, a) = withContext<Triple<List<DayFolder>, List<DayStore.BinEntry>, File?>>(Dispatchers.IO) {
                if (!hasAccess) Triple(emptyList(), emptyList(), null)
                else {
                    DayStore.sweepDownloads(ctx) // catch anything the background catcher missed
                    Triple(DayStore.folders(ctx), DayStore.binEntries(), DayStore.activeFolder(ctx))
                }
            }
            folders = f; bin = b; active = a
            CatchService.sync(ctx)
        }
    }

    /** Opens the daily review if it is due (also covers phones that block the background reminder). */
    fun checkReviewDue() {
        if (hasAccess && Reminders.reviewDue(ctx)) showReview = true
    }

    private fun io(block: suspend () -> Unit) {
        viewModelScope.launch {
            busy = true
            withContext(Dispatchers.IO) { runCatching { block() } }
            busy = false
            refresh()
        }
    }

    fun createFolder(label: String, open: Boolean = true) {
        viewModelScope.launch {
            val dir = withContext(Dispatchers.IO) { DayStore.createFolder(ctx, label) }
            if (dir == null) { toast(ctx, "Couldn't create the folder. Check file access in Settings."); return@launch }
            DayStore.setActiveFolder(ctx, dir)
            refresh()
            if (open) screen = Screen.Folder(dir.absolutePath)
        }
    }

    fun setActive(dir: File) { DayStore.setActiveFolder(ctx, dir); refresh() }
    fun stopCatching() { DayStore.setActiveFolder(ctx, null); refresh() }
    fun setCatch(on: Boolean) { DayStore.setCatchEnabled(ctx, on); refresh() }

    fun rename(dir: File, name: String) {
        viewModelScope.launch {
            val t = withContext(Dispatchers.IO) { DayStore.renameFolder(ctx, dir, name) }
            if (t == null) toast(ctx, "That name is taken or not allowed") else screen = Screen.Folder(t.absolutePath)
            refresh()
        }
    }

    fun toggleStar(file: File) { DayStore.toggleStar(ctx, file); starred = DayStore.starred(ctx) }

    fun deleteFile(file: File) = io { DayStore.deleteFile(ctx, file) }

    fun deleteFolders(dirs: List<File>) = io {
        dirs.forEach { DayStore.deleteFolder(ctx, it) }
        withContext(Dispatchers.Main) { if (screen is Screen.Folder) screen = Screen.Home }
    }

    fun finishReview(toDelete: List<File>) {
        Reminders.markReviewed(ctx)
        showReview = false
        if (toDelete.isNotEmpty()) deleteFolders(toDelete)
    }

    fun importInto(dir: File, uris: List<Uri>) = io {
        val n = DayStore.importUris(ctx, uris, dir)
        withContext(Dispatchers.Main) { toast(ctx, "Added $n file${if (n == 1) "" else "s"}") }
    }

    fun moveInto(dir: File, files: List<File>) = io {
        val n = DayStore.moveInto(ctx, files, dir)
        withContext(Dispatchers.Main) { toast(ctx, "Moved $n file${if (n == 1) "" else "s"}") }
    }

    fun restore(entry: DayStore.BinEntry) = io { DayStore.restore(ctx, entry) }
    fun deleteForever(entry: DayStore.BinEntry) = io { DayStore.emptyBinEntry(entry) }

    fun dismissCrash() {
        DayFolderApp.crashFile(ctx).delete()
        crashReport = null
    }
}
