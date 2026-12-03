package com.wannoous.wlens.work

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import com.wannoous.wlens.MainActivity
import com.wannoous.wlens.R
import com.wannoous.wlens.data.AppDb
import com.wannoous.wlens.data.Indexer
import com.wannoous.wlens.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Keeps the process alive while a backlog of unread shots is being read, so the phone does not freeze the scan when the user
 * leaves the app. Shows one quiet ongoing notification (no sound, low importance) and removes it when the backlog is done.
 */
class IndexService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            startForeground(NOTIF_ID, notification(this, -1), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } catch (e: Exception) {
            Log.e("WLensSvc", "startForeground failed: ${e.javaClass.simpleName}: ${e.message}")
            running = false; stopSelf(); return START_NOT_STICKY
        }
        running = true
        Log.i("WLensSvc", "service started")
        if (job?.isActive != true) {
            job = scope.launch {
                val nm = getSystemService(NotificationManager::class.java)
                val dao = AppDb.get(this@IndexService).shots()
                val ticker = launch {
                    while (true) {
                        delay(3000)
                        val left = try { dao.pendingCountFlow().first() } catch (e: Exception) { -1 }
                        nm.notify(NOTIF_ID, notification(this@IndexService, left))
                    }
                }
                try {
                    val prefs = SettingsRepository(this@IndexService).prefs.first()
                    if (prefs.autoScan) Indexer.incremental(this@IndexService, prefs)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    Log.e("WLensSvc", "scan failed: ${e.javaClass.simpleName}: ${e.message}")
                } finally {
                    ticker.cancel()
                    running = false
                    Log.i("WLensSvc", "service done")
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.coroutineContext[Job]?.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "wlens_index"
        private const val NOTIF_ID = 4201
        @Volatile var running = false

        fun notification(ctx: Context, left: Int): Notification {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CHANNEL) == null) {
                val ch = NotificationChannel(CHANNEL, ctx.getString(R.string.index_channel), NotificationManager.IMPORTANCE_LOW)
                ch.setSound(null, null); ch.enableVibration(false); ch.setShowBadge(false)
                nm.createNotificationChannel(ch)
            }
            val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            return Notification.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_index)
                .setContentTitle(ctx.getString(R.string.index_title))
                .setContentText(if (left > 0) ctx.getString(R.string.index_left, left) else ctx.getString(R.string.index_working))
                .setOngoing(true).setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_PROGRESS)
                .setContentIntent(open)
                .build()
        }

        /** True when the service was started; false when the system refused (app not in the foreground). */
        fun start(ctx: Context): Boolean {
            // the user can turn the notification (and so the service) off in settings: indexing then runs only while the app is open
            if (!ctx.getSharedPreferences("wlens_ocr", Context.MODE_PRIVATE).getBoolean("indexNotif", true)) {
                Log.i("WLensSvc", "start skipped: notification switch is off")
                return false
            }
            return startNow(ctx)
        }

        private fun startNow(ctx: Context): Boolean = try {
            ctx.startForegroundService(Intent(ctx, IndexService::class.java)); Log.i("WLensSvc", "start requested"); true
        } catch (e: Exception) {
            Log.e("WLensSvc", "start refused: ${e.javaClass.simpleName}: ${e.message}"); false
        }
    }
}
