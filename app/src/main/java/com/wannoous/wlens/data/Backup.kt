package com.wannoous.wlens.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.wannoous.wlens.settings.Prefs
import com.wannoous.wlens.settings.SettingsRepository
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Index backup & restore. The whole OCR index (text, filing, hashes, stars), custom groups, tags
 * and settings as one JSON file in Download/WLens, so an update or reinstall never forces a full
 * re-read. Restore merges by MediaStore id: the rows come from the fresh scan after install, and
 * ids that no longer exist are skipped (the next sync would drop them anyway). The backup's engine
 * stamp is restored as well: if it matches the app's engine nothing is re-read; if it differs, the
 * usual one-time re-read runs in the background with the restored filing already in place.
 */
object Backup {
    private const val FORMAT = 1

    data class SaveResult(val name: String, val uri: Uri, val shots: Int, val bytes: Long)
    data class RestoreResult(val restored: Int, val skipped: Int, val name: String)

    /** Display name of a picked backup file, for the result screens. */
    fun displayName(context: Context, uri: Uri): String =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: "WLens_index.bak"

    /** Writes the backup to Download/WLens; reports (done, total) shots as it goes. */
    suspend fun run(context: Context, db: AppDb, prefs: Prefs, engineVer: String, onProgress: (Int, Int) -> Unit = { _, _ -> }): SaveResult = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("app", "wlens-backup")
        root.put("format", FORMAT)
        root.put("created", System.currentTimeMillis())
        root.put("engineVer", engineVer)

        val ps = JSONObject()
        ps.put("ocrArabic", prefs.ocrArabic)
        ps.put("ocrEnglish", prefs.ocrEnglish)
        ps.put("autoScan", prefs.autoScan)
        ps.put("scope", prefs.scope)
        ps.put("scopeFolder", prefs.scopeFolder)
        ps.put("themeMode", prefs.themeMode)
        ps.put("pureBlack", prefs.pureBlack)
        ps.put("scheme", prefs.scheme)
        ps.put("uiLang", prefs.uiLang)
        ps.put("appLock", prefs.appLock)
        ps.put("sectionLockOn", prefs.sectionLockOn)
        ps.put("lockedSections", prefs.lockedSections.joinToString(","))
        ps.put("sectionOrder", prefs.sectionOrder.joinToString(","))
        ps.put("sectionHidden", prefs.sectionHidden.joinToString(","))
        ps.put("typeOrder", prefs.typeOrder.joinToString(","))
        ps.put("typeHidden", prefs.typeHidden.joinToString(","))
        ps.put("layouts", prefs.layouts.entries.joinToString(",") { it.key + "=" + it.value })
        root.put("settings", ps)

        val cols = JSONArray()
        for (c in db.collections().allOnce()) {
            cols.put(
                JSONObject().put("key", c.key).put("nameAr", c.nameAr).put("nameEn", c.nameEn).put("custom", c.custom)
                    .put("keywords", c.keywords).put("matchAll", c.matchAll).put("rulesOn", c.rulesOn)
            )
        }
        root.put("collections", cols)

        val shots = db.shots().allOnce()
        onProgress(0, shots.size)
        val ss = JSONArray()
        var done = 0
        for (s in shots) {
            ensureActive()
            ss.put(
                JSONObject()
                    .put("id", s.id)
                    .put("text", s.text)
                    .put("ocrDone", s.ocrDone)
                    .put("langFlags", s.langFlags)
                    .put("category", s.category ?: JSONObject.NULL)
                    .put("catManual", s.catManual)
                    .put("textSig", s.textSig)
                    .put("phash", s.phash)
                    .put("starred", s.starred)
                    .put("catRule", s.catRule ?: JSONObject.NULL)
                    .put("catRuleWords", s.catRuleWords)
            )
            done++
            if (done % 100 == 0) onProgress(done, shots.size)
        }
        onProgress(shots.size, shots.size)
        root.put("shots", ss)

        val ts = JSONArray()
        for (t in db.tags().allOnce()) ts.put(JSONObject().put("shotId", t.shotId).put("tag", t.tag))
        root.put("tags", ts)

