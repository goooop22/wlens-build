package com.wannoous.wlens.data

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.MediaStore
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File
import com.wannoous.wlens.categorize.Categorizer
import com.wannoous.wlens.settings.Prefs
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Normalizer

object Indexer {

    private val latin by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    @Volatile private var tessApi: TessBaseAPI? = null

    /** Tesseract with the bundled Arabic model, extracted from assets on first use. */
    @Synchronized
    private fun tesseract(context: Context): TessBaseAPI? {
        tessApi?.let { return it }
        return try {
            val dir = File(context.filesDir, "tess")
            val td = File(dir, "tessdata")
            td.mkdirs()
            val model = File(td, "ara.traineddata")
            if (!model.exists() || model.length() < 100000) {
                context.assets.open("tessdata/ara.traineddata").use { i ->
                    model.outputStream().use { o -> i.copyTo(o) }
                }
            }
            val api = TessBaseAPI()
            if (api.init(dir.absolutePath, "ara")) { tessApi = api; api } else { api.end(); null }
        } catch (e: Exception) { null }
    }

    private val arabicRe = Regex("[\\u0600-\\u06FF]")
    private val latinRe = Regex("[A-Za-z]")

    class Found(
        val id: Long, val uri: String, val name: String, val path: String,
        val dateAdded: Long, val width: Int, val height: Int, val sizeBytes: Long
    )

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
                val isShot = lower.contains("screenshot") || lower.contains("لقطة")
                val keep = when (prefs.scope) {
                    1 -> true
                    2 -> prefs.scopeFolder.isNotEmpty() && path.startsWith(prefs.scopeFolder, ignoreCase = true)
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
        } catch (e: Exception) { null }
    }

    private fun normalize(s: String): String {
        var t = Normalizer.normalize(s, Normalizer.Form.NFKC)
        t = t.replace("[\\u064B-\\u0652\\u0670]".toRegex(), "") // Arabic diacritics
        t = t.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ى', 'ي').replace('ة', 'ه')
        return t.lowercase().replace("\\s+".toRegex(), " ").trim()
    }

    /** Full incremental pass: reconcile MediaStore with DB, then OCR up to [ocrLimit] new shots. */
    suspend fun incremental(context: Context, prefs: Prefs, ocrLimit: Int = 40): Int = withContext(Dispatchers.IO) {
        val db = AppDb.get(context)
        val dao = db.shots()

        // seed default collections
        for (col in AppDb.DEFAULT_COLLECTIONS) db.collections().insertIgnore(col)

        val found = queryImages(context, prefs)
        val foundIds = found.map { it.id }.toHashSet()

        // drop rows that vanished from the store (unless the user trashed them from the app)
        val known = dao.indexState()
        for (st in known) {
            if (st.id !in foundIds) {
                dao.delete(st.id)
                AppDb.ftsDelete(db, st.id)
                db.tags().clearShot(st.id)
            }
        }

        // insert new rows (incremental: existing rows keep their index)
        var newCount = 0
        for (f in found) {
            val inserted = dao.insertIgnore(
                Shot(f.id, f.uri, f.name, f.path, f.dateAdded, f.width, f.height, f.sizeBytes)
            )
            if (inserted != -1L) newCount++
        }

        // OCR the pending ones, newest first
        if (prefs.ocrArabic || prefs.ocrEnglish) {
            val pending = dao.pendingOcr(ocrLimit)
            for (shot in pending) {
                try {
                    ocrOne(context, db, shot, prefs)
                } catch (e: Exception) {
                    dao.upsert(shot.copy(ocrDone = true, text = ""))
                }
            }
        }
        newCount
    }

    private suspend fun ocrOne(context: Context, db: AppDb, shot: Shot, prefs: Prefs) = withContext(Dispatchers.IO) {
        val bmp = loadBitmap(context, shot.uri)
        if (bmp == null) {
            db.shots().upsert(shot.copy(ocrDone = true))
            return@withContext
        }
        val image = InputImage.fromBitmap(bmp, 0)
        val parts = ArrayList<String>()
        var flags = 0
        if (prefs.ocrArabic) {
            try {
                val api = tesseract(context)
                if (api == null) {
                    Log.w("WLensOCR", "tesseract init FAILED for ${shot.name}")
                } else {
                    api.setImage(bmp)
                    val t = (api.utF8Text ?: "").trim()
                    api.clear()
                    Log.i("WLensOCR", "tess ${shot.name}: ${t.length} chars: ${t.take(120)}")
                    if (t.isNotEmpty()) {
                        parts.add(t)
                        if (arabicRe.containsMatchIn(t)) flags = flags or 1
                        if (latinRe.containsMatchIn(t)) flags = flags or 2
                    }
                }
            } catch (e: Exception) {
                Log.e("WLensOCR", "tess error ${shot.name}: ${e.javaClass.simpleName}: ${e.message}")
            }
        }
        if (prefs.ocrEnglish) {
            try {
                val r = Tasks.await(latin.process(image))
                val t = r.text.trim()
                Log.i("WLensOCR", "mlkit ${shot.name}: ${t.length} chars")
                if (t.isNotEmpty()) {
                    parts.add(t)
                    if (latinRe.containsMatchIn(t)) flags = flags or 2
                    if (arabicRe.containsMatchIn(t)) flags = flags or 1
                }
            } catch (e: Exception) { }
        }
        val text = parts.joinToString("\n")
        val sig = if (text.isBlank()) "" else normalize(text).take(160)
        val cat = if (shot.catManual) shot.category else Categorizer.categorize(shot.name, shot.path, text)
        db.shots().upsert(shot.copy(text = text, ocrDone = true, langFlags = flags, category = cat, textSig = sig))
        AppDb.ftsUpsert(db, shot.id, shot.name, text)
        bmp.recycle()
    }

    fun buildMatchQuery(raw: String): String? {
        val tokens = normalize(raw).split(' ').filter { it.isNotBlank() }
        if (tokens.isEmpty()) return null
        return tokens.joinToString(" AND ") { t ->
            val safe = t.replace("\"", "")
            "\"$safe*\""
        }
    }
}
