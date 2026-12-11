package app.dayfolder.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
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
import app.dayfolder.data.DayStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderScreen(vm: AppViewModel, dir: File) {
    val ctx = LocalContext.current
    // Reload the file list whenever the folder list refreshes (moves, imports, deletes).
    var files by remember { mutableStateOf<List<File>>(emptyList()) }
    LaunchedEffect(dir, vm.folders, vm.busy) {
        files = withContext(Dispatchers.IO) { DayStore.files(dir) }
    }
    var renaming by remember { mutableStateOf(false) }
    var confirmFolderDelete by remember { mutableStateOf(false) }
    var confirmFile by remember { mutableStateOf<File?>(null) }
    var grabbing by remember { mutableStateOf(false) }
    val isActive = vm.active?.absolutePath == dir.absolutePath

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) vm.importInto(dir, uris)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(dir.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = { vm.screen = Screen.Home }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { IconButton(onClick = { renaming = true }) { Icon(Icons.Default.Edit, "Rename") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Column(Modifier.padding(16.dp)) {
                        if (isActive) {
                            Text("📥  New downloads come here", fontWeight = FontWeight.SemiBold)
                            Text("Download anything in Chrome as usual. It will be moved here a few seconds after it finishes.",
                                style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(8.dp))
                            TextButton(onClick = { vm.stopCatching() }, contentPadding = PaddingValues(0.dp)) { Text("Stop catching downloads") }
                        } else {
                            Text("Catch new downloads in this folder?", fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(8.dp))
                            Button(onClick = { vm.setActive(dir) }) { Text("Catch downloads here") }
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(friendlyPath(dir), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f),
                                maxLines = 2, overflow = TextOverflow.Ellipsis)
                            TextButton(onClick = { copyText(ctx, "Folder path", friendlyPath(dir)) }) { Text("Copy path") }
                        }
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalButton(onClick = { picker.launch(arrayOf("*/*")) }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Add files")
                    }
                    FilledTonalButton(onClick = { grabbing = true }, modifier = Modifier.weight(1f)) {
                        Text("Grab today's downloads", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (files.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🫙", fontSize = 44.sp)
                    Text("Empty for now", style = MaterialTheme.typography.titleMedium)
                    Text("Download something, share a file to Day Folder, or tap Add files.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(files, key = { it.absolutePath }) { f ->
                FileRow(
                    file = f,
                    starred = f.absolutePath in vm.starred,
                    onOpen = { openFile(ctx, f) },
                    onStar = { vm.toggleStar(f) },
                    onShare = { shareFile(ctx, f) },
                    onDelete = { confirmFile = f },
                )
            }
            item {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { confirmFolderDelete = true },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) {
                    Icon(Icons.Default.Delete, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Delete this folder")
                }
                Spacer(Modifier.height(40.dp))
            }
        }
    }

    if (renaming) NameDialog(
        title = "Rename folder", hint = "Folder name", initial = dir.name, confirm = "Rename",
        onDismiss = { renaming = false }, onConfirm = { renaming = false; vm.rename(dir, it) },
    )

    if (confirmFolderDelete) {
        val stars = files.count { it.absolutePath in vm.starred }
        AlertDialog(
            onDismissRequest = { confirmFolderDelete = false },
            title = { Text("Delete “${dir.name}”?") },
            text = {
                Text(buildString {
                    append("Its files go to Recently deleted, where you can restore them for ${DayStore.BIN_DAYS} days.")
                    if (stars > 0) append("\n\n⭐ $stars starred file${if (stars == 1) "" else "s"} will be kept in Download › Day Folder Starred.")
                })
            },
            confirmButton = {
                TextButton(onClick = { confirmFolderDelete = false; vm.deleteFolders(listOf(dir)) }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmFolderDelete = false }) { Text("Keep") } },
        )
    }

    confirmFile?.let { f ->
        AlertDialog(
            onDismissRequest = { confirmFile = null },
            title = { Text("Delete ${f.name}?") },
            text = { Text("It goes to Recently deleted for ${DayStore.BIN_DAYS} days first.") },
            confirmButton = {
                TextButton(onClick = { confirmFile = null; vm.deleteFile(f) }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmFile = null }) { Text("Cancel") } },
        )
    }

    if (grabbing) GrabDownloadsDialog(onDismiss = { grabbing = false }) { chosen ->
        grabbing = false
        if (chosen.isNotEmpty()) vm.moveInto(dir, chosen)
    }
}

@Composable
private fun FileRow(
    file: File, starred: Boolean,
    onOpen: () -> Unit, onStar: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(Modifier.padding(start = 14.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(emojiFor(file), fontSize = 26.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(file.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                Text("${sizeText(file.length())} · ${timeText(file.lastModified())}",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onStar) {
                Icon(Icons.Default.Star, if (starred) "Unstar" else "Star",
                    tint = if (starred) StarGold else MaterialTheme.colorScheme.outlineVariant)
            }
            IconButton(onClick = onShare) { Icon(Icons.Default.Share, "Share") }
            IconButton(onClick = onDelete, enabled = !starred) { Icon(Icons.Default.Delete, "Delete") }
        }
    }
}

@Composable
private fun GrabDownloadsDialog(onDismiss: () -> Unit, onMove: (List<File>) -> Unit) {
    var list by remember { mutableStateOf<List<File>?>(null) }
    val chosen = remember { mutableStateListOf<File>() }
    LaunchedEffect(Unit) {
        list = withContext(Dispatchers.IO) { DayStore.todaysDownloads() }
        chosen.addAll(list.orEmpty())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Today's downloads") },
        text = {
            val l = list
            when {
                l == null -> Text("Looking…")
                l.isEmpty() -> Text("Nothing new in Download today.")
                else -> LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    items(l, key = { it.absolutePath }) { f ->
                        Row(
                            Modifier.fillMaxWidth().clickable { if (f in chosen) chosen.remove(f) else chosen.add(f) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = f in chosen, onCheckedChange = { if (it) chosen.add(f) else chosen.remove(f) })
                            Column {
                                Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${sizeText(f.length())} · ${timeText(f.lastModified())}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onMove(chosen.toList()) }, enabled = chosen.isNotEmpty()) { Text("Move ${chosen.size} here") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
