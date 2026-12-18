package com.gokhanergun.indirici

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Info(val title: String, val thumb: String?, val sub: String)

private fun clipUrl(ctx: Context): String? {
    return try {
        val cm = ctx.getSystemService(ClipboardManager::class.java)
        val t = cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() ?: return null
        extractUrls(t).firstOrNull()
    } catch (_: Exception) {
        null
    }
}

private fun fetchInfo(url: String): Info {
    val req = YoutubeDLRequest(url)
    req.addOption("--no-playlist")
    val vi = YoutubeDL.getInstance().getInfo(req)
    val dur = fmtDur(vi.duration)
    val up = vi.uploader ?: ""
    return Info(vi.title ?: url, vi.thumbnail, listOf(up, dur).filter { it.isNotBlank() }.joinToString(" • "))
}

@Composable
fun HomeScreen(shared: String?, consume: () -> Unit) {
    val ctx = LocalContext.current
    val p = App.prefs
    val scope = rememberCoroutineScope()

    var text by rememberSaveable { mutableStateOf("") }
    var mode by rememberSaveable { mutableStateOf(p.s("mode")) }
    var vq by rememberSaveable { mutableStateOf(p.s("vq")) }
    var vf by rememberSaveable { mutableStateOf(p.s("vf")) }
    var af by rememberSaveable { mutableStateOf(p.s("af")) }
    var aq by rememberSaveable { mutableStateOf(p.s("aq")) }
    var info by remember { mutableStateOf<Info?>(null) }
    var infoBusy by remember { mutableStateOf(false) }
    var infoErr by remember { mutableStateOf<String?>(null) }

    val jobs by Dl.jobs.collectAsState()
    val ready by App.ready.collectAsState()
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    LaunchedEffect(shared) {
        if (shared != null) {
            text = if (text.isBlank()) shared else text + "\n" + shared
            consume()
        }
    }
    LaunchedEffect(Unit) {
        delay(500)
        if (p.b("clipboard") && text.isBlank()) clipUrl(ctx)?.let { text = it }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("İndirici", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text(
                "Video ve müziği binlerce siteden indir",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (!ready) {
            item {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (App.initError == null) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(12.dp))
                        }
                        Text(App.initError ?: "İndirme motoru hazırlanıyor… (ilk açılışta biraz sürer)")
                    }
                }
            }
        }

        item {
            Panel {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it; info = null; infoErr = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Bağlantı(lar) — her satıra bir tane") },
                    minLines = 2,
                    maxLines = 6,
                    shape = RoundedCornerShape(14.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        val u = clipUrl(ctx)
                        if (u != null) text = if (text.isBlank()) u else text + "\n" + u
                        else Toast.makeText(ctx, "Panoda bağlantı yok", Toast.LENGTH_SHORT).show()
                    }) {
                        Icon(Icons.Rounded.ContentPaste, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Yapıştır")
                    }
                    OutlinedButton(onClick = { text = ""; info = null; infoErr = null }) {
                        Icon(Icons.Rounded.Close, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Temizle")
                    }
                    OutlinedButton(
                        enabled = ready && !infoBusy,
                        onClick = {
                            val u = extractUrls(text).firstOrNull()
                            if (u == null) {
                                Toast.makeText(ctx, "Önce bir bağlantı gir", Toast.LENGTH_SHORT).show()
                            } else {
                                infoBusy = true; infoErr = null; info = null
                                scope.launch {
                                    try {
                                        info = withContext(Dispatchers.IO) { fetchInfo(u) }
                                    } catch (e: Throwable) {
                                        infoErr = (e.message ?: "Bilgi alınamadı").lines()
                                            .lastOrNull { it.isNotBlank() }?.take(200)
                                    }
                                    infoBusy = false
                                }
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.Search, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (infoBusy) "…" else "Bilgi")
                    }
                }
            }
        }

        info?.let { i ->
            item {
                Panel {
                    if (i.thumb != null) {
                        AsyncImage(
                            model = i.thumb,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(14.dp)),
                        )
                    }
                    Text(i.title, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (i.sub.isNotBlank()) {
                        Text(i.sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        infoErr?.let { e ->
            item { Panel { Text("⚠ $e", color = MaterialTheme.colorScheme.error) } }
        }

        item {
            Panel {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Opt.mode.forEach { (k, n) ->
                        FilterChip(selected = mode == k, onClick = { mode = k }, label = { Text(n) })
                    }
                }
                if (mode == "video") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pick("Kalite", vq, Opt.vq, { vq = it }, Modifier.weight(1f))
                        Pick("Format", vf, Opt.vf, { vf = it }, Modifier.weight(1f))
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pick("Format", af, Opt.af, { af = it }, Modifier.weight(1f))
                        Pick("Kalite", aq, Opt.aq, { aq = it }, Modifier.weight(1f))
                    }
                }
            }
        }

        item {
            Button(
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(16.dp),
                onClick = {
                    val urls = extractUrls(text)
                    if (urls.isEmpty()) {
                        Toast.makeText(ctx, "Geçerli bir bağlantı bulunamadı", Toast.LENGTH_SHORT).show()
                    } else {
                        if (Build.VERSION.SDK_INT >= 33 &&
                            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        urls.forEach { Dl.enqueue(ctx, Req(it, mode, vq, vf, af, aq)) }
                        Toast.makeText(ctx, "${urls.size} indirme sıraya eklendi", Toast.LENGTH_SHORT).show()
                        text = ""; info = null
                    }
                },
            ) {
                Icon(Icons.Rounded.Download, null)
                Spacer(Modifier.width(8.dp))
                Text("İndir", style = MaterialTheme.typography.titleMedium)
            }
        }

        if (jobs.isNotEmpty()) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("İndirmeler", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { Dl.clearFinished() }) { Text("Bitenleri temizle") }
                }
            }
            items(jobs.reversed(), key = { it.id }) { j -> JobCard(j) }
        }

        item { Signature() }
    }
}

@Composable
private fun JobCard(j: Job) {
    val ctx = LocalContext.current
    val active = j.st == St.QUEUED || j.st == St.RUNNING
    Panel {
        Text(j.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(j.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        if (active) {
            LinearProgressIndicator(progress = { j.progress }, modifier = Modifier.fillMaxWidth())
        }
        val status = when (j.st) {
            St.QUEUED -> "Sırada…"
            St.RUNNING -> "%${(j.progress * 100).toInt()} • ${j.note}" +
                (if (j.eta >= 0) " • ${fmtEta(j.eta)}" else "")
            St.DONE -> "✓ Tamamlandı — İndirilenler/Indirici klasörüne kaydedildi"
            St.FAILED -> "✕ ${j.note}"
            St.CANCELED -> "İptal edildi"
        }
        Text(
            status,
            style = MaterialTheme.typography.bodySmall,
            color = if (j.st == St.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row {
            if (active) TextButton(onClick = { Dl.cancel(j.id) }) { Text("İptal") }
            if (j.st == St.FAILED || j.st == St.CANCELED) {
                TextButton(onClick = { Dl.retry(ctx, j.id) }) {
                    Icon(Icons.Rounded.Refresh, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Tekrar dene")
                }
            }
            if (!active) TextButton(onClick = { Dl.remove(j.id) }) { Text("Kaldır") }
        }
    }
}
