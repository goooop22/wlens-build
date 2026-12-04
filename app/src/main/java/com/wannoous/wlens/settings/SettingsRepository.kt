package com.wannoous.wlens.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.ds by preferencesDataStore(name = "wlens_settings")

data class Prefs(
    val ocrArabic: Boolean = true,
    val ocrEnglish: Boolean = true,
    val autoScan: Boolean = true,
    val indexNotif: Boolean = true,   // keep the quiet foreground notification while a big backlog is read
    val scope: Int = 0,               // 0 screenshots, 1 all photos, 2 folder
    val scopeFolder: String = "",     // RELATIVE_PATH prefix when scope = 2 (legacy single folder)
    val scopeFolders: Set<String> = emptySet(),  // RELATIVE_PATH prefixes picked in the scan-folder sheet when scope = 2
    val themeMode: Int = 0,           // 0 system, 1 light, 2 dark
    val pureBlack: Boolean = true,
    val scheme: Int = -1,             // -1 dynamic (wallpaper), else seed index
    val uiLang: String = "",          // "" system, "ar", "en"
    val appLock: Boolean = false,
    val sectionLockOn: Boolean = false,        // master switch for per-section locks
    val lockedSections: Set<String> = emptySet(),
    val sectionOrder: List<String> = emptyList(),
    val sectionHidden: Set<String> = emptySet(),  // section chips the user hid from the Home strip
    val typeOrder: List<String> = emptyList(),   // data-type chips on Home (URL, PHONE, EMAIL, ACCOUNT), user order
    val typeHidden: Set<String> = emptySet(),    // data types the user switched off completely
    val layouts: Map<String, Int> = emptyMap()   // shots per row, saved per screen
) {
    /** Sections that currently need unlocking (empty when the master switch is off). */
    val activeLocks: Set<String> get() = if (sectionLockOn) lockedSections else emptySet()
}

class SettingsRepository(private val context: Context) {
    private object K {
        val OCR_AR = booleanPreferencesKey("ocr_ar")
        val OCR_EN = booleanPreferencesKey("ocr_en")
        val AUTO_SCAN = booleanPreferencesKey("auto_scan")
        val INDEX_NOTIF = booleanPreferencesKey("index_notif")
        val SCOPE = intPreferencesKey("scope")
        val SCOPE_FOLDER = stringPreferencesKey("scope_folder")
        val SCOPE_FOLDERS = stringPreferencesKey("scope_folders")
        val THEME = intPreferencesKey("theme_mode")
        val PURE = booleanPreferencesKey("pure_black")
        val SCHEME = intPreferencesKey("scheme")
        val LANG = stringPreferencesKey("ui_lang")
        val LOCK = booleanPreferencesKey("app_lock")
        val SEC_LOCK_ON = booleanPreferencesKey("sec_lock_on")
        val SEC_LOCKED = stringPreferencesKey("sec_locked")
        val SEC_ORDER = stringPreferencesKey("sec_order")
        val SEC_HIDDEN = stringPreferencesKey("sec_hidden")
        val LAYOUTS = stringPreferencesKey("layouts")
        val TYPE_ORDER = stringPreferencesKey("type_order")
        val TYPE_HIDDEN = stringPreferencesKey("type_hidden")
    }

    val prefs: Flow<Prefs> = context.ds.data.map { p ->
        Prefs(
            ocrArabic = p[K.OCR_AR] ?: true,
            ocrEnglish = p[K.OCR_EN] ?: true,
            autoScan = p[K.AUTO_SCAN] ?: true,
            indexNotif = p[K.INDEX_NOTIF] ?: true,
            scope = p[K.SCOPE] ?: 0,
            scopeFolder = p[K.SCOPE_FOLDER] ?: "",
            scopeFolders = (p[K.SCOPE_FOLDERS] ?: "").split('\n').filter { it.isNotBlank() }.toSet(),
            themeMode = p[K.THEME] ?: 0,
            pureBlack = p[K.PURE] ?: true,
            scheme = p[K.SCHEME] ?: -1,
            uiLang = p[K.LANG] ?: "",
            appLock = p[K.LOCK] ?: false,
            sectionLockOn = p[K.SEC_LOCK_ON] ?: false,
            lockedSections = (p[K.SEC_LOCKED] ?: "").split(',').filter { it.isNotBlank() }.toSet(),
            sectionOrder = (p[K.SEC_ORDER] ?: "").split(',').filter { it.isNotBlank() },
            sectionHidden = (p[K.SEC_HIDDEN] ?: "").split(',').filter { it.isNotBlank() }.toSet(),
            typeOrder = (p[K.TYPE_ORDER] ?: "").split(',').filter { it.isNotBlank() },
            typeHidden = (p[K.TYPE_HIDDEN] ?: "").split(',').filter { it.isNotBlank() }.toSet(),
            layouts = (p[K.LAYOUTS] ?: "").split(',').mapNotNull { e -> e.split('=').takeIf { it.size == 2 }?.let { it[0] to (it[1].toIntOrNull() ?: return@let null) } }.toMap()
        )
    }

