package app.dayfolder

import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dayfolder.data.DayStore
import app.dayfolder.ui.DayFolderTheme
import app.dayfolder.ui.FolderCard
import app.dayfolder.ui.StarGold
import app.dayfolder.ui.emojiFor
import app.dayfolder.ui.fileUri
import app.dayfolder.ui.sizeText
import app.dayfolder.ui.timeText
import java.io.File

/**
 * Opens when a website or app asks you to choose a file and you pick "Day Folder".
 * Shows your day folders and starred files, and hands the chosen file(s) back.
 */
class PickActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val multiple = intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)
        val wanted: List<String> = (intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES)?.toList()
            ?: listOfNotNull(intent.type)).ifEmpty { listOf("*/*") }

        val access = DayStore.hasStorageAccess(this)
        val folders = if (access) DayStore.folders(this) else emptyList()
        val starredDir = DayStore.starredDir()

        setContent {
            DayFolderTheme {
                PickScreen(
                    hasAccess = access,
                    folders = folders.map { it.dir } + listOfNotNull(starredDir.takeIf { it.isDirectory }),
                    folderCards = folders,
                    starredDir = starredDir,
                    multiple = multiple,
                    accepts = { f -> wanted.any { mimeMatches(it, DayStore.mimeOf(f)) } },
                    onCancel = { setResult(Activity.RESULT_CANCELED); finish() },
                    onPick = ::returnFiles,
                )
            }
        }
    }

    private fun mimeMatches(filter: String, mime: String): Boolean {
        if (filter == "*/*" || filter == "*") return true
        if (filter.endsWith("/*")) return mime.startsWith(filter.removeSuffix("*"))
        return filter.equals(mime, ignoreCase = true)
    }

    private fun returnFiles(files: List<File>) {
        if (files.isEmpty()) return
        val uris = files.map { fileUri(this, it) }
        val result = Intent().setData(uris.first()).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val clip = ClipData.newUri(contentResolver, files.first().name, uris.first())
        uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
        result.clipData = clip
        setResult(Activity.RESULT_OK, result)
        finish()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickScreen(
    hasAccess: Boolean,
    folders: List<File>,
    folderCards: List<app.dayfolder.data.DayFolder>,
    starredDir: File,
    multiple: Boolean,
    accepts: (File) -> Boolean,
    onCancel: () -> Unit,
    onPick: (List<File>) -> Unit,
) {
    var open by remember { mutableStateOf(folders.singleOrNull()) }
    val chosen = remember { mutableStateListOf<File>() }
    BackHandler(enabled = open != null && folders.size > 1) { open = null }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(open?.name ?: "Choose from Day Folder", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (open != null && folders.size > 1) IconButton(onClick = { open = null }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                    else IconButton(onClick = onCancel) { Icon(Icons.Default.Close, "Cancel") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (multiple && chosen.isNotEmpty()) {
                Button(onClick = { onPick(chosen.toList()) }, modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Use ${chosen.size} file${if (chosen.size == 1) "" else "s"}")
                }
            }
        },
    ) { pad ->
        val dir = open
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            when {
                !hasAccess -> item { Text("Open Day Folder once and allow file access first.", Modifier.padding(16.dp)) }
                folders.isEmpty() -> item { Text("You have no day folders yet. Open Day Folder to make one.", Modifier.padding(16.dp)) }
                dir == null -> {
                    items(folderCards, key = { it.dir.absolutePath }) { f -> FolderCard(f, isActive = false) { open = f.dir } }
                    if (starredDir.isDirectory) item {
                        Card(
                            Modifier.fillMaxWidth().clickable { open = starredDir },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                        ) {
                            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Star, null, tint = StarGold)
                                Spacer(Modifier.width(12.dp))
                                Text("Starred (kept forever)", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
                else -> {
                    val files = dir.walkTopDown().onEnter { it == dir || !it.name.startsWith(".") }
                        .filter { it.isFile && !it.name.startsWith(".") && accepts(it) }
                        .sortedByDescending { it.lastModified() }.toList()
                    if (files.isEmpty()) item { Text("No matching files in this folder.", Modifier.padding(16.dp)) }
                    items(files, key = { it.absolutePath }) { f ->
                        Card(
                            Modifier.fillMaxWidth().clickable {
                                if (multiple) { if (f in chosen) chosen.remove(f) else chosen.add(f) } else onPick(listOf(f))
                            },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        ) {
                            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (multiple) Checkbox(checked = f in chosen, onCheckedChange = null)
                                Text(emojiFor(f), fontSize = 26.sp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(f.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text("${sizeText(f.length())} · ${timeText(f.lastModified())}",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
