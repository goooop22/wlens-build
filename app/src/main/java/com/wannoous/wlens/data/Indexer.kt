package com.wannoous.wlens.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import com.wannoous.wlens.categorize.Categorizer
import com.wannoous.wlens.categorize.ChatUi
import com.wannoous.wlens.settings.Prefs
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.text.Normalizer

object Indexer {

    @Volatile private var tessApi: TessBaseAPI? = null
    @Volatile private var tessLangs: String = ""

    /** Tesseract with bundled models, extracted from assets on first use. Language set follows the OCR toggles. */
    @Synchronized
    private fun tesseract(context: Context, arabic: Boolean, english: Boolean): TessBaseAPI? {
        val langs = when {
            arabic && english -> "ara+eng"
            arabic -> "ara"
            else -> "eng"
        }
        tessApi?.let { if (tessLangs == langs) return it; it.recycle(); tessApi = null }
        return try {
            val dir = File(context.filesDir, "tess")
            val td = File(dir, "tessdata")
            td.mkdirs()
            // bump when bundled models change; wipes stale extracted copies on upgrade
            val ver = File(td, ".modelver")
            if (!ver.exists() || ver.readText().trim() != "5") {
                td.listFiles()?.forEach { it.delete() }
                ver.writeText("5")
            }
            for (name in listOf("ara.traineddata", "eng.traineddata")) {
                val model = File(td, name)
                val stale = !model.exists() || (name.endsWith(".traineddata") && model.length() < 100000)
                if (stale) {
                    Log.i("WLensOCR", "copying asset tessdata/$name")
                    context.assets.open("tessdata/$name").use { i ->
                        model.outputStream().use { o -> i.copyTo(o) }
                    }
                    Log.i("WLensOCR", "copied $name -> ${model.length()} bytes")
                }
            }
            val api = TessBaseAPI()
            // Tesseract4Android 4.9.0 (tesseract 5.x); LSTM engine for the fast 4.x LSTM models.
            val oem = TessBaseAPI.OEM_LSTM_ONLY
            val ok = api.init(dir.absolutePath, langs, oem) || api.init(td.absolutePath, langs, oem)
            if (ok) { tessApi = api; tessLangs = langs; api }
            else {
                Log.e("WLensOCR", "init false; dir=${dir.absolutePath} files=${td.list()?.joinToString()}")
                api.recycle(); null
            }
        } catch (t: Throwable) {
            Log.e("WLensOCR", "tesseract() threw: ${t.javaClass.simpleName}: ${t.message}\n${Log.getStackTraceString(t)}")
            null
        }
    }

    private val arabicRe = Regex("[\\u0600-\\u06FF]")
    private val latinRe = Regex("[A-Za-z]")