    suspend fun setOcrArabic(v: Boolean) = context.ds.edit { it[K.OCR_AR] = v }
    suspend fun setOcrEnglish(v: Boolean) = context.ds.edit { it[K.OCR_EN] = v }
    suspend fun setAutoScan(v: Boolean) = context.ds.edit { it[K.AUTO_SCAN] = v }
    /** Also mirrored into plain SharedPreferences so the foreground service can read it without suspending. */
    suspend fun setIndexNotif(v: Boolean) {
        context.getSharedPreferences("wlens_ocr", Context.MODE_PRIVATE).edit().putBoolean("indexNotif", v).apply()
        context.ds.edit { it[K.INDEX_NOTIF] = v }
    }
    suspend fun setScope(v: Int, folder: String = "") = context.ds.edit { it[K.SCOPE] = v; it[K.SCOPE_FOLDER] = folder }
    suspend fun setScopeFolders(folders: Set<String>) = context.ds.edit { it[K.SCOPE_FOLDERS] = folders.joinToString("\n") }
    suspend fun setThemeMode(v: Int) = context.ds.edit { it[K.THEME] = v }
    suspend fun setPureBlack(v: Boolean) = context.ds.edit { it[K.PURE] = v }
    suspend fun setScheme(v: Int) = context.ds.edit { it[K.SCHEME] = v }
    suspend fun setUiLang(v: String) = context.ds.edit { it[K.LANG] = v }
    suspend fun setAppLock(v: Boolean) = context.ds.edit { it[K.LOCK] = v }
    suspend fun setSectionLockOn(v: Boolean) = context.ds.edit { it[K.SEC_LOCK_ON] = v }
    suspend fun setSectionLocked(key: String, v: Boolean) = context.ds.edit {
        val cur = (it[K.SEC_LOCKED] ?: "").split(',').filter { s -> s.isNotBlank() }.toMutableSet()
        if (v) { cur.add(key); it[K.SEC_LOCK_ON] = true } else cur.remove(key)
        it[K.SEC_LOCKED] = cur.joinToString(",")
    }
    suspend fun setLayout(screen: String, cols: Int) = context.ds.edit {
        val cur = (it[K.LAYOUTS] ?: "").split(',').filter { e -> e.contains('=') }.associate { e -> e.substringBefore('=') to e.substringAfter('=') }.toMutableMap()
        cur[screen] = cols.toString()
        it[K.LAYOUTS] = cur.entries.joinToString(",") { e -> e.key + "=" + e.value }
    }
    suspend fun setSectionOrder(keys: List<String>) = context.ds.edit { it[K.SEC_ORDER] = keys.joinToString(",") }
    suspend fun setSectionHidden(keys: Set<String>) = context.ds.edit { it[K.SEC_HIDDEN] = keys.joinToString(",") }
    suspend fun setTypeOrder(keys: List<String>) = context.ds.edit { it[K.TYPE_ORDER] = keys.joinToString(",") }
    suspend fun setTypeHidden(keys: Set<String>) = context.ds.edit { it[K.TYPE_HIDDEN] = keys.joinToString(",") }

    /** Restore every preference from a backup in one write. */
    suspend fun restoreAll(p: Prefs) = context.ds.edit {
        it[K.OCR_AR] = p.ocrArabic; it[K.OCR_EN] = p.ocrEnglish; it[K.AUTO_SCAN] = p.autoScan; it[K.INDEX_NOTIF] = p.indexNotif
        it[K.SCOPE] = p.scope; it[K.SCOPE_FOLDER] = p.scopeFolder
        it[K.SCOPE_FOLDERS] = p.scopeFolders.joinToString("\n")
        it[K.THEME] = p.themeMode; it[K.PURE] = p.pureBlack; it[K.SCHEME] = p.scheme
        it[K.LANG] = p.uiLang; it[K.LOCK] = p.appLock; it[K.SEC_LOCK_ON] = p.sectionLockOn
        it[K.SEC_LOCKED] = p.lockedSections.joinToString(",")
        it[K.SEC_ORDER] = p.sectionOrder.joinToString(","); it[K.SEC_HIDDEN] = p.sectionHidden.joinToString(",")
        it[K.TYPE_ORDER] = p.typeOrder.joinToString(","); it[K.TYPE_HIDDEN] = p.typeHidden.joinToString(",")
        it[K.LAYOUTS] = p.layouts.entries.joinToString(",") { e -> e.key + "=" + e.value }
    }
}
