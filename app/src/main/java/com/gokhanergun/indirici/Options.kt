package com.gokhanergun.indirici

import java.util.Locale

object Opt {
    val vq = listOf(
        "best" to "En iyi", "2160" to "4K (2160p)", "1440" to "1440p", "1080" to "1080p",
        "720" to "720p", "480" to "480p", "360" to "360p", "240" to "240p", "144" to "144p",
    )
    val vf = listOf(
        "mp4" to "MP4", "mkv" to "MKV", "webm" to "WEBM", "mov" to "MOV", "avi" to "AVI", "flv" to "FLV",
    )
    val af = listOf(
        "mp3" to "MP3", "m4a" to "M4A (AAC)", "aac" to "AAC", "opus" to "OPUS",
        "vorbis" to "OGG (Vorbis)", "flac" to "FLAC (kayıpsız)", "wav" to "WAV", "alac" to "ALAC",
        "best" to "Orijinal (dönüştürme yok)",
    )
    val aq = listOf(
        "0" to "En iyi", "320" to "320 kbps", "256" to "256 kbps", "192" to "192 kbps",
        "160" to "160 kbps", "128" to "128 kbps", "96" to "96 kbps", "64" to "64 kbps",
    )
    val limit = listOf(
        "" to "Sınırsız", "500K" to "500 KB/sn", "1M" to "1 MB/sn", "2M" to "2 MB/sn",
        "5M" to "5 MB/sn", "10M" to "10 MB/sn",
    )
    val template = listOf(
        "title" to "Başlık", "title_id" to "Başlık [id]",
        "uploader" to "Kanal - Başlık", "playlist" to "Sıra no - Başlık",
    )
    val channel = listOf("stable" to "Kararlı", "nightly" to "Nightly", "master" to "Master")
    val mode = listOf("video" to "Video", "audio" to "Ses / Müzik")
}

fun extractUrls(t: String): List<String> {
    val r = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
    val found = r.findAll(t).map { it.value.trimEnd(',', ')', '.', '"', '\'') }.toList()
    if (found.isNotEmpty()) return found.distinct()
    return t.lines().map { it.trim() }
        .filter { it.isNotEmpty() && !it.contains(' ') && it.contains('.') }
        .map { "https://$it" }.distinct()
}

fun fmtSize(b: Long): String {
    if (b < 1024) return "$b B"
    val kb = b / 1024.0
    if (kb < 1024) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024
    if (mb < 1024) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024)
}

fun fmtEta(s: Long): String {
    if (s < 0) return ""
    val m = s / 60
    val sec = s % 60
    return if (m > 0) "${m}dk ${sec}sn" else "${sec}sn"
}

fun fmtDur(sec: Int): String {
    if (sec <= 0) return ""
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%d:%02d", m, s)
}
