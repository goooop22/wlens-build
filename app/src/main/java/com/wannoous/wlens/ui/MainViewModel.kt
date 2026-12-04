package com.wannoous.wlens.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.sqlite.db.SimpleSQLiteQuery
import com.wannoous.wlens.categorize.EntityExtractor
import com.wannoous.wlens.data.*
import com.wannoous.wlens.data.Collection
import com.wannoous.wlens.settings.Prefs
import com.wannoous.wlens.settings.SettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class SearchResult(val shot: Shot, val snippet: String, val matchStart: Int, val matchEnd: Int)

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val db = AppDb.get(app)
    private val dao = db.shots()
    val settings = SettingsRepository(app)

    val prefs: StateFlow<Prefs> = settings.prefs
        .stateIn(viewModelScope, SharingStarted.Eagerly, Prefs())

    private val perfT0 = android.os.SystemClock.elapsedRealtime()
    private var perfEmits = 0
    /** At most one re-emit per [ms]: first value at once, the latest one after the pause. Keeps indexing (one write per image) from reloading big lists constantly. */
    private fun <T> Flow<T>.throttleLatest(ms: Long): Flow<T> = conflate().transform { emit(it); kotlinx.coroutines.delay(ms) }
    /** Same, with a pause that can change: the list reloads slowly while shots are being read (every write would reload every row). */
    private val reloadPauseMs = java.util.concurrent.atomic.AtomicLong(500)
    private fun <T> Flow<T>.throttleLatestDyn(): Flow<T> = conflate().transform { emit(it); kotlinx.coroutines.delay(reloadPauseMs.get()) }

    // light rows (no OCR text) reloaded at most twice a second while the table changes
    val shots: StateFlow<List<Shot>> = dao.tickFlow().throttleLatestDyn().map { dao.allLightOnce() }
        .onEach { perfEmits++; android.util.Log.i("WLensPerf", "shots emit #$perfEmits n=${it.size} t=${android.os.SystemClock.elapsedRealtime() - perfT0}ms") }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val trash: StateFlow<List<Shot>> = dao.trashFlow()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val collections: StateFlow<List<Collection>> = db.collections().allFlow()
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppDb.DEFAULT_COLLECTIONS)

    val categoryCounts: StateFlow<Map<String, Int>> = dao.categoryCountsFlow()
        .map { list -> list.mapNotNull { c -> c.category?.let { it to c.c } }.toMap() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    // unreadable files (could not be loaded) do not count as remaining, so the counter can reach 0
    val pendingCount: StateFlow<Int> = combine(dao.pendingCountFlow(), com.wannoous.wlens.data.Indexer.unreadable) { n, bad -> n to bad }
        .mapLatest { (n, bad) -> if (bad.isEmpty()) n else (n - bad.toList().chunked(900).sumOf { dao.pendingAmong(it) }).coerceAtLeast(0) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    // Home list state lives here (not in HomeScreen) so it survives opening a shot: back returns to the same chip, type filter and scroll spot
    val homeFilter = androidx.compose.runtime.mutableStateOf("all")
    val homeTypeFilter = androidx.compose.runtime.mutableStateOf<com.wannoous.wlens.categorize.Entity.Kind?>(null)
    val homeGrid = androidx.compose.foundation.lazy.grid.LazyGridState()
    // same for the other lists a shot can be opened from: scroll spot survives opening a shot and coming back
    val searchList = androidx.compose.foundation.lazy.LazyListState()
    val searchGrid = androidx.compose.foundation.lazy.grid.LazyGridState()
    var scrollQuery: String = ""
    val dupsList = androidx.compose.foundation.lazy.LazyListState()
    private val listGrids = HashMap<String, androidx.compose.foundation.lazy.grid.LazyGridState>()
    fun gridFor(key: String) = listGrids.getOrPut(key) { androidx.compose.foundation.lazy.grid.LazyGridState() }

    init { com.wannoous.wlens.data.Indexer.loadUnreadable(getApplication()) }
    init { viewModelScope.launch { dao.pendingCountFlow().collect { reloadPauseMs.set(if (it > 0) 4000L else 500L) } } }
    init { viewModelScope.launch { dao.untrashAll() } }

    // ------- delete with undo: the row is hidden at once, the real file delete happens when the snackbar expires -------
    data class PendingDelete(val shot: Shot, val token: Long)
    val pendingDelete = MutableStateFlow<PendingDelete?>(null)
    var deleteCommit: ((Shot) -> Unit)? = null

    fun softDelete(s: Shot) {
        pendingDelete.value?.let { deleteCommit?.invoke(it.shot) }
        viewModelScope.launch {
            dao.setTrashed(listOf(s.id), true)
            pendingDelete.value = PendingDelete(s, System.currentTimeMillis())
        }
    }
    fun undoDelete() {
        val p = pendingDelete.value ?: return
        pendingDelete.value = null
        viewModelScope.launch { dao.setTrashed(listOf(p.shot.id), false) }
    }
    fun commitDelete() {
        val p = pendingDelete.value ?: return
        pendingDelete.value = null
        deleteCommit?.invoke(p.shot)
    }
    fun untrash(ids: List<Long>) = viewModelScope.launch { dao.setTrashed(ids, false) }

    val totalCount: StateFlow<Int> = dao.countFlow()
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    // ------- sections: order, locks, favorites -------
    /** Sections unlocked in this session (cleared when the app goes to the background). */
    val unlocked = MutableStateFlow<Set<String>>(emptySet())

    /** Locked sections whose content is hidden right now. */
    val lockedNow: StateFlow<Set<String>> = combine(prefs, unlocked) { p, u -> p.activeLocks - u }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** Shots that may be shown: everything except locked sections (and favorites when that is locked). */
    val visibleShots: StateFlow<List<Shot>> = combine(shots, lockedNow) { list, lk ->
        if (lk.isEmpty()) list else list.filter { !Sec.hidden(it, lk) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val appKeys: StateFlow<List<String>> = prefs.map { Sec.order(it.sectionOrder, Sec.APPS) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, Sec.APPS)

    val catKeys: StateFlow<List<String>> = combine(prefs, collections) { p, cols ->
        Sec.order(p.sectionOrder, cols.map { it.key })
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val starredCount: StateFlow<Int> = shots.map { l -> l.count { it.starred } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    fun unlockSection(key: String) { unlocked.value = unlocked.value + key }
    fun relockAll() { unlocked.value = emptySet() }
    fun toggleStar(id: Long, v: Boolean) = viewModelScope.launch { dao.setStarred(id, v) }
    fun setSectionOrder(keys: List<String>) = viewModelScope.launch { settings.setSectionOrder(keys) }
    fun setSectionHidden(keys: Set<String>) = viewModelScope.launch { settings.setSectionHidden(keys) }
    fun setTypeOrder(keys: List<String>) = viewModelScope.launch { settings.setTypeOrder(keys) }
    fun setTypeHidden(keys: Set<String>) = viewModelScope.launch { settings.setTypeHidden(keys) }
    fun setSectionLocked(key: String, v: Boolean) = viewModelScope.launch {
        settings.setSectionLocked(key, v)
        if (v) unlocked.value = unlocked.value - key
    }

    // ------- layout (shots per row, per screen) -------
    fun cycleLayout(screen: String, current: Int) = viewModelScope.launch { settings.setLayout(screen, nextCols(current)) }

    val folders: StateFlow<List<FolderCount>> = dao.foldersFlow()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Folders grouped by name (WhatsApp, Telegram, Screenshots, ...), biggest first. */
    val folderGroups: StateFlow<List<FolderGroup>> = folders.map { l ->
        l.groupBy { folderKey(it.path) }.map { (k, v) -> FolderGroup(k, v.sumOf { it.c }) }.sortedByDescending { it.count }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Search only inside these folder groups ([folderKey]s); empty = all folders. Their unread shots are read first. */
    val searchFolders = MutableStateFlow<Set<String>>(emptySet())
    private fun applyPriorityPaths(keys: Set<String>) {
        Indexer.priorityPaths = if (keys.isEmpty()) emptyList() else folders.value.filter { folderKey(it.path) in keys }.map { it.path }
        if (keys.isNotEmpty() && pendingCount.value > 0) scanNow()
    }
    /** Toggle one folder in/out of the scope (sheet rows are multi-select). */
    fun toggleSearchFolder(input: String) {
        val key = if (input.isEmpty()) "" else folderKey(input)
        if (key.isEmpty()) return
        val next = searchFolders.value.let { if (key in it) it - key else it + key }
        searchFolders.value = next
        applyPriorityPaths(next)
    }
    /** Replace the scope with one folder (deeplink) or all folders (empty). */
    fun setSearchFolder(input: String) {
        val key = if (input.isEmpty()) "" else folderKey(input)
        val next = if (key.isEmpty()) emptySet() else setOf(key)
        searchFolders.value = next
        applyPriorityPaths(next)
    }
    fun clearSearchFolders() {
        searchFolders.value = emptySet()
        applyPriorityPaths(emptySet())
    }

    // ------- scan-folder picker (Settings > search scope > specific folders) -------
    /** Device image folders from MediaStore (RELATIVE_PATH to image count), loaded when the picker opens. */
    val scanFolderList = MutableStateFlow<List<Pair<String, Int>>>(emptyList())
    fun loadScanFolders() = viewModelScope.launch(Dispatchers.IO) {
        scanFolderList.value = Indexer.queryImageFolders(getApplication())
        refreshScanFolderStats()
    }

    /** RELATIVE_PATH to (indexed shots, shots still waiting for OCR) - drives the done labels and the Settings progress card. */
    val scanFolderStats = MutableStateFlow<Map<String, Pair<Int, Int>>>(emptyMap())
    private suspend fun refreshScanFolderStats() = withContext(Dispatchers.IO) {
        val m = HashMap<String, IntArray>()
        // first = shots already read; second = shots still waiting. A shot that cannot be loaded (Indexer.unreadable) is not waiting:
        // it is retried in the background but must not keep the folder on "indexing" forever. (first used to count every row, so a
        // folder in progress showed "410 of 410".)
        val bad = Indexer.unreadable.value
        for (r in dao.pathOcr()) {
            val a = m.getOrPut(r.path) { IntArray(2) }
            if (r.ocrDone) a[0]++ else if (r.id !in bad) a[1]++
        }
        scanFolderStats.value = m.mapValues { it.value[0] to it.value[1] }
    }

    /** Apply the ticked folder set: empty = back to the default screenshots scope; otherwise scope 2 over exactly those folders.
     *  Already-indexed data is never dropped (keep-on-remove); newly added folders OCR first. */
    /** The folders the default screenshots scope corresponds to in the sheet (device folders that look like screenshot folders). */
    fun defaultScanFolders(): Set<String> = scanFolderList.value.filter { folderKey(it.first) == "screenshots" || it.first.contains("لقطة") }.map { it.first }.toSet()

    fun applyScanFolders(keys: Set<String>) = viewModelScope.launch {
        val old = prefs.value.scopeFolders
        val defaults = defaultScanFolders()
        if (keys.isEmpty() || keys == defaults) {
            // back to the default scope: the device Screenshots folder(s) only
            settings.setScope(0, "")
            settings.setScopeFolders(emptySet())
            Indexer.priorityPaths = emptyList()
            Indexer.incremental(getApplication(), settings.prefs.first(), ocrLimit = 60)
        } else {
            settings.setScopeFolders(keys)
            settings.setScope(2, "")
            val added = keys - old
            Indexer.priorityPaths = (if (added.isNotEmpty()) added else keys).toList()
            Indexer.incremental(getApplication(), settings.prefs.first(), ocrLimit = 60)
        }
    }

    // ------- search -------
    val query = MutableStateFlow("")
    val filterLang = MutableStateFlow(0)   // 0 all, 1 arabic, 2 english
    val filterWeek = MutableStateFlow(false)

    // re-run the search when the folder changes and (every 2 s) while indexing adds text
    private val folderTick = combine(searchFolders, pendingCount.sample(2000)) { fo, _ -> fo }

    init { viewModelScope.launch { pendingCount.sample(3000).collect { refreshScanFolderStats() } } }

    private val normCache = HashMap<Long, Pair<Int, String>>()
    private companion object { const val FUZZY_POOL = 4000 }

    private val rawQuery = query.debounce(250).distinctUntilChanged()

    val results: StateFlow<List<SearchResult>> =
        combine(rawQuery, filterLang, filterWeek, lockedNow, folderTick) { q, lang, week, lk, fo -> listOf(q, lang, week, lk, fo) }
            .mapLatest { args ->
                val q = args[0] as String
                val lang = args[1] as Int
                val week = args[2] as Boolean
                @Suppress("UNCHECKED_CAST") val lk = args[3] as Set<String>
                @Suppress("UNCHECKED_CAST") val folder = args[4] as Set<String>
                if (q.isBlank()) return@mapLatest emptyList()
                val perfS = android.os.SystemClock.elapsedRealtime()
                try {
                    val (sql, sqlArgs) = Indexer.buildSearch(q) ?: return@mapLatest emptyList()
                    val weekAgo = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
                    val raw = dao.rawSearch(SimpleSQLiteQuery(sql, sqlArgs))
                    android.util.Log.i("WLensSearch", "q='$q' forms=${sqlArgs.size} rawRows=${raw.size}")
                    val ok = { s: Shot -> !Sec.hidden(s, lk) && (folder.isEmpty() || folderKey(s.path) in folder) && (lang == 0 || (s.langFlags and lang) != 0) && (!week || s.dateAdded >= weekAgo) }
                    val exact = raw.filter(ok).map { s -> toResult(s, q) }
                    android.util.Log.i("WLensSearch", "q='$q' folder='$folder' exact=${exact.size}")
                    android.util.Log.i("WLensPerf", "search q='$q' ms=${android.os.SystemClock.elapsedRealtime() - perfS} exact=${exact.size}")
                    exact
                } catch (e: Exception) {
                    android.util.Log.e("WLensSearch", "search failed for '$q': ${e.javaClass.simpleName}: ${e.message}")
                    emptyList()
                }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Changes when the set of read shots changes a lot, so the similar pass reruns after the list loads or indexing progresses (not on every tick). */
    private val readBucket: Flow<Int> = visibleShots.map { l -> val n = l.count { it.ocrDone }; if (n == 0) 0 else 1 + n / 50 }.distinctUntilChanged()

    /** "Show similar results" control: off by default and reset by every new query. */
    val showSimilar = MutableStateFlow(false)
    fun setShowSimilar(v: Boolean) { showSimilar.value = v }
    init { viewModelScope.launch { rawQuery.collect { showSimilar.value = false } } }

    /** Typo-tolerant matches (one slip per word), computed in the background after the exact results are out; never mixed into [results], only shown when the control is on. */
    val similarResults: StateFlow<List<SearchResult>> =
        combine(
            combine(results, rawQuery) { r, q -> r to q },
            combine(filterLang, filterWeek, lockedNow, folderTick, readBucket) { lang, week, lk, fo, _ -> listOf<Any>(lang, week, lk, fo) }
        ) { t, f -> t to f }
            .mapLatest { (t, f) ->
                val (exactList, q) = t
                if (q.isBlank()) return@mapLatest emptyList<SearchResult>()
                val lang = f[0] as Int
                val week = f[1] as Boolean
                @Suppress("UNCHECKED_CAST") val lk = f[2] as Set<String>
                @Suppress("UNCHECKED_CAST") val folder = f[3] as Set<String>
                try {
                    val perfS = android.os.SystemClock.elapsedRealtime()
                    val weekAgo = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
                    val ok = { s: Shot -> !Sec.hidden(s, lk) && (folder.isEmpty() || folderKey(s.path) in folder) && (lang == 0 || (s.langFlags and lang) != 0) && (!week || s.dateAdded >= weekAgo) }
                    val seen = exactList.map { it.shot.id }.toHashSet()
                    val toks = Indexer.normalize(q).split(' ').filter { it.isNotBlank() }
                    // bounded: only the newest FUZZY_POOL read shots that pass the filters are checked (texts fetched in chunks, normalized text cached)
                    val pool = visibleShots.value.asSequence().filter { it.ocrDone && it.id !in seen && ok(it) }.take(FUZZY_POOL).toList()
                    val fuzzy = ArrayList<SearchResult>()
                    for (chunk in pool.chunked(500)) {
                        val texts = dao.textsFor(chunk.map { it.id }).associate { it.id to it.text }
                        for (sh in chunk) {
                            val tx = texts[sh.id] ?: continue
                            if (tx.isBlank()) continue
                            val cached = normCache[sh.id]
                            val norm = if (cached != null && cached.first == tx.hashCode()) cached.second
                                else Indexer.normalize(tx).also { if (normCache.size > 6000) normCache.clear(); normCache[sh.id] = tx.hashCode() to it }
                            if (Fuzzy.matchesAll(toks, norm)) { fuzzy.add(toResult(sh.copy(text = tx), q)); if (fuzzy.size >= 100) break }
                        }
                        if (fuzzy.size >= 100) break
                    }
                    android.util.Log.i("WLensPerf", "similar q='$q' ms=${android.os.SystemClock.elapsedRealtime() - perfS} similar=${fuzzy.size}")
                    fuzzy as List<SearchResult>
                } catch (e: Exception) {
                    android.util.Log.e("WLensSearch", "similar search failed for '$q': ${e.javaClass.simpleName}: ${e.message}")
                    emptyList<SearchResult>()
                }
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private fun toResult(s: Shot, q: String): SearchResult {
        val tokens = q.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        val hay = s.text
        var idx = -1
        var matchLen = 0
        val lowerHay = hay.lowercase()
        for (t in tokens) {
            val i = lowerHay.indexOf(t.lowercase())
            if (i >= 0) { idx = i; matchLen = t.length; break }
        }
        if (idx < 0) {
            val i = s.name.lowercase().indexOf(tokens.firstOrNull()?.lowercase() ?: "")
            if (i >= 0) return SearchResult(s, s.name, i, i + tokens.first().length)
            return SearchResult(s, hay.take(80), -1, -1)
        }
        val from = maxOf(0, idx - 40)
        val to = minOf(hay.length, idx + matchLen + 60)
        return SearchResult(s, hay.substring(from, to), idx - from, idx - from + matchLen)
    }

    // ------- smart suggestions -------
    /** The heavy duplicate searches run when nothing is waiting to be read (each finished read changes the list and would restart them). */
    private val settledShots: Flow<List<Shot>> = combine(visibleShots, pendingCount) { l, p -> l to p }.filter { it.second == 0 }.map { it.first }.distinctUntilChanged { a, b -> a.size == b.size && a.firstOrNull()?.id == b.firstOrNull()?.id && a.count { it.phash.isNotEmpty() } == b.count { it.phash.isNotEmpty() } }

    val dupGroups: StateFlow<List<Dup.Group>> = settledShots.debounce(1500)
        .mapLatest { list -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { val t0 = android.os.SystemClock.elapsedRealtime(); val r = Dup.groups(list, lazyText()); android.util.Log.i("WLensPerf", "dupGroups n=${list.size} ms=${android.os.SystemClock.elapsedRealtime() - t0}"); r } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Choices on the duplicates screen live here so they survive opening a picture and coming back. */
    val dupKept = androidx.compose.runtime.mutableStateListOf<Long>()
    val dupSimilarSel = androidx.compose.runtime.mutableStateListOf<Long>()

    val duplicateCount: StateFlow<Int> = dupGroups.map { g -> g.sumOf { it.dups.size } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    /** Similar-but-not-exact pairs (crop / re-save). Never auto-selected anywhere. */
    val nearDupPairs: StateFlow<List<Pair<Shot, Shot>>> = settledShots.debounce(1500)
        .mapLatest { list -> kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { val t0 = android.os.SystemClock.elapsedRealtime(); val r = Dup.nearPairs(list, textOf = lazyText()); android.util.Log.i("WLensPerf", "nearPairs n=${list.size} ms=${android.os.SystemClock.elapsedRealtime() - t0}"); r } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _reReading = MutableStateFlow<Set<Long>>(emptySet())
    val reReading: StateFlow<Set<Long>> = _reReading

    /** Re-run OCR on one shot with the current engine; the row and FTS update through the normal flows. */
    fun rereadShot(id: Long) {
        if (_reReading.value.contains(id)) return
        viewModelScope.launch {
            _reReading.value = _reReading.value + id
            try { Indexer.rereadShot(getApplication(), db, id, prefs.value) } catch (_: Exception) {
            } finally { _reReading.value = _reReading.value - id }
        }
    }

    /** Text of one shot read straight from the DB when a duplicate candidate needs it (the grid list carries no text). Per computation cache. */
    private fun lazyText(): (Shot) -> String {
        val cache = HashMap<Long, String>()
        return { s ->
            cache.getOrPut(s.id) {
                db.openHelper.readableDatabase.query("SELECT text FROM screenshots WHERE id = ?", arrayOf<Any>(s.id)).use { c -> if (c.moveToFirst()) (c.getString(0) ?: "") else "" }
            }
        }
    }

    // per shot: first value of each data type found in its text (links, phones, emails, bank accounts). Recomputed at most every 3 s, off the main thread.
    private val typeCache = HashMap<Long, Map<com.wannoous.wlens.categorize.Entity.Kind, String>>()
    private val typeLen = HashMap<Long, Int>()
    val typeIndex: StateFlow<Map<Long, Map<com.wannoous.wlens.categorize.Entity.Kind, String>>> = kotlinx.coroutines.flow.flow {
        kotlinx.coroutines.delay(1500)
        emitAll(dao.tickFlow().throttleLatest(3000))
    }.map {
        // incremental: only rows that are new, or whose text length changed (re-read), are scanned for data types; the rest come from the cache
        val t0 = android.os.SystemClock.elapsedRealtime()
        val lens = dao.textLengths()
        val fresh = lens.filter { typeLen[it.id] != it.n }
        for (chunk in fresh.chunked(500)) {
            for (t in dao.textsFor(chunk.map { it.id })) {
                val m = LinkedHashMap<com.wannoous.wlens.categorize.Entity.Kind, String>()
                for (e in EntityExtractor.extract(t.text)) m.putIfAbsent(e.kind, e.value)
                if (m.isNotEmpty()) typeCache[t.id] = m else typeCache.remove(t.id)
            }
            for (c in chunk) typeLen[c.id] = c.n
        }
        val live = lens.mapTo(HashSet(lens.size * 2)) { it.id }
        typeCache.keys.retainAll(live); typeLen.keys.retainAll(live)
        android.util.Log.i("WLensPerf", "typeIndex lens=${lens.size} rescanned=${fresh.size} found=${typeCache.size} total_ms=${android.os.SystemClock.elapsedRealtime() - t0}")
        HashMap(typeCache) as Map<Long, Map<com.wannoous.wlens.categorize.Entity.Kind, String>>
    }
        .flowOn(kotlinx.coroutines.Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val phoneIds: StateFlow<Set<Long>> = typeIndex
        .map { m -> m.filterValues { com.wannoous.wlens.categorize.Entity.Kind.PHONE in it }.keys }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val phoneCount: StateFlow<Int> = combine(visibleShots, phoneIds) { list, ids -> list.count { it.id in ids } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    fun phoneShots(): List<Shot> = visibleShots.value.filter { it.id in phoneIds.value }

    // ------- mutations -------
    fun setCategory(id: Long, cat: String?) = viewModelScope.launch { dao.setCategory(id, cat, true) }

    // ------- bulk move/remove (Home multiselect) -------
    data class BulkEvent(val count: Int, val target: String?, val token: Long)
    val bulkEvent = MutableStateFlow<BulkEvent?>(null)
    private var lastBulk: List<CatState> = emptyList()

    /** Move shots to a section (null = no section). Manual filing sticks across re-indexes. */
    fun bulkMove(ids: List<Long>, target: String?) = viewModelScope.launch {
        if (ids.isEmpty()) return@launch
        lastRemovedId = null
        lastBulk = dao.catStates(ids)
        dao.moveToSection(ids, target)
        bulkEvent.value = BulkEvent(ids.size, target, System.currentTimeMillis())
    }

    private var lastUnstarId: Long? = null
    private var lastRemovedId: Long? = null
    /** Set to the shot id when the user undoes a remove-from-section: the detail screen goes back to that shot. */
    val removalUndone = MutableStateFlow<Long?>(null)

    /** Detail button: take one shot out of the section it was opened from. Favorites only drops the star. Never deletes the image. */
    fun removeFromSection(id: Long, key: String) = viewModelScope.launch {
        lastRemovedId = id
        if (key == Sec.FAV) {
            lastBulk = emptyList()
            lastUnstarId = id
            dao.setStarred(id, false)
            bulkEvent.value = BulkEvent(1, null, System.currentTimeMillis())
        } else {
            lastUnstarId = null
            lastBulk = dao.catStates(listOf(id))
            dao.moveToSection(listOf(id), null)
            bulkEvent.value = BulkEvent(1, null, System.currentTimeMillis())
        }
    }

    /** Restore the filing the last bulk move replaced. */
    fun undoLastBulk() = viewModelScope.launch {
        val old = lastBulk
        lastBulk = emptyList()
        lastUnstarId?.let { dao.setStarred(it, true) }
        lastUnstarId = null
        for (s in old) dao.setCategory(s.id, s.category, s.catManual)
        lastRemovedId?.let { removalUndone.value = it }
        lastRemovedId = null
        bulkEvent.value = null
    }
    fun clearBulkEvent() { lastRemovedId = null; bulkEvent.value = null }

    fun createCollection(nameAr: String, keywords: String = "") = viewModelScope.launch {
        val key = "custom_" + System.currentTimeMillis()
        db.collections().insertIgnore(Collection(key, nameAr, nameAr, custom = true, keywords = keywords))
    }

    /** Rename a custom group and/or change its auto-filing rule. */
    fun updateCollection(key: String, name: String, keywords: String, matchAll: Boolean, rulesOn: Boolean) = viewModelScope.launch {
        db.collections().updateCustom(key, name, keywords, matchAll, rulesOn)
    }

    private fun ruleOf(c: com.wannoous.wlens.data.Collection): com.wannoous.wlens.categorize.Categorizer.GroupRule =
        com.wannoous.wlens.categorize.Categorizer.GroupRule(
            c.key, c.keywords.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }, c.matchAll)

    /** How many already-read shots this rule would file (not manually filed elsewhere). */
    suspend fun countRuleMatches(c: com.wannoous.wlens.data.Collection): Int = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val r = ruleOf(c)
        if (r.words.isEmpty()) 0 else dao.allOnce().count {
            !it.trashed && it.ocrDone && !it.catManual && it.category != c.key &&
                com.wannoous.wlens.categorize.Categorizer.matchCustom(listOf(r), it.name, it.path, it.text) != null
        }
    }

    /** File every existing matching shot into the group now (skips manually filed shots). Returns how many. */
    fun backfillRule(c: com.wannoous.wlens.data.Collection, onDone: (Int) -> Unit) = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
        val r = ruleOf(c)
        var n = 0
        if (r.words.isNotEmpty()) for (shot in dao.allOnce()) {
            if (shot.trashed || !shot.ocrDone || shot.catManual || shot.category == c.key) continue
            val hit = com.wannoous.wlens.categorize.Categorizer.matchCustom(listOf(r), shot.name, shot.path, shot.text) ?: continue
            n += dao.fileByRule(shot.id, c.key, hit.key, hit.words.joinToString(","))
        }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { onDone(n) }
    }

    /** Undo one rule filing: the shot leaves the group and no rule files it again. */
    fun undoRuleFiling(id: Long) = viewModelScope.launch { dao.undoRuleFiling(id) }

    fun addTag(shotId: Long, tag: String) = viewModelScope.launch {
        if (tag.isNotBlank()) db.tags().add(Tag(shotId, tag.trim()))
    }

    fun removeTag(shotId: Long, tag: String) = viewModelScope.launch { db.tags().remove(shotId, tag) }

    fun tagsFor(shotId: Long): Flow<List<Tag>> = db.tags().forShotFlow(shotId)

    fun shotFlow(id: Long): Flow<Shot?> = combine(
        shots.map { list -> list.firstOrNull { it.id == id } ?: trash.value.firstOrNull { it.id == id } },
        dao.textFlow(id)
    ) { shot, text -> if (shot != null && shot.text.isEmpty() && !text.isNullOrEmpty()) shot.copy(text = text) else shot }


    fun removeRows(ids: List<Long>) = viewModelScope.launch {
        com.wannoous.wlens.data.Indexer.deletedIds.addAll(ids)
        for (id in ids) { dao.delete(id); AppDb.ftsDelete(db, id); db.tags().clearShot(id) }
    }

    fun rescanAll() = viewModelScope.launch {
        val all = dao.since(0)
        for (s in all) { dao.upsert(s.copy(ocrDone = false, text = "", textSig = "")) }
        val p = prefs.value
        Indexer.incremental(getApplication(), p, ocrLimit = 60)
    }

    /** Re-reads one folder only: clears the OCR text of the shots whose RELATIVE_PATH is [path] (same reset as rescanAll, one folder) and OCRs that folder first. */
    fun reindexFolder(path: String) = viewModelScope.launch {
        withContext(Dispatchers.IO) { dao.resetOcrPath(path) }
        refreshScanFolderStats()
        Indexer.priorityPaths = listOf(path)
        Indexer.incremental(getApplication(), prefs.value, ocrLimit = 60)
        refreshScanFolderStats()
    }

    fun scanNow() = viewModelScope.launch {
        Indexer.incremental(getApplication(), prefs.value, ocrLimit = 60)
    }

    fun shotsInCollection(key: String): List<Shot> =
        if (key == Sec.FAV) visibleShots.value.filter { it.starred } else visibleShots.value.filter { it.category == key }

    fun oldShots(olderThanMillis: Long): List<Shot> {
        val cutoff = System.currentTimeMillis() - olderThanMillis
        return visibleShots.value.filter { it.dateAdded < cutoff }
    }
}
