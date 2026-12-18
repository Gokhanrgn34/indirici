package com.gokhanergun.indirici

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.flow.MutableStateFlow

class App : Application() {
    companion object {
        lateinit var prefs: Prefs
        val ready = MutableStateFlow(false)

        @Volatile
        var initError: String? = null
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        HistStore.load()

        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("progress", "İndirme ilerlemesi", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel("done", "İndirme sonuçları", NotificationManager.IMPORTANCE_DEFAULT)
        )

        Thread {
            try {
                YoutubeDL.getInstance().init(this)
                FFmpeg.getInstance().init(this)
                ready.value = true
            } catch (e: Throwable) {
                initError = "Motor başlatılamadı: ${e.message}"
                return@Thread
            }
            // yt-dlp'yi arada bir kendiliğinden güncelle (siteler sık değişir).
            try {
                val last = prefs.s("lastUpd").toLongOrNull() ?: 0L
                val day = 12L * 60 * 60 * 1000
                if (prefs.b("autoUpdate") && System.currentTimeMillis() - last > day) {
                    updateYtDlp(this)
                    prefs.set("lastUpd", System.currentTimeMillis().toString())
                }
            } catch (_: Throwable) {
            }
        }.start()
    }
}

fun updateYtDlp(ctx: android.content.Context): String {
    val ch = when (App.prefs.s("channel")) {
        "nightly" -> YoutubeDL.UpdateChannel.NIGHTLY
        "master" -> YoutubeDL.UpdateChannel.MASTER
        else -> YoutubeDL.UpdateChannel.STABLE
    }
    val r = YoutubeDL.getInstance().updateYoutubeDL(ctx, ch)
    return r?.toString() ?: "tamam"
}
