package app.dayfolder.ui

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.dayfolder.data.DayFolder
import app.dayfolder.data.DayStore
import java.io.File

@Composable
fun NameDialog(
    title: String, hint: String, confirm: String, initial: String = "",
    onDismiss: () -> Unit, onConfirm: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text(hint) }, singleLine = true)
        },
        confirmButton = { TextButton(onClick = { onConfirm(text) }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * The daily "done for the day?" pop-up. Goes through each folder one by one, then asks
 * for a final confirmation. Nothing is deleted until you press the last Delete button.
 */
@Composable
fun ReviewDialog(folders: List<DayFolder>, starred: Set<String>, onDone: (List<File>) -> Unit, onLater: () -> Unit) {
    var index by remember { mutableIntStateOf(0) }
    val toDelete = remember { mutableStateListOf<DayFolder>() }

    if (folders.isEmpty()) { LaunchedEffect(Unit) { onDone(emptyList()) }; return }

    if (index < folders.size) {
        val f = folders[index]
        val stars = starred.count { it.startsWith(f.dir.absolutePath + File.separator) }
        AlertDialog(
            onDismissRequest = onLater,
            title = { Text("Done with this folder?") },
            text = {
                Column {
                    LinearProgressIndicator(progress = { (index + 1f) / folders.size }, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(4.dp))
                    Text("${index + 1} of ${folders.size}", style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.height(14.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("📁", fontSize = 40.sp)
                            Text(f.name, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                            Text("${f.fileCount} files · ${sizeText(f.bytes)} · made ${ageText(f.created)}",
                                style = MaterialTheme.typography.bodySmall)
                            if (stars > 0) Text("⭐ $stars starred, will be kept", style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { toDelete.add(f); index++ },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete") }
            },
            dismissButton = { OutlinedButton(onClick = { index++ }) { Text("Keep") } },
        )
    } else if (toDelete.isEmpty()) {
        LaunchedEffect(Unit) { onDone(emptyList()) }
    } else {
        val files = toDelete.sumOf { it.fileCount }
        val bytes = toDelete.sumOf { it.bytes }
        AlertDialog(
            onDismissRequest = onLater,
            title = { Text("Delete ${toDelete.size} folder${if (toDelete.size == 1) "" else "s"}?") },
            text = {
                Text(
                    "$files files, ${sizeText(bytes)}. They go to Recently deleted, where you can restore them for " +
                        "${DayStore.BIN_DAYS} days. Starred files are kept in Download › Day Folder Starred."
                )
            },
            confirmButton = {
                Button(
                    onClick = { onDone(toDelete.map { it.dir }) },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { onDone(emptyList()) }) { Text("Keep everything") } },
        )
    }
}

/** Shown when you share files to Day Folder from another app. */
@Composable
fun ShareTargetDialog(count: Int, folders: List<DayFolder>, onPick: (File?) -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text("Save $count file${if (count == 1) "" else "s"} to…") },
        text = {
            LazyColumn(Modifier.heightIn(max = 380.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(null) },
                    ) { Text("＋  New folder for today", Modifier.padding(14.dp), fontWeight = FontWeight.SemiBold) }
                }
                items(folders, key = { it.dir.absolutePath }) { f ->
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().clickable { onPick(f.dir) },
                    ) { Text("📁  ${f.name}", Modifier.padding(14.dp)) }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
    )
}

@Composable
fun CrashScreen(report: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.systemBarsPadding().padding(20.dp)) {
            Text("😵 Day Folder crashed last time", fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("Sorry about that. Copy or share this report and send it to Claude so it can be fixed.",
                style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { copyText(ctx, "Crash report", report) }) { Text("Copy") }
                OutlinedButton(onClick = {
                    ctx.startActivity(Intent.createChooser(
                        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, report), "Share crash report"))
                }) { Text("Share") }
                TextButton(onClick = onDismiss) { Text("Dismiss") }
            }
            Spacer(Modifier.height(12.dp))
            Card(Modifier.weight(1f).fillMaxWidth()) {
                Text(report, Modifier.verticalScroll(rememberScrollState()).padding(12.dp),
                    fontFamily = FontFamily.Monospace, fontSize = 11.sp)
            }
        }
    }
}
