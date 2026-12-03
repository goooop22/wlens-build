package com.wannoous.wlens.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.util.Log
import androidx.core.content.FileProvider
import com.wannoous.wlens.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Self-update from the public repo Wannoous/wlens-updates: it holds only the latest APK and version.json.
 * version.json: {"versionCode":9,"versionName":"1.4","notes":["..",".."],"url":"WLens.apk","sha256":"..","size":123}
 * ("url" may be relative to version.json). Nothing is downloaded or installed without the user tapping the button.
 */
object Updater {
    const val DEFAULT_URL = "https://raw.githubusercontent.com/Wannoous/wlens-updates/main/version.json"
    private const val TAG = "WLensUpdate"

    /** Debug builds only: the test points this at a local server. */
    @Volatile var urlOverride: String? = null

    data class Info(val versionCode: Int, val versionName: String, val notes: List<String>, val url: String, val sha256: String, val size: Long)

    sealed class State {
        object Idle : State()
        object Checking : State()
        object UpToDate : State()
        data class Available(val info: Info) : State()
        data class Downloading(val info: Info, val done: Long, val total: Long) : State()
        data class Ready(val info: Info, val path: String) : State()
        data class Error(val info: Info?, val reason: String) : State()
    }

    val state = MutableStateFlow<State>(State.Idle)
    /** "weekly" | "monthly" | "manual" */
    val frequency = MutableStateFlow("monthly")
    val lastCheck = MutableStateFlow(0L)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null
    @Volatile private var loaded = false

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences("wlens_update", Context.MODE_PRIVATE)

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val p = sp(ctx)
        frequency.value = p.getString("freq", "monthly") ?: "monthly"
        lastCheck.value = p.getLong("lastCheck", 0L)
    }

    fun setFrequency(ctx: Context, f: String) {
        sp(ctx).edit().putString("freq", f).apply()
        frequency.value = f
    }

    /** True when the chosen interval has passed since the last successful check (never for "manual"). */
    fun due(ctx: Context): Boolean {
        load(ctx)
        val days = when (frequency.value) { "weekly" -> 7L; "monthly" -> 30L; else -> return false }
        return System.currentTimeMillis() - lastCheck.value > days * 24L * 3600L * 1000L
    }

    private fun versionUrl(): String = (if (BuildConfig.DEBUG) urlOverride else null) ?: DEFAULT_URL

    private fun open(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000; c.readTimeout = 30000
        c.setRequestProperty("Cache-Control", "no-cache")
        c.instanceFollowRedirects = true
        return c
    }

    /** Looks at version.json only; never downloads the APK. */
    fun check(ctx: Context, manual: Boolean) {
        load(ctx)
        val cur = state.value
        if (cur is State.Checking || cur is State.Downloading) return
        if (manual) state.value = State.Checking
        scope.launch {
            try {
                val base = versionUrl()
                val c = open(if (base == DEFAULT_URL) base + "?t=" + System.currentTimeMillis() else base)
                if (c.responseCode != 200) throw IllegalStateException("http " + c.responseCode)
                val j = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                val notes = ArrayList<String>()
                val n = j.opt("notes")
                if (n is org.json.JSONArray) for (i in 0 until n.length()) notes.add(n.getString(i))
                else if (n is String && n.isNotBlank()) notes.addAll(n.lines().filter { it.isNotBlank() })
                var url = j.getString("url")
                if (!url.startsWith("http")) url = URL(URL(base), url).toString()
                val info = Info(j.getInt("versionCode"), j.optString("versionName", ""), notes, url, j.optString("sha256", "").lowercase(), j.optLong("size", 0L))
                val now = System.currentTimeMillis()
                sp(ctx).edit().putLong("lastCheck", now).apply()
                lastCheck.value = now
                state.value = if (info.versionCode > BuildConfig.VERSION_CODE) State.Available(info) else State.UpToDate
                Log.i(TAG, "checked: remote=${info.versionCode} local=${BuildConfig.VERSION_CODE} -> ${state.value.javaClass.simpleName}")
            } catch (e: Throwable) {
                Log.e(TAG, "check failed: ${e.javaClass.simpleName}: ${e.message}")
                // a silent (automatic) check that fails shows nothing; a manual one tells the user
                if (manual) state.value = State.Error(null, "check") else if (state.value is State.Checking) state.value = State.Idle
            }
        }
    }

    fun download(ctx: Context) {
        val info = when (val s = state.value) {
            is State.Available -> s.info
            is State.Error -> s.info ?: return
            else -> return
        }
        val app = ctx.applicationContext
        state.value = State.Downloading(info, 0L, info.size)
        job = scope.launch {
            try {
                val dir = File(app.cacheDir, "updates"); dir.mkdirs()
                dir.listFiles()?.forEach { it.delete() }
                val part = File(dir, "wlens-update.apk.part")
                val c = open(info.url)
                if (c.responseCode != 200) throw IllegalStateException("http " + c.responseCode)
                val total = if (c.contentLengthLong > 0) c.contentLengthLong else info.size
                val md = MessageDigest.getInstance("SHA-256")
                var done = 0L
                var lastTick = 0L
                c.inputStream.use { ins ->
                    part.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (true) {
                            val n = ins.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n); md.update(buf, 0, n); done += n
                            val t = System.currentTimeMillis()
                            if (t - lastTick > 150) { lastTick = t; state.value = State.Downloading(info, done, total) }
                        }
                    }
                }
                if (info.size > 0 && done != info.size) throw IllegalStateException("size $done != ${info.size}")
                val hex = md.digest().joinToString("") { "%02x".format(it) }
                if (info.sha256.isNotEmpty() && hex != info.sha256) throw IllegalStateException("sha256 mismatch")
                val apk = File(dir, "wlens-update.apk")
                if (!part.renameTo(apk)) throw IllegalStateException("rename failed")
                state.value = State.Ready(info, apk.absolutePath)
                Log.i(TAG, "downloaded ${apk.length()} bytes, sha256 ok")
            } catch (e: Throwable) {
                Log.e(TAG, "download failed: ${e.javaClass.simpleName}: ${e.message}")
                File(File(app.cacheDir, "updates"), "wlens-update.apk.part").delete()
                state.value = State.Error(info, "download")
            }
        }
    }

    /** Opens the system installer for the downloaded file; first asks for the "install unknown apps" permission when it is missing. */
    fun install(ctx: Context) {
        val s = state.value as? State.Ready ?: return
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            Log.i(TAG, "install permission missing: opening the system page")
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + ctx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            return
        }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".updates", File(s.path))
        Log.i(TAG, "opening installer for ${s.info.versionName}")
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
