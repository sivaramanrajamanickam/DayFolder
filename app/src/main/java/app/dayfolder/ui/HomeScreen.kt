package app.dayfolder.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dayfolder.data.DayFolder

@Composable
fun HomeScreen(vm: AppViewModel, onGrantAccess: () -> Unit) {
    var askName by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (vm.hasAccess) ExtendedFloatingActionButton(
                onClick = { askName = true },
                icon = { Icon(Icons.Default.Add, null) },
                text = { Text("New folder") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { pad ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = pad.calculateTopPadding() + 12.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(todayTitle(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                        Text("Day Folder", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = { vm.screen = Screen.Settings }) { Icon(Icons.Default.Settings, "Settings") }
                }
            }

            if (!vm.hasAccess) {
                item { AccessCard(onGrantAccess) }
                return@LazyColumn
            }

            item { CatchCard(vm) }

            if (vm.folders.isEmpty()) {
                item { EmptyState(onCreate = { askName = true }) }
            } else {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Your folders", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { vm.showReview = true }) { Text("Clean up now") }
                    }
                }
                items(vm.folders, key = { it.dir.absolutePath }) { f ->
                    FolderCard(f, isActive = vm.active?.absolutePath == f.dir.absolutePath) {
                        vm.screen = Screen.Folder(f.dir.absolutePath)
                    }
                }
            }

            item { UploadTipCard() }

            if (vm.bin.isNotEmpty()) item {
                OutlinedButton(onClick = { vm.screen = Screen.Bin }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Delete, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Recently deleted (${vm.bin.size})")
                }
            }
        }
    }

    if (askName) NameDialog(
        title = "New folder for today",
        hint = "What's it for? (optional)",
        confirm = "Create",
        onDismiss = { askName = false },
        onConfirm = { askName = false; vm.createFolder(it) },
    )
}

@Composable
private fun AccessCard(onGrant: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(20.dp)) {
            Text("👋  One quick step", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            Text(
                "Day Folder keeps your folders inside Download, where every website's file picker can see them. " +
                    "Android needs you to allow file access once so the app can create folders and move your downloads in.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(14.dp))
            Button(onClick = onGrant) { Text("Allow file access") }
        }
    }
}

@Composable
private fun CatchCard(vm: AppViewModel) {
    val active = vm.active
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (active != null && vm.catchOn) "📥" else "💤", fontSize = 30.sp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                if (active == null) {
                    Text("Not catching downloads", fontWeight = FontWeight.SemiBold)
                    Text("Create or open a folder, and new downloads from Chrome or any app will move into it.", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(if (vm.catchOn) "New downloads go to" else "Download catching is paused", style = MaterialTheme.typography.bodySmall)
                    Text(active.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (active != null) Switch(checked = vm.catchOn, onCheckedChange = { vm.setCatch(it) })
        }
    }
}

@Composable
fun FolderCard(f: DayFolder, isActive: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(48.dp)) {
                Box(contentAlignment = Alignment.Center) { Text("📁", fontSize = 24.sp) }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(f.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    "${f.fileCount} file${if (f.fileCount == 1) "" else "s"} · ${sizeText(f.bytes)} · made ${ageText(f.created)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isActive) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                    Text("Catching", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun EmptyState(onCreate: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("🗂️", fontSize = 56.sp)
        Spacer(Modifier.height(10.dp))
        Text("No folders right now", style = MaterialTheme.typography.titleMedium)
        Text("Make one when you need to download or upload something today.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp))
        Spacer(Modifier.height(8.dp))
        Button(onClick = onCreate) { Text("Create today's folder") }
    }
}

@Composable
private fun UploadTipCard() {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(18.dp)) {
            Text("💡  Uploading to a website?", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Text(
                "When the site asks you to choose a file, pick “Day Folder” from the list of apps, " +
                    "or open the ☰ menu in the file picker and tap Day Folder. Your files also appear under Recent " +
                    "and in Download › Day Folder in any file manager.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