    /** Device image folders from MediaStore: RELATIVE_PATH -> image count, biggest first. For the scan-folder picker. */
    fun queryImageFolders(context: Context): List<Pair<String, Int>> {
        val counts = HashMap<String, Int>()
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Images.Media.RELATIVE_PATH), null, null, null
        )?.use { c ->
            val i = c.getColumnIndexOrThrow(MediaStore.Images.Media.RELATIVE_PATH)
            while (c.moveToNext()) {
                val path = c.getString(i) ?: ""
                if (path.isNotEmpty()) counts[path] = (counts[path] ?: 0) + 1
            }
        }
        return counts.entries.sortedByDescending { it.value }.map { it.key to it.value }
    }

    class Found(
        val id: Long, val uri: String, val name: String, val path: String,
        val dateAdded: Long, val width: Int, val height: Int, val sizeBytes: Long
    )

    /** Every image id MediaStore currently knows, regardless of scope: used to drop only rows whose photo is really gone. */
    fun allStoreIds(context: Context): HashSet<Long> {
        val ids = HashSet<Long>()
        context.contentResolver.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Images.Media._ID), null, null, null)?.use { c ->
            val i = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            while (c.moveToNext()) ids.add(c.getLong(i))
        }
        return ids
    }

    fun queryImages(context: Context, prefs: Prefs): List<Found> {
        val out = ArrayList<Found>()
        val collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
            MediaStore.Images.Media.SIZE
        )
        val sort = MediaStore.Images.Media.DATE_ADDED + " DESC"
        context.contentResolver.query(collection, projection, null, null, sort)?.use { c ->
            val iId = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val iName = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val iPath = c.getColumnIndexOrThrow(MediaStore.Images.Media.RELATIVE_PATH)
            val iDate = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val iW = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
            val iH = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
            val iSize = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                val name = c.getString(iName) ?: ""
                val path = c.getString(iPath) ?: ""
                val lower = (path + "/" + name).lowercase()
                // default scope = the device Screenshots folder(s) only, decided by the FOLDER path (no file-name matching)
                val isShot = path.lowercase().contains("screenshot") || path.contains("لقطة")
                val keep = when (prefs.scope) {
                    1 -> true
                    2 -> when {
                        prefs.scopeFolders.isNotEmpty() -> prefs.scopeFolders.any { path.startsWith(it, ignoreCase = true) }
                        prefs.scopeFolder.isNotEmpty() -> path.startsWith(prefs.scopeFolder, ignoreCase = true)
                        else -> false
                    }
                    else -> isShot
                }
                if (!keep) continue
                val uri = ContentUris.withAppendedId(collection, id).toString()
                out.add(Found(id, uri, name, path, c.getLong(iDate) * 1000L, c.getInt(iW), c.getInt(iH), c.getLong(iSize)))
            }
        }
        return out
    }

    private fun loadBitmap(context: Context, uri: String): Bitmap? {
        return try {
            val u = Uri.parse(uri)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            val maxDim = 2200
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) > maxDim) sample *= 2
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (e: Throwable) { null }
    }

    fun normalize(s: String): String {
        var t = com.wannoous.wlens.categorize.EntityExtractor.asciiDigits(Normalizer.normalize(s, Normalizer.Form.NFKC))
        t = t.replace("[\\u064B-\\u065F\\u0670]".toRegex(), "") // Arabic diacritics
        t = t.replace("ـ", "") // tatweel
        t = t.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي').replace('ة', 'ه').replace('ؤ', 'و').replace('ئ', 'ي')
        return t.lowercase().replace("\\s+".toRegex(), " ").trim()
    }

    /** Full incremental pass: reconcile MediaStore with DB, then OCR up to [ocrLimit] new shots. */
    private val syncLock = kotlinx.coroutines.sync.Mutex()

    /** True while an activity of the app is visible (set by WLensApp): reading then yields to the UI. */
    @Volatile var uiActive: Boolean = false

    /** Folders (RELATIVE_PATH values) whose unread shots are read first; empty = plain newest first. */
    @Volatile var priorityPaths: List<String> = emptyList()

    suspend fun incremental(context: Context, prefs: Prefs, ocrLimit: Int = 40): Int = withContext(Dispatchers.IO) { syncLock.withLock {
        if (java.io.File(context.filesDir, "perf_noscan").exists()) return@withLock 0
        val pT0 = android.os.SystemClock.elapsedRealtime()
        fun pl(m: String) = Log.i("WLensPerf", "incremental $m t=${android.os.SystemClock.elapsedRealtime() - pT0}ms")
        val db = AppDb.get(context)
        val dao = db.shots()

        // OCR engine or models changed since the last run: re-OCR the whole library once.
        // Heals upgrades from builds whose engine failed and marked shots done with no text.
        val sp = context.getSharedPreferences("wlens_ocr", Context.MODE_PRIVATE)
        if (sp.getString("engineVer", "") != OCR_ENGINE_VER) {
            val n = dao.resetOcrAll()
            Log.i("WLensOCR", "engine $OCR_ENGINE_VER: queued full re-OCR of $n shots")
            sp.edit().putString("engineVer", OCR_ENGINE_VER).putString("chatFix", "3").apply()
        } else if (sp.getString("chatFix", "") != "3") {
            // v1.2.1: chat sections were over-matched by app names in text; re-check only the shots filed as chats.
            // v1.3 (fix 3): keyboard-open chat screens put the composer mid-screen and were filed as generic
            // chats; re-check chat-filed shots so the fixed detector refiles them (e.g. Messenger).
            val n = dao.resetChatShots()
            Log.i("WLensOCR", "chatFix: queued re-check of $n chat-filed shots")
            sp.edit().putString("chatFix", "3").apply()
        }

        // seed default collections
        for (col in AppDb.DEFAULT_COLLECTIONS) db.collections().insertIgnore(col)

        val found = queryImages(context, prefs)
        pl("queryImages n=${found.size}")
        val foundIds = found.map { it.id }.toHashSet()
        // keep-on-remove: a row whose folder left the scope stays; only photos that are really gone from the phone are dropped
        val storeIds = allStoreIds(context)

        // drop rows that vanished from the store (unless the user trashed them from the app)
        val known = dao.indexState()
        pl("indexState n=${known.size} storeIds=${storeIds.size}")
        for (st in known) {
            if (st.trashed) {
                // MediaStore hides trashed items; keep the row. If it reappeared, it was restored elsewhere.
                if (st.id in foundIds) dao.setTrashed(listOf(st.id), false)
            } else if (st.id !in storeIds) {
                dao.delete(st.id)
                AppDb.ftsDelete(db, st.id)
                db.tags().clearShot(st.id)
            }
        }

        // insert new rows (incremental: existing rows keep their index)
        // ...but heal rows whose stored folder path is empty or stale (MediaStore knows the truth):
        // without this, folder scoping can never see them (insertIgnore alone never rewrites path).
        val knownPaths = dao.pathMap().associate { it.id to it.path }
        var healed = 0
        for (f in found) {
            val kp = knownPaths[f.id]
            if (kp != null && kp != f.path) { dao.setPath(f.id, f.path); healed++ }
        }
        if (healed > 0) Log.i("WLensOCR", "healed folder paths on $healed shots")
        pl("deleteLoop+pathHeal done")
        var newCount = 0
        // only shots the table does not know yet, written in batches of one transaction each (was: one insert per photo in the library, every pass)
        val knownIds = known.mapTo(HashSet(known.size * 2)) { it.id }
        val fresh = found.filter { it.id !in knownIds && it.id !in deletedIds } // deletedIds: user deleted it after this pass took its MediaStore snapshot
        for (chunk in fresh.chunked(500)) {
            val res = dao.insertAllIgnore(chunk.map { f -> Shot(f.id, f.uri, f.name, f.path, f.dateAdded, f.width, f.height, f.sizeBytes) })
            newCount += res.count { it != -1L }
        }

        pl("insertLoop done new=$newCount")
        // the user's auto-filing rules for custom groups, loaded once per pass
        val rules = db.collections().allOnce()
            .filter { it.custom && it.rulesOn && it.keywords.isNotBlank() }
            .map { c -> Categorizer.GroupRule(c.key, c.keywords.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }, c.matchAll) }

        // OCR the pending ones, newest first; drain the backlog in batches so an engine
        // upgrade (full reset) completes in one background pass instead of 40-per-open.
        if (prefs.ocrArabic || prefs.ocrEnglish) {
            // a big backlog was just found (first run, many new shots): keep the process alive while it is read
            var svcTried = false
            suspend fun maybeService() {
                if (svcTried || com.wannoous.wlens.work.IndexService.running) return
                val n = dao.pendingOcrPrio(emptyList(), 26).size
                Log.i("WLensSvc", "backlog check: pending>=$n running=${com.wannoous.wlens.work.IndexService.running}")
                if (n > 25) { svcTried = true; com.wannoous.wlens.work.IndexService.start(context) }
            }
            maybeService()
            var processed = 0
            // shots that failed in this pass: skipped so one unreadable image cannot block the backlog behind it
            val failedIds = HashSet<Long>()
            var allFailRuns = 0
            while (processed < 100000) {
                val batch = dao.pendingOcrPrio(priorityPaths, ocrLimit + failedIds.size).filter { it.id !in failedIds }.take(ocrLimit)
                if (batch.isEmpty()) break
                maybeService()
                for (shot in batch) {
                    // while the app is on screen, leave the processor to the UI between images
                    if (uiActive) kotlinx.coroutines.delay(150)
                    try {
                        ocrOne(context, db, shot, prefs, rules)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        // Leave pending: a failed shot must never be marked done-empty. Errors (e.g. out of memory on one huge image)
                        // are caught too: they used to abort the whole pass and leave later scans blocked.
                        Log.e("WLensOCR", "ocrOne threw for ${shot.name}: ${e.javaClass.simpleName}: ${e.message}")
                        if (engineWorked) markUnreadable(context, shot.id)
                    }
                    if (dao.byId(shot.id)?.ocrDone != true) failedIds.add(shot.id)
                }
                processed += batch.size
                val okNow = batch.count { it.id !in failedIds }
                allFailRuns = if (okNow == 0) allFailRuns + 1 else 0
                if (allFailRuns >= 3) break // engine down: stop, retry next pass
            }
        }
        pl("ocr loop done")
        qrBackfill(context, db, dao)
        pl("qrBackfill done")
        // files deleted while this pass was running: drop any row that is gone from the store now
        val storeNow = allStoreIds(context)
        for (st in dao.indexState()) {
            if (!st.trashed && st.id !in storeNow) {
                dao.delete(st.id); AppDb.ftsDelete(db, st.id); db.tags().clearShot(st.id)
            }
        }
        pl("pass end")
        newCount
    } }

    // ---- QR category: images read before QR existed get one background-only scan ----
    private fun qrPrefs(c: Context) = c.getSharedPreferences("wlens_qr", Context.MODE_PRIVATE)
    private val qrDone: HashSet<String> by lazy { HashSet<String>() }
    private var qrLoaded = false
    private fun qrSet(c: Context): HashSet<String> {
        if (!qrLoaded) { qrDone.addAll(qrPrefs(c).getStringSet("done", emptySet()) ?: emptySet()); qrLoaded = true }
        return qrDone
    }
    @Synchronized private fun markQrDone(c: Context, id: Long) { qrSet(c).add(id.toString()); qrPrefs(c).edit().putStringSet("done", HashSet(qrDone)).apply() }

    /** Runs only when nothing is waiting for OCR, in small time-boxed slices, so it never competes with the user's scan. */
    private suspend fun qrBackfill(context: Context, db: AppDb, dao: ShotDao) {
        if (dao.pendingOcr(1).isNotEmpty()) return
        val done = qrSet(context)
        val todo = dao.allLightOnce().filter { it.ocrDone && it.id.toString() !in done }
        if (todo.isEmpty()) return
        val end = System.currentTimeMillis() + 25_000
        var n = 0; var found = 0
        for (s in todo) {
            if (System.currentTimeMillis() > end) break
            kotlinx.coroutines.yield()
            val bmp = loadBitmap(context, s.uri)
            if (bmp != null) {
                val q = com.wannoous.wlens.qr.QrScanner.hasQr(bmp)
                bmp.recycle()
                if (q && dao.fileQr(s.id) > 0) found++
            }
            synchronized(done) { done.add(s.id.toString()) }
            n++
        }
        qrPrefs(context).edit().putStringSet("done", HashSet(done)).apply()
        Log.i("WLensQR", "backfill: scanned $n of ${todo.size} old shots, filed $found as qr")
    }

    /** Shots whose file could not be loaded (twice in a row): still retried each pass, but left out of the "remaining" counter so it can reach 0. */
    /** True once some shot has been read in this process: only then is a failing shot blamed on the shot, not on a dead engine. */
    @Volatile private var engineWorked = false

    val unreadable = kotlinx.coroutines.flow.MutableStateFlow<Set<Long>>(emptySet())

    fun loadUnreadable(context: Context) {
        val raw = context.getSharedPreferences("wlens_ocr", Context.MODE_PRIVATE).getString("unreadable", "") ?: ""
        unreadable.value = unreadable.value + raw.split(',').mapNotNull { it.toLongOrNull() }
    }

    private fun saveUnreadable(context: Context) {
        context.getSharedPreferences("wlens_ocr", Context.MODE_PRIVATE).edit()
            .putString("unreadable", unreadable.value.joinToString(",")).apply()
    }

    private fun markUnreadable(context: Context, id: Long) {
        if (id in unreadable.value) return
        unreadable.value = unreadable.value + id
        saveUnreadable(context)
    }

    private fun clearUnreadable(context: Context, id: Long) {
        if (id !in unreadable.value) return
        unreadable.value = unreadable.value - id
        saveUnreadable(context)
    }

    /** Ids the user deleted from inside the app during this run; a pass that started earlier must not re-insert them. */
    val deletedIds: MutableSet<Long> = java.util.Collections.synchronizedSet(HashSet<Long>())

    /** Bump when the OCR engine or its models change; forces a one-time re-OCR of the whole library. */
    private const val OCR_ENGINE_VER = "paddle5"

    /** User-triggered re-read of one shot with the current engine (skips the exact-copy shortcut). */
    suspend fun rereadShot(context: Context, db: AppDb, shotId: Long, prefs: Prefs): Boolean = withContext(Dispatchers.IO) {
        val shot = db.shots().byId(shotId) ?: return@withContext false
        val rules = db.collections().allOnce()
            .filter { it.rulesOn }
            .map { c -> Categorizer.GroupRule(c.key, c.keywords.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }, c.matchAll) }
        ocrOne(context, db, shot, prefs, rules, forceFresh = true)
        true
    }

    private suspend fun ocrOne(context: Context, db: AppDb, shot: Shot, prefs: Prefs, rules: List<Categorizer.GroupRule> = emptyList(), forceFresh: Boolean = false) = withContext(Dispatchers.IO) {
        val oldPrio = android.os.Process.getThreadPriority(android.os.Process.myTid())
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND)
        try { ocrOneInner(context, db, shot, prefs, rules, forceFresh) } finally { android.os.Process.setThreadPriority(oldPrio) }
    }

    private suspend fun ocrOneInner(context: Context, db: AppDb, shot: Shot, prefs: Prefs, rules: List<Categorizer.GroupRule> = emptyList(), forceFresh: Boolean = false) = withContext(Dispatchers.IO) {
        // one retry after a short wait (permission racing, transient IO) before calling the file unreadable
        val bmp = loadBitmap(context, shot.uri) ?: run { kotlinx.coroutines.delay(500); loadBitmap(context, shot.uri) }
        if (bmp == null) {
            // Leave pending so a later pass retries, but stop counting it as "remaining": it cannot be read now.
            Log.w("WLensOCR", "bitmap load failed twice for ${shot.name}; leaving pending, not counted as remaining")
            markUnreadable(context, shot.id)
            return@withContext
        }
        clearUnreadable(context, shot.id)
        // an exact copy (same fingerprint, byte size and dimensions) that was already read: reuse its result
        val hash0 = try { Dup.dhash(bmp) } catch (e: Exception) { "" }
        if (!forceFresh && hash0.length == 64 && shot.sizeBytes > 0) {
            val twin = db.shots().exactCopyOf(hash0, shot.sizeBytes, shot.width, shot.height, shot.id)
            if (twin != null && twin.text.isNotBlank()) {
                bmp.recycle()
                val cur0 = db.shots().byId(shot.id) ?: return@withContext // deleted while being read: do not bring the row back
                db.shots().upsert(cur0.copy(
                    text = twin.text, ocrDone = true, langFlags = twin.langFlags,
                    category = if (cur0.catManual) cur0.category else twin.category, textSig = twin.textSig, phash = hash0,
                    catRule = if (cur0.catManual) cur0.catRule else twin.catRule,
                    catRuleWords = if (cur0.catManual) cur0.catRuleWords else twin.catRuleWords))
                AppDb.ftsUpsert(db, shot.id, normalize(shot.name), normalize(twin.text))
                Log.i("WLensOCR", "reused text of exact copy for ${shot.name} (from ${twin.name})")
                return@withContext
            }
        }
        var text: String? = null
        var chatApp: String? = null
        // v1.1: PaddleOCR PP-OCRv5 (Arabic-specialized, on-device ONNX) is the primary engine.
        try {
            if (PaddleOcr.init(context)) {
                val rs = context.resources
                fun sysDim(n: String): Int { val id = rs.getIdentifier(n, "dimen", "android"); return if (id > 0) rs.getDimensionPixelSize(id) else 0 }
                val res = PaddleOcr.ocr(bmp, sysDim("status_bar_height"), sysDim("navigation_bar_height"), rs.displayMetrics.widthPixels)
                text = res.text.trim()
                chatApp = ChatUi.detect(res.lines.map { it.text to it.yFrac }, res.top, res.bottom, res.kbOpen, res.mid)
                if (chatApp != null) Log.i("WLensOCR", "chat UI $chatApp detected in ${shot.name}")
                Log.i("WLensOCR", "paddle ${shot.name}: ${text.length} chars: ${text.take(120)}")
            }
        } catch (e: Exception) {
            Log.e("WLensOCR", "paddle error ${shot.name}: ${e.javaClass.simpleName}: ${e.message}")
        }
        // Fallback: Tesseract 5 LSTM (tessdata_fast ara+eng).
        if (text == null) {
            try {
                val api = tesseract(context, prefs.ocrArabic, prefs.ocrEnglish)
                if (api == null) {
                    Log.w("WLensOCR", "tesseract init FAILED for ${shot.name}")
                } else {
                    api.setImage(bmp)
                    text = (api.utF8Text ?: "").trim()
                    api.clear()
                    if (!text.isNullOrBlank()) chatApp = ChatUi.detectText(text)
                    Log.i("WLensOCR", "tess ${shot.name}: ${text.length} chars: ${text.take(120)}")
                }
            } catch (e: Exception) {
                Log.e("WLensOCR", "tess error ${shot.name}: ${e.javaClass.simpleName}: ${e.message}")
            }
        }
        val hash = try { Dup.dhash(bmp) } catch (e: Exception) { "" }
        val hasQr = com.wannoous.wlens.qr.QrScanner.hasQr(bmp)
        markQrDone(context, shot.id)
        bmp.recycle()
        val t = text
        if (t == null) {
            // No engine produced a result: leave pending, never mark a failed shot as done.
            Log.w("WLensOCR", "no OCR engine produced text for ${shot.name}; leaving pending")
            // the engine works for other shots, so this one is the problem: stop counting it as remaining (still retried)
            if (engineWorked) markUnreadable(context, shot.id)
            return@withContext
        }
        engineWorked = true
        var flags = 0
        if (arabicRe.containsMatchIn(t)) flags = flags or 1
        if (latinRe.containsMatchIn(t)) flags = flags or 2
        val sig = if (t.isBlank()) "" else normalize(t).take(160)
        val cur = db.shots().byId(shot.id) ?: return@withContext // deleted while being read: do not bring the row back
        val ruleHit = if (chatApp == null && !t.isBlank()) Categorizer.matchCustom(rules, shot.name, shot.path, t) else null
        val cat = when {
            cur.catManual -> cur.category
            chatApp != null -> chatApp
            ruleHit != null -> ruleHit.key
            hasQr -> "qr"
            t.isBlank() && cur.category != null -> cur.category // nothing read: keep the old filing
            else -> Categorizer.categorize(shot.name, shot.path, t, null)
        }
        db.shots().upsert(cur.copy(
            text = t, ocrDone = true, langFlags = flags, category = cat, textSig = sig, phash = hash,
            catRule = if (ruleHit != null && !cur.catManual) ruleHit.key else if (cat != cur.category || chatApp != null) null else cur.catRule,
            catRuleWords = if (ruleHit != null && !cur.catManual) ruleHit.words.joinToString(",") else if (cat != cur.category || chatApp != null) "" else cur.catRuleWords
        ))
        AppDb.ftsUpsert(db, shot.id, normalize(shot.name), normalize(t))
    }

    private val ARABIC_PREFIXES = listOf("ال", "وال", "بال", "لل", "فال", "كال", "و", "ب", "ل", "ف", "ك")

    /** The old single MATCH string (kept for callers that need one plain query). */
    fun buildMatchQuery(raw: String): String? {
        val tokens = normalize(raw).split(' ').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return null
        return tokens.joinToString(" AND ") { t -> "\"${t.replace("\"", "")}*\"" }
    }

    /** Word forms to look for: the typed word, without a leading ال, and with Arabic attached prefixes. */
    fun wordForms(t: String): List<String> {
        val safe = t.replace("\"", "")
        val bare = if (safe.length > 3 && safe.startsWith("ال")) safe.substring(2) else safe
        val forms = LinkedHashSet<String>()
        forms.add(safe); forms.add(bare)
        if (safe.any { it in '\u0600'..'\u06FF' }) for (p in ARABIC_PREFIXES) forms.add(p + bare)
        return forms.toList()
    }

    /**
     * Search SQL: each typed word must match (any of its forms) and every MATCH is one plain prefix phrase, the only
     * shape known to work on the phone's SQLite full-text search (no OR/AND/parentheses inside MATCH).
     */
    fun buildSearch(raw: String, limit: Int = 400): Pair<String, Array<Any>>? {
        val tokens = normalize(raw).split(' ').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return null
        val args = ArrayList<Any>()
        val sb = StringBuilder("SELECT s.* FROM screenshots s WHERE s.trashed = 0")
        for (t in tokens) {
            val forms = wordForms(t)
            sb.append(" AND s.id IN (")
            sb.append(forms.joinToString(" UNION ") { "SELECT rowid FROM shots_fts WHERE shots_fts MATCH ?" })
            sb.append(")")
            forms.forEach { args.add("\"$it*\"") }
        }
        sb.append(" ORDER BY s.dateAdded DESC LIMIT $limit")
        return sb.toString() to args.toTypedArray()
    }
}
