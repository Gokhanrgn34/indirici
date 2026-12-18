package com.gokhanergun.indirici

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

enum class St { QUEUED, RUNNING, DONE, FAILED, CANCELED }

data class Job(
    val id: String,
    val url: String,
    val title: String,
    val st: St,
    val progress: Float,
    val eta: Long,
    val note: String,
    val label: String,
)

data class Req(val url: String, val mode: String, val vq: String, val vf: String, val af: String, val aq: String)

object Dl {
    val jobs = MutableStateFlow<List<Job>>(emptyList())

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = AtomicInteger(0)
    private val lock = Any()
    private val reqs = ConcurrentHashMap<String, Req>()

    private fun upd(id: String, f: (Job) -> Job) {
        jobs.update { l -> l.map { if (it.id == id) f(it) else it } }
    }

    fun enqueue(ctx: Context, r: Req) {
        val app = ctx.applicationContext
        val id = UUID.randomUUID().toString()
        reqs[id] = r
        val label = if (r.mode == "audio") {
            r.af.uppercase() + " • " + (if (r.aq == "0") "En iyi" else r.aq + " kbps")
        } else {
            (if (r.vq == "best") "En iyi" else r.vq + "p") + " • " + r.vf.uppercase()
        }
        jobs.update { it + Job(id, r.url, r.url, St.QUEUED, 0f, -1, "Sırada", label) }
        try {
            ContextCompat.startForegroundService(app, Intent(app, DownloadService::class.java))
        } catch (_: Exception) {
        }
        scope.launch { run(app, id, r) }
    }

    fun cancel(id: String) {
        upd(id) { if (it.st == St.QUEUED || it.st == St.RUNNING) it.copy(st = St.CANCELED, note = "İptal edildi") else it }
        try {
            YoutubeDL.getInstance().destroyProcessById(id)
        } catch (_: Throwable) {
        }
    }

    fun retry(ctx: Context, id: String) {
        val r = reqs[id] ?: return
        remove(id)
        enqueue(ctx, r)
    }

    fun remove(id: String) {
        jobs.update { l -> l.filter { it.id != id } }
        reqs.remove(id)
    }

    fun clearFinished() {
        jobs.update { l -> l.filter { it.st == St.QUEUED || it.st == St.RUNNING } }
    }

