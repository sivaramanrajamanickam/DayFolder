package app.dayfolder

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.core.content.IntentCompat
import app.dayfolder.system.Notifications
import app.dayfolder.ui.AppViewModel
import app.dayfolder.ui.BinScreen
import app.dayfolder.ui.CrashScreen
import app.dayfolder.ui.DayFolderTheme
import app.dayfolder.ui.FolderScreen
import app.dayfolder.ui.HomeScreen
import app.dayfolder.ui.ReviewDialog
import app.dayfolder.ui.Screen
import app.dayfolder.ui.SettingsScreen
import app.dayfolder.ui.ShareTargetDialog
import app.dayfolder.ui.toast
import java.io.File

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    private val storagePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refresh() }
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)
        if (Build.VERSION.SDK_INT >= 33) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)

        setContent {
            DayFolderTheme {
                val crash = vm.crashReport
                if (crash != null) {
                    CrashScreen(crash, onDismiss = { vm.dismissCrash() })
                } else {

                    BackHandler(enabled = vm.screen != Screen.Home) { vm.screen = Screen.Home }

                    when (val s = vm.screen) {
                        Screen.Home -> HomeScreen(vm, onGrantAccess = ::requestStorageAccess)
                        is Screen.Folder -> {
                            val dir = File(s.path)
                            if (dir.isDirectory) FolderScreen(vm, dir)
                            else LaunchedEffect(s) { vm.screen = Screen.Home }
                        }
                        Screen.Bin -> BinScreen(vm)
                        Screen.Settings -> SettingsScreen(vm, onShowCrash = {
                            val f = DayFolderApp.crashFile(this)
                            if (f.exists()) vm.crashReport = f.readText() else toast(this, "No crashes recorded 👍")
                        })
                    }

                    if (vm.showReview && vm.hasAccess && vm.folders.isNotEmpty()) {
                        ReviewDialog(
                            folders = vm.folders,
                            starred = vm.starred,
                            onDone = { vm.finishReview(it) },
                            onLater = { vm.showReview = false },
                        )
                    }

                    if (vm.pendingShare.isNotEmpty() && vm.hasAccess) {
                        ShareTargetDialog(
                            count = vm.pendingShare.size,
                            folders = vm.folders,
                            onPick = { dir -> saveShared(dir) },
                            onCancel = { vm.pendingShare = emptyList() },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        vm.refresh()
        window.decorView.post { vm.checkReviewDue() }
    }

    private fun handleIntent(intent: Intent?) {
        intent ?: return
        if (intent.getBooleanExtra(Notifications.EXTRA_REVIEW, false)) {
            intent.removeExtra(Notifications.EXTRA_REVIEW)
            vm.showReview = true
        }
        when (intent.action) {
            Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?.let { vm.pendingShare = listOf(it) }
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                ?.let { vm.pendingShare = it.toList() }
        }
        if (intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE) {
            intent.action = Intent.ACTION_MAIN
            if (vm.pendingShare.isEmpty()) toast(this, "Only files can be saved to Day Folder")
        }
    }

    private fun saveShared(dir: File?) {
        val uris = vm.pendingShare
        vm.pendingShare = emptyList()
        if (dir == null) {
            // New folder for today, then import into it once it exists.
            val created = app.dayfolder.data.DayStore.createFolder(this, "")
            if (created == null) { toast(this, "Couldn't create the folder"); return }
            vm.importInto(created, uris)
            vm.screen = Screen.Folder(created.absolutePath)
        } else {
            vm.importInto(dir, uris)
            vm.screen = Screen.Folder(dir.absolutePath)
        }
    }

    private fun requestStorageAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            val pkg = Uri.parse("package:$packageName")
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkg)) }
                .onFailure { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
        } else {
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
    }
}
