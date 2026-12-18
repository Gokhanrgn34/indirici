package com.gokhanergun.indirici

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/** İndirmeler sürerken uygulamanın arka planda öldürülmemesi için ön plan servisi. */
class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    private fun build(count: Int, avg: Float): android.app.Notification {
        val pi = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val pct = (avg * 100).toInt().coerceIn(0, 100)
        return NotificationCompat.Builder(this, "progress")
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("İndirici")
            .setContentText(if (count == 0) "Hazırlanıyor…" else "$count indirme sürüyor • %$pct")
            .setProgress(100, pct, count == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(this, 1, build(0, 0f), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        if (!started) {
            started = true
            val nm = getSystemService(NotificationManager::class.java)
            scope.launch {
                Dl.jobs.collect { list ->
                    val active = list.filter { it.st == St.RUNNING || it.st == St.QUEUED }
                    if (active.isEmpty()) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    } else {
                        nm.notify(1, build(active.size, active.map { it.progress }.average().toFloat()))
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
