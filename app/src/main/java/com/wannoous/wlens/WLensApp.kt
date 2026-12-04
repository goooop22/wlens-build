package com.wannoous.wlens

import android.app.Application
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import com.wannoous.wlens.data.Indexer
import com.wannoous.wlens.settings.SettingsRepository
import com.wannoous.wlens.work.IndexWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class WLensApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @Volatile private var scanQueued = false

    override fun onCreate() {
        super.onCreate()
        IndexWorker.schedule(this)
        // Incremental scan when new images appear while the app is alive
        contentResolver.registerContentObserver(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true,
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean, uri: Uri?) { queueScan() }
            }
        )
        queueScan()
    }

    fun requestScan() = queueScan()

    private fun queueScan() {
        if (java.io.File(filesDir, "perf_noscan").exists()) return
        if (scanQueued) return
        scanQueued = true
        appScope.launch {
            delay(1500) // debounce bursts
            try {
                val prefs = SettingsRepository(this@WLensApp).prefs.first()
                if (prefs.autoScan) {
                    // a backlog of unread shots: hand it to the foreground service so the phone does not freeze it when the app is left
                    val backlog = com.wannoous.wlens.data.AppDb.get(this@WLensApp).shots().pendingOcrPrio(emptyList(), 1).isNotEmpty()
                    if (backlog && com.wannoous.wlens.work.IndexService.start(this@WLensApp)) return@launch
                    Indexer.incremental(this@WLensApp, prefs)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Throwable) {
            } finally {
                scanQueued = false
            }
        }
    }
}