    private suspend fun run(ctx: Context, id: String, r: Req) {
        val p = App.prefs
        // Sıra bekle (aynı anda en fazla N indirme).
        var got = false
        while (!got) {
            if (jobs.value.firstOrNull { it.id == id }?.st != St.QUEUED) return
            synchronized(lock) {
                if (running.get() < p.i("maxParallel").coerceAtLeast(1)) {
                    running.incrementAndGet()
                    got = true
                }
            }
            if (!got) delay(400)
        }
        upd(id) { it.copy(st = St.RUNNING, note = "Başlıyor…") }
        val tmp = File(ctx.getExternalFilesDir(null) ?: ctx.cacheDir, "tmp/$id").apply { mkdirs() }
        try {
            // Motor hazır olana kadar bekle.
            var waited = 0
            while (!App.ready.value) {
                App.initError?.let { throw IllegalStateException(it) }
                delay(250)
                waited += 250
                if (waited > 90_000) throw IllegalStateException("İndirme motoru başlatılamadı")
            }
            if (p.b("wifiOnly") && !onWifi(ctx)) {
                throw IllegalStateException("“Sadece Wi-Fi” açık ama Wi-Fi bağlı değil")
            }
            val req = buildRequest(r, tmp, p)
            YoutubeDL.getInstance().execute(req, id) { progress: Float, eta: Long, line: String ->
                parseTitle(line)?.let { t -> upd(id) { it.copy(title = t) } }
                val note = noteFor(line)
                upd(id) {
                    it.copy(
                        progress = if (progress >= 0f) (progress / 100f).coerceIn(0f, 1f) else it.progress,
                        eta = eta,
                        note = note ?: it.note,
                    )
                }
            }

            if (jobs.value.firstOrNull { it.id == id }?.st == St.CANCELED) return
            upd(id) { it.copy(note = "Kaydediliyor…", progress = 1f) }

            val skip = mutableSetOf("part", "ytdl", "json", "temp", "tmp")
            if (p.b("thumb")) skip += listOf("jpg", "jpeg", "webp", "png")
            val files = tmp.walkTopDown().filter { it.isFile && it.extension.lowercase() !in skip }.toList()
            if (files.isEmpty()) throw IllegalStateException("Dosya oluşmadı (içerik indirilemedi olabilir)")

            val title = jobs.value.firstOrNull { it.id == id }?.title?.takeIf { it != r.url }
            for (f in files) {
                val (uri, mime) = saveToDownloads(ctx, f)
                HistStore.add(
                    Hist(
                        title = title ?: f.nameWithoutExtension, name = f.name, uri = uri.toString(),
                        mime = mime, size = f.length(), time = System.currentTimeMillis(), mode = r.mode,
                    )
                )
            }
            upd(id) { it.copy(st = St.DONE, progress = 1f, eta = -1, note = "Tamamlandı") }
            notifyDone(ctx, id, title ?: files.first().nameWithoutExtension, true, "İndirilenler/Indirici klasörüne kaydedildi")
        } catch (e: Throwable) {
            if (jobs.value.firstOrNull { it.id == id }?.st == St.CANCELED) return
            val msg = friendly(e.message ?: "Bilinmeyen hata")
            upd(id) { it.copy(st = St.FAILED, note = msg) }
            val t = jobs.value.firstOrNull { it.id == id }?.title ?: r.url
            notifyDone(ctx, id, t, false, msg)
        } finally {
            running.decrementAndGet()
            tmp.deleteRecursively()
        }
    }

    private fun friendly(raw: String): String {
        val line = raw.lines().lastOrNull { it.contains("ERROR") }
            ?: raw.lines().lastOrNull { it.isNotBlank() } ?: raw
        return when {
            line.contains("Unsupported URL", true) -> "Bu bağlantı desteklenmiyor."
            line.contains("DRM", true) -> "Bu içerik DRM korumalı, indirilemez."
            line.contains("Sign in", true) || line.contains("login", true) ->
                "Bu içerik için giriş gerekiyor."
            line.contains("Private", true) -> "Bu içerik özel, erişilemiyor."
            else -> line.take(240)
        }
    }

