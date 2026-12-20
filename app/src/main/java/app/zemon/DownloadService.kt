package app.zemon

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.zemon.data.DlStatus
import app.zemon.data.DownloadManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

/** Keeps the process alive and shows progress while episodes are downloading. */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE_ALL -> { Injekt.get<DownloadManager>().pauseAll(); return START_NOT_STICKY }
            ACTION_CANCEL_ALL -> { Injekt.get<DownloadManager>().cancelAllActive(); return START_NOT_STICKY }
        }
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Downloads", NotificationManager.IMPORTANCE_LOW))
        ServiceCompat.startForeground(
            this, NOTIF_ID, build("Zemon", "…", 0, true),
            if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0,
        )
        val dm = Injekt.get<DownloadManager>()
        job?.cancel()
        job = scope.launch {
            combine(dm.entries, dm.progress) { e, p -> e to p }.collect { (entries, prog) ->
                val active = entries.filter { it.status == DlStatus.QUEUED || it.status == DlStatus.DOWNLOADING }
                if (active.isEmpty()) {
                    ServiceCompat.stopForeground(this@DownloadService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return@collect
                }
                val cur = active.firstOrNull { it.status == DlStatus.DOWNLOADING } ?: active.first()
                val p = prog[cur.id]
                nm.notify(
                    NOTIF_ID,
                    build(
                        cur.animeTitle + " · " + cur.episodeName,
                        "${active.size} / ${entries.size}",
                        ((p ?: 0f) * 100).toInt(),
                        p == null,
                    ),
                )
            }
        }
        return START_NOT_STICKY
    }

    private fun build(title: String, text: String, percent: Int, indeterminate: Boolean) =
        NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(text)
            .setProgress(100, percent, indeterminate)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, label("Pause all"), actionIntent(ACTION_PAUSE_ALL, 1))
            .addAction(0, label("Cancel all"), actionIntent(ACTION_CANCEL_ALL, 2))
            .setContentIntent(
                PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE),
            )
            .build()

    private fun label(s: String) = app.zemon.ui.Tr.t(Injekt.get<app.zemon.data.Store>().lang.value, s)

    private fun actionIntent(action: String, code: Int) =
        PendingIntent.getService(this, code, Intent(this, DownloadService::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE)

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "downloads"
        private const val NOTIF_ID = 42
        private const val ACTION_PAUSE_ALL = "app.zemon.PAUSE_ALL"
        private const val ACTION_CANCEL_ALL = "app.zemon.CANCEL_ALL"
    }
}
