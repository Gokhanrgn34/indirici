package com.gokhanergun.indirici

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun openFile(ctx: Context, h: Hist) {
    try {
        val i = Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse(h.uri), h.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    } catch (_: Exception) {
        Toast.makeText(ctx, "Bu dosyayı açacak uygulama bulunamadı", Toast.LENGTH_SHORT).show()
    }
}

private fun shareFile(ctx: Context, h: Hist) {
    try {
        val i = Intent(Intent.ACTION_SEND).setType(h.mime)
            .putExtra(Intent.EXTRA_STREAM, Uri.parse(h.uri))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, "Paylaş").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: Exception) {
        Toast.makeText(ctx, "Paylaşılamadı", Toast.LENGTH_SHORT).show()
    }
}

private fun deleteFile(ctx: Context, h: Hist) {
    try {
        ctx.contentResolver.delete(Uri.parse(h.uri), null, null)
    } catch (_: Exception) {
    }
    HistStore.remove(h)
}

@Composable
fun LibraryScreen() {
    val ctx = LocalContext.current
    var q by remember { mutableStateOf("") }
    var toDelete by remember { mutableStateOf<Hist?>(null) }
    val all = HistStore.items
    val list = all.filter { q.isBlank() || it.title.contains(q, true) || it.name.contains(q, true) }
    val df = remember { SimpleDateFormat("dd MMM yyyy HH:mm", Locale("tr")) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "İndirilenler",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    try {
                        ctx.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    } catch (_: Exception) {
                    }
                }) {
                    Icon(Icons.Rounded.FolderOpen, null, Modifier.size(18.dp))
                    Text("  Klasör")
                }
            }
            Text(
                "Dosyalar Download/Indirici klasörüne kaydedilir.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (all.size > 4) {
            item {
                OutlinedTextField(
                    value = q, onValueChange = { q = it }, modifier = Modifier.fillMaxWidth(),
                    label = { Text("Ara") }, singleLine = true, shape = RoundedCornerShape(14.dp),
                )
            }
        }
        if (list.isEmpty()) {
            item {
                Panel { Text("Henüz indirilen bir şey yok. İndir sekmesinden başla.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        items(list, key = { it.uri }) { h ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (h.mode == "audio") Icons.Rounded.MusicNote else Icons.Rounded.Videocam,
                        null, tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        h.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(start = 10.dp),
                    )
                }
                Text(
                    "${fmtSize(h.size)} • ${df.format(Date(h.time))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row {
                    IconButton(onClick = { openFile(ctx, h) }) { Icon(Icons.Rounded.PlayArrow, "Aç") }
                    IconButton(onClick = { shareFile(ctx, h) }) { Icon(Icons.Rounded.Share, "Paylaş") }
                    IconButton(onClick = { toDelete = h }) { Icon(Icons.Rounded.Delete, "Sil") }
                }
            }
        }
        item { Signature() }
    }

    toDelete?.let { h ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Silinsin mi?") },
            text = { Text("“${h.title}” dosyası telefondan da silinecek.") },
            confirmButton = { TextButton(onClick = { deleteFile(ctx, h); toDelete = null }) { Text("Sil") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Vazgeç") } },
        )
    }
}