    private fun onWifi(ctx: Context): Boolean {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val n = cm.activeNetwork ?: return false
        val c = cm.getNetworkCapabilities(n) ?: return false
        return c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    private fun buildRequest(r: Req, dir: File, p: Prefs): YoutubeDLRequest {
        val q = YoutubeDLRequest(r.url)
        val tpl = when (p.s("template")) {
            "title_id" -> "%(title).150B [%(id)s]"
            "uploader" -> "%(uploader).60B - %(title).120B"
            "playlist" -> "%(playlist_index&{} - |)s%(title).150B"
            else -> "%(title).180B"
        }
        q.addOption("-o", File(dir, "$tpl.%(ext)s").absolutePath)
        q.addOption(if (p.b("playlist")) "--yes-playlist" else "--no-playlist")
        q.addOption("--no-mtime")
        q.addOption("--concurrent-fragments", p.i("fragments").coerceIn(1, 16).toString())
        if (p.s("limit").isNotBlank()) q.addOption("--limit-rate", p.s("limit"))
        if (p.s("proxy").isNotBlank()) q.addOption("--proxy", p.s("proxy").trim())

        if (r.mode == "audio") {
            q.addOption("-f", "ba/b")
            q.addOption("-x")
            q.addOption("--audio-format", r.af)
            q.addOption("--audio-quality", if (r.aq == "0") "0" else "${r.aq}K")
        } else {
            val h = if (r.vq == "best") "" else "[height<=${r.vq}]"
            q.addOption("-f", "bv*$h+ba/b$h/bv*+ba/b")
            when (r.vf) {
                "mp4" -> {
                    q.addOption("-S", "res,vcodec:h264,acodec:m4a")
                    q.addOption("--merge-output-format", "mp4/mkv")
                }
                "webm" -> q.addOption("--merge-output-format", "webm/mkv")
                "mkv" -> q.addOption("--merge-output-format", "mkv")
                else -> {
                    q.addOption("--merge-output-format", "mkv")
                    q.addOption("--recode-video", r.vf)
                }
            }
            if (p.b("subs")) {
                q.addOption("--write-subs")
                q.addOption("--sub-langs", p.s("subLangs").ifBlank { "tr,en" })
                if (p.b("embedSubs")) q.addOption("--embed-subs")
            }
        }
        if (p.b("thumb")) {
            q.addOption("--embed-thumbnail")
            q.addOption("--convert-thumbnails", "jpg")
        }
        if (p.b("meta")) q.addOption("--embed-metadata")
        if (p.b("chapters")) q.addOption("--embed-chapters")
        if (p.b("sponsor")) q.addOption("--sponsorblock-remove", "sponsor,selfpromo,interaction")

        p.s("extra").trim().split(Regex("\\s+")).filter { it.isNotBlank() }.forEach { q.addOption(it) }
        return q
    }

    private val destRe = Regex("""\[(?:download|ExtractAudio|VideoConvertor)] Destination: (.+)""")
    private val mergeRe = Regex("""\[Merger] Merging formats into "(.+)"""")

    private fun parseTitle(line: String): String? {
        val path = destRe.find(line)?.groupValues?.get(1) ?: mergeRe.find(line)?.groupValues?.get(1) ?: return null
        val n = File(path.trim()).nameWithoutExtension.replace(Regex("""\.f\d+$"""), "")
        return n.ifBlank { null }
    }

    private val speedRe = Regex("""at\s+(\S+/s)""")

    private fun noteFor(line: String): String? = when {
        line.contains("[download]") && line.contains("%") ->
            "İndiriliyor" + (speedRe.find(line)?.groupValues?.get(1)?.let { " • $it" } ?: "")
        line.contains("[Merger]") -> "Video ve ses birleştiriliyor…"
        line.contains("[ExtractAudio]") -> "Ses dönüştürülüyor…"
        line.contains("[VideoConvertor]") -> "Video dönüştürülüyor…"
        line.contains("[EmbedThumbnail]") || line.contains("[ThumbnailsConvertor]") -> "Kapak resmi ekleniyor…"
        line.contains("[Metadata]") -> "Bilgiler ekleniyor…"
        line.contains("[SponsorBlock]") -> "Reklam bölümleri kesiliyor…"
        line.contains("[info]") || line.contains("Extracting") -> "Bağlantı çözümleniyor…"
        else -> null
    }

    private fun saveToDownloads(ctx: Context, file: File): Pair<Uri, String> {
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
            ?: "application/octet-stream"
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/Indirici")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val res = ctx.contentResolver
        val uri = res.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv)
            ?: throw IllegalStateException("Dosya kaydedilemedi")
        res.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
        val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
        res.update(uri, done, null, null)
        return uri to mime
    }

    private fun notifyDone(ctx: Context, id: String, title: String, ok: Boolean, msg: String) {
        if (!App.prefs.b("notify")) return
        val pi = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, "done")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(if (ok) "İndirme tamamlandı" else "İndirme başarısız")
            .setContentText(title)
            .setStyle(NotificationCompat.BigTextStyle().bigText("$title\n$msg"))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try {
            ctx.getSystemService(NotificationManager::class.java).notify(id.hashCode(), n)
        } catch (_: Exception) {
        }
    }
}
