package app.dayfolder.ui

import android.annotation.SuppressLint
import android.app.TimePickerDialog
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dayfolder.BuildConfigInfo
import app.dayfolder.data.DayStore
import app.dayfolder.system.Reminders
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackScaffold(title: String, onBack: () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        content = content,
    )
}

@Composable
fun BinScreen(vm: AppViewModel) {
    var forever by remember { mutableStateOf<DayStore.BinEntry?>(null) }
    BackScaffold("Recently deleted", onBack = { vm.screen = Screen.Home }) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text("Deleted folders stay here for ${DayStore.BIN_DAYS} days so you can bring them back, then they're removed for good.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (vm.bin.isEmpty()) item {
                Text("Nothing here 🎉", Modifier.padding(vertical = 24.dp), style = MaterialTheme.typography.titleMedium)
            }
            items(vm.bin, key = { it.dir.absolutePath }) { e ->
                val daysLeft = ((e.expiresAt - System.currentTimeMillis()) / 86_400_000L + 1).coerceAtLeast(1)
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Column(Modifier.padding(16.dp)) {
                        Text("🗑️  ${e.folderName}", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${e.fileCount} files · ${sizeText(e.bytes)} · deleted ${ageText(e.deletedAt)} · $daysLeft day${if (daysLeft == 1L) "" else "s"} left",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row {
                            TextButton(onClick = { vm.restore(e) }) { Text("Restore") }
                            TextButton(onClick = { forever = e }) { Text("Delete now", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
    }
    forever?.let { e ->
        AlertDialog(
            onDismissRequest = { forever = null },
            title = { Text("Delete “${e.folderName}” for good?") },
            text = { Text("This can't be undone.") },
            confirmButton = { TextButton(onClick = { forever = null; vm.deleteForever(e) }) { Text("Delete for good", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { forever = null }) { Text("Cancel") } },
        )
    }
}

@Composable
fun SettingsScreen(vm: AppViewModel, onShowCrash: () -> Unit) {
    val ctx = LocalContext.current
    var hour by remember { mutableIntStateOf(Reminders.hour(ctx)) }
    var minute by remember { mutableIntStateOf(Reminders.minute(ctx)) }
    val timeLabel = SimpleDateFormat("h:mm a", Locale.getDefault()).format(
        Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute) }.time
    )

    BackScaffold("Settings", onBack = { vm.screen = Screen.Home }) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SettingCard("⏰", "Daily clean-up question", "Asks at $timeLabel if any folders exist. Tap to change.") {
                    TimePickerDialog(ctx, { _, h, m -> hour = h; minute = m; Reminders.setTime(ctx, h, m) }, hour, minute, false).show()
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("📥", fontSize = 24.sp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Catch new downloads", fontWeight = FontWeight.SemiBold)
                            Text("Moves new files in Download into your open day folder.", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = vm.catchOn, onCheckedChange = { vm.setCatch(it) })
                    }
                }
            }
            item {
                Text("Keep reminders working", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                Text("Oppo phones close apps in the background. These two settings keep the daily question and download catching reliable.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item {
                val ignoring = isIgnoringBattery(ctx)
                SettingCard("🔋", "Battery: don't restrict Day Folder", if (ignoring) "Done ✓" else "Tap to allow") {
                    requestIgnoreBattery(ctx)
                }
            }
            item {
                SettingCard("🚀", "Allow auto-start", "Opens the Oppo auto-start list (or app info). Switch Day Folder on.") {
                    openAutoStart(ctx)
                }
            }
            item {
                SettingCard("🔔", "Notification settings", "Make sure “Daily clean-up question” can pop up.") {
                    val i = if (Build.VERSION.SDK_INT >= 26)
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                    else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                    runCatching { ctx.startActivity(i) }
                }
            }
            item {
                SettingCard("🧾", "Crash report", "See the last crash, if there was one.", onShowCrash)
            }
            item {
                Spacer(Modifier.height(8.dp))
                Text("Day Folder ${BuildConfigInfo.version(ctx)} · folders live in Download › Day Folder",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SettingCard(emoji: String, title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 24.sp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun isIgnoringBattery(ctx: Context): Boolean =
    Build.VERSION.SDK_INT < 23 || ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)

@SuppressLint("BatteryLife")
private fun requestIgnoreBattery(ctx: Context) {
    if (Build.VERSION.SDK_INT < 23) return
    runCatching {
        ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
    }.onFailure { runCatching { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }
}

/** ColorOS keeps auto-start in its own settings app; the screen name differs by version, so try a few. */
private fun openAutoStart(ctx: Context) {
    val candidates = listOf(
        ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
        ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
        ComponentName("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"),
        ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
    )
    for (c in candidates) {
        if (runCatching { ctx.startActivity(Intent().setComponent(c).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
    runCatching {
        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")))
    }
    toast(ctx, "Look for Auto-start or Battery › Allow background activity")
}