        val name = "WLens_index_" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".bak"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/octet-stream")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/WLens")
        }
        val payload = root.toString().toByteArray(Charsets.UTF_8)
        ensureActive()
        val resolver = context.contentResolver
        val dl = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        // same name = same day: replace the earlier file instead of letting MediaStore add "(1)".
        // Only files this app created can be deleted without a prompt; others are left (then "(1)" is possible).
        try {
            resolver.query(dl, arrayOf(MediaStore.Downloads._ID),
                MediaStore.Downloads.DISPLAY_NAME + "=? AND " + MediaStore.Downloads.RELATIVE_PATH + " LIKE ?",
                arrayOf(name, Environment.DIRECTORY_DOWNLOADS + "/WLens%"), null)?.use { c ->
                val old = ArrayList<Uri>()
                while (c.moveToNext()) old.add(android.content.ContentUris.withAppendedId(dl, c.getLong(0)))
                for (u in old) try { resolver.delete(u, null, null) } catch (e: Exception) { }
            }
        } catch (e: Exception) { }
        val uri = resolver.insert(dl, values)
            ?: throw IllegalStateException("downloads insert failed")
        try {
            resolver.openOutputStream(uri)?.use { it.write(payload) }
                ?: throw IllegalStateException("downloads write failed")
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        SaveResult(name, uri, shots.size, payload.size.toLong())
    }

    /** Merges a backup into the current index (adds, deletes nothing, skips shots not on this device). Throws when the file is not a W Lens backup. */
    suspend fun restore(context: Context, db: AppDb, settings: SettingsRepository, uri: Uri, onProgress: (Int, Int) -> Unit = { _, _ -> }): RestoreResult = withContext(Dispatchers.IO) {
        val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: throw IllegalArgumentException("unreadable file")
        val root = JSONObject(raw)
        if (root.optString("app") != "wlens-backup") throw IllegalArgumentException("not a wlens backup")

        val ps = root.optJSONObject("settings")
        if (ps != null) settings.restoreAll(
            Prefs(
                ocrArabic = ps.optBoolean("ocrArabic", true),
                ocrEnglish = ps.optBoolean("ocrEnglish", true),
                autoScan = ps.optBoolean("autoScan", true),
                scope = ps.optInt("scope", 0),
                scopeFolder = ps.optString("scopeFolder", ""),
                themeMode = ps.optInt("themeMode", 0),
                pureBlack = ps.optBoolean("pureBlack", true),
                scheme = ps.optInt("scheme", -1),
                uiLang = ps.optString("uiLang", ""),
                appLock = ps.optBoolean("appLock", false),
                sectionLockOn = ps.optBoolean("sectionLockOn", false),
                lockedSections = ps.optString("lockedSections", "").split(',').filter { it.isNotBlank() }.toSet(),
                sectionOrder = ps.optString("sectionOrder", "").split(',').filter { it.isNotBlank() },
                sectionHidden = ps.optString("sectionHidden", "").split(',').filter { it.isNotBlank() }.toSet(),
                typeOrder = ps.optString("typeOrder", "").split(',').filter { it.isNotBlank() },
                typeHidden = ps.optString("typeHidden", "").split(',').filter { it.isNotBlank() }.toSet(),
                layouts = ps.optString("layouts", "").split(',').mapNotNull { e ->
                    e.split('=').takeIf { it.size == 2 }?.let { it[0] to (it[1].toIntOrNull() ?: 3) }
                }.toMap()
            )
        )

        val cols = root.optJSONArray("collections")
        if (cols != null) for (i in 0 until cols.length()) {
            val c = cols.getJSONObject(i)
            db.collections().insertIgnore(
                Collection(
                    c.getString("key"), c.getString("nameAr"), c.getString("nameEn"), c.optBoolean("custom"),
                    c.optString("keywords", ""), c.optBoolean("matchAll"), c.optBoolean("rulesOn", true)
                )
            )
        }

        val restoredIds = HashSet<Long>()
        var seen = 0
        val ss = root.optJSONArray("shots")
        onProgress(0, ss?.length() ?: 0)
        if (ss != null) for (i in 0 until ss.length()) {
            ensureActive()
            val o = ss.getJSONObject(i)
            val id = o.getLong("id")
            val text = o.optString("text", "")
            val n = db.shots().restoreRow(
                id, text, o.optBoolean("ocrDone"), o.optInt("langFlags"),
                if (o.isNull("category")) null else o.getString("category"),
                o.optBoolean("catManual"), o.optString("textSig", ""), o.optString("phash", ""), o.optBoolean("starred"),
                if (o.isNull("catRule")) null else o.getString("catRule"), o.optString("catRuleWords", "")
            )
            if (n > 0) {
                restoredIds.add(id)
                val row = db.shots().byId(id)
                if (row != null) AppDb.ftsUpsert(db, id, Indexer.normalize(row.name), Indexer.normalize(text))
            }
            seen++
            if (seen % 50 == 0) onProgress(seen, ss.length())
        }
        onProgress(ss?.length() ?: 0, ss?.length() ?: 0)

        db.tags().clearAll()
        val ts = root.optJSONArray("tags")
        if (ts != null) {
            val list = ArrayList<Tag>()
            for (i in 0 until ts.length()) {
                val t = ts.getJSONObject(i)
                val shotId = t.getLong("shotId")
                if (shotId in restoredIds) list.add(Tag(shotId, t.getString("tag")))
            }
            if (list.isNotEmpty()) db.tags().addAll(list)
        }

        // engine stamp travels with the backup: same engine = nothing re-read, older = one background re-read
        context.getSharedPreferences("wlens_ocr", Context.MODE_PRIVATE)
            .edit().putString("engineVer", root.optString("engineVer", "")).putString("chatFix", "2").apply()
        RestoreResult(restoredIds.size, seen - restoredIds.size, displayName(context, uri))
    }
}
