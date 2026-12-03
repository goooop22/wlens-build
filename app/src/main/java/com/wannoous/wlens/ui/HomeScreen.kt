package com.wannoous.wlens.ui

import com.wannoous.wlens.categorize.Entity
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannoous.wlens.R
import com.wannoous.wlens.data.Shot

private sealed class Row {
    data class Header(val label: String) : Row()
    data class Item(val shot: Shot) : Row()
}


@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    vm: MainViewModel,
    onOpenShot: (Long, List<Long>) -> Unit,
    onGoSearch: () -> Unit,
    onTrash: (List<Shot>) -> Unit,
    onShare: (List<Shot>) -> Unit,
    onRequestUnlock: (String, () -> Unit) -> Unit
) {
    val shots by vm.visibleShots.collectAsState()
    val counts by vm.categoryCounts.collectAsState()
    val starredN by vm.starredCount.collectAsState()
    val appKeys by vm.appKeys.collectAsState()
    val catKeys by vm.catKeys.collectAsState()
    val lockedNow by vm.lockedNow.collectAsState()
    val collections by vm.collections.collectAsState()
    val prefsNow by vm.prefs.collectAsState()
    val pending by vm.pendingCount.collectAsState()
    val total by vm.totalCount.collectAsState()
    val cols = prefsNow.layouts["home"] ?: 3
    var filter by remember { mutableStateOf("all") }
    val selected = remember { mutableStateListOf<Long>() }
    var confirmDelete by remember { mutableStateOf(false) }
    var moveSheet by remember { mutableStateOf(false) }
    var moveCount by remember { mutableStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    val strToday = stringResource(R.string.today)
    val strYesterday = stringResource(R.string.yesterday)
    LaunchedEffect(lockedNow) { if (filter != "all" && filter in lockedNow) filter = "all" }
    val typeIdx by vm.typeIndex.collectAsState()
    var typeFilter by remember { mutableStateOf<com.wannoous.wlens.categorize.Entity.Kind?>(null) }
    val typeOrder = listOf(Entity.Kind.URL, Entity.Kind.PHONE, Entity.Kind.EMAIL, Entity.Kind.ACCOUNT)
    val typeCounts = remember(shots, typeIdx) {
        val m = HashMap<Entity.Kind, Int>()
        for (sh in shots) typeIdx[sh.id]?.keys?.forEach { k -> m[k] = (m[k] ?: 0) + 1 }
        m
    }
    // a type with no shots left can no longer be the active filter
    LaunchedEffect(typeCounts) { val tf = typeFilter; if (tf != null && (typeCounts[tf] ?: 0) == 0 && typeIdx.isNotEmpty()) typeFilter = null }
    val filtered = remember(shots, filter, typeFilter, typeIdx) {
        val base = when (filter) {
            "all" -> shots
            Sec.FAV -> shots.filter { it.starred }
            else -> shots.filter { it.category == filter }
        }
        val tf = typeFilter
        if (tf == null) base else base.filter { typeIdx[it.id]?.containsKey(tf) == true }
    }

    val rows = remember(filtered, strToday, strYesterday) {
        val out = ArrayList<Row>()
        var lastLabel = ""
        for (s in filtered) {
            val label = dayLabel(s.dateAdded, strToday, strYesterday)
            if (label != lastLabel) { out.add(Row.Header(label)); lastLabel = label }
            out.add(Row.Item(s))
        }
        out
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (selected.isNotEmpty()) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.selected_count, fmtNum(selected.size)),
                        fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1, softWrap = false, modifier = Modifier.weight(1f).padding(start = 8.dp)
                    )
                    TextButton(onClick = { selected.clear(); selected.addAll(filtered.map { it.id }) }) { Text(stringResource(R.string.select_all), maxLines = 1, softWrap = false) }
                    TextButton(onClick = { selected.clear() }) { Text(stringResource(R.string.cancel), maxLines = 1, softWrap = false) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    if (filter != "all" && filter != Sec.FAV) OutlinedButton(onClick = { val ids = selected.toList(); selected.clear(); vm.bulkMove(ids, null) }) { Text(stringResource(R.string.remove_from_section), maxLines = 1, softWrap = false) }
                    OutlinedButton(onClick = { moveCount = selected.size; moveSheet = true }) { Text(stringResource(R.string.move_to_section), maxLines = 1, softWrap = false) }
                    Button(
                        onClick = { confirmDelete = true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error, contentColor = MaterialTheme.colorScheme.onError)
                    ) { Text(stringResource(R.string.delete), maxLines = 1, softWrap = false) }
                }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(end = 8.dp)) {
                Box(modifier = Modifier.weight(1f)) {
                    if (filter == Sec.FAV) {
                        BigTitle(stringResource(R.string.fav_title), stringResource(R.string.home_count, fmtNum(filtered.size)))
                    } else {
                        ShineTitle(
                            stringResource(R.string.home_title),
                            stringResource(R.string.home_count, fmtNum(if (filter == "all") shots.size else filtered.size))
                        )
                    }
                }
                LayoutButton(cols) { vm.cycleLayout("home", cols) }
            }
        }

        // search bar (tap to go to search tab), full width
        if (filter != Sec.FAV) Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(percent = 50))
                .background(MaterialTheme.colorScheme.background, RoundedCornerShape(percent = 50))
                .combinedClickable(onClick = onGoSearch)
                .padding(horizontal = 18.dp, vertical = 13.dp)
        ) {
            Text(
                stringResource(R.string.home_search_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.primary)
        }

        // section chips: All, favorites, apps, categories (in the user's order; only non-empty)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(selected = filter == "all", onClick = { filter = "all" }, label = { Text(stringResource(R.string.filter_all)) })
            val chipKeys = listOf(Sec.FAV) + appKeys.filter { (counts[it] ?: 0) > 0 } + catKeys.filter { (counts[it] ?: 0) > 0 }
            for (k in chipKeys) {
                if (k == Sec.FAV && starredN == 0 && filter != Sec.FAV) continue
                val isLocked = k in lockedNow
                val label = (if (k == Sec.FAV) "★ " else "") + sectionName(k, collections) + (if (isLocked) " 🔒" else "")
                FilterChip(
                    selected = filter == k,
                    onClick = { if (isLocked) onRequestUnlock(k) { filter = k } else filter = k },
                    label = { Text(label) }
                )
            }
        }

        // data-type chips: links / phones / emails / bank accounts (only types that exist), one tap filters, tap again clears
        if (typeCounts.isNotEmpty() && filter != Sec.FAV) {
            Text(
                stringResource(R.string.type_label),
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (k in typeOrder) {
                    val n = typeCounts[k] ?: 0
                    if (n == 0 && typeFilter != k) continue
                    FilterChip(
                        selected = typeFilter == k,
                        onClick = { typeFilter = if (typeFilter == k) null else k },
                        label = { Text(typeName(k) + " " + fmtNum(n), maxLines = 1, softWrap = false) }
                    )
                }
            }
            val tf = typeFilter
            if (tf != null) Text(
                stringResource(R.string.type_heading, fmtNum(filtered.size), typeHeadingName(tf)),
                fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
        }

        if (pending > 0 && total > 0) {
            val readDone = (total - pending).coerceAtLeast(0)
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.read_progress, fmtNum(readDone), fmtNum(total)),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 13.sp,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        stringResource(R.string.read_remaining, fmtNum(pending)),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp
                    )
                }
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { (readDone.toFloat() / total.toFloat()).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(3.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }
        }

        if (rows.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    stringResource(R.string.empty_home),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(32.dp)
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(cols),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    count = rows.size,
                    key = { i -> when (val r = rows[i]) { is Row.Header -> "h_" + r.label; is Row.Item -> r.shot.id } },
                    span = { i -> if (rows[i] is Row.Header) GridItemSpan(cols) else GridItemSpan(1) },
                    contentType = { i -> if (rows[i] is Row.Header) "h" else "s" }
                ) { i ->
                    when (val r = rows[i]) {
                        is Row.Header -> Text(
                            r.label,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 15.sp,
                            modifier = Modifier.padding(top = 12.dp, bottom = 2.dp)
                        )
                        is Row.Item -> {
                            val isSel = selected.contains(r.shot.id)
                            Box {
                                ShotThumb(
                                    r.shot,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(thumbAspect(cols))
                                        .combinedClickable(
                                            onClick = {
                                                if (selected.isNotEmpty()) {
                                                    if (isSel) selected.remove(r.shot.id) else selected.add(r.shot.id)
                                                } else onOpenShot(r.shot.id, rows.filterIsInstance<Row.Item>().map { it.shot.id })
                                            },
                                            onLongClick = {
                                                if (!isSel) selected.add(r.shot.id) else selected.remove(r.shot.id)
                                            }
                                        ),
                                    label = shortName(r.shot.name)
                                )
                                val tf2 = typeFilter
                                val badge = if (tf2 != null) typeIdx[r.shot.id]?.get(tf2) else null
                                if (badge != null) Text(
                                    badge.take(26), fontSize = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.align(Alignment.TopStart).padding(6.dp)
                                        .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(percent = 50))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                                if (isSel) SelectedOverlay(Modifier.matchParentSize())
                            }
                        }
                    }
                }
            }
        }
    }
        SnackbarHost(snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.confirm_delete_title)) },
            text = { Text(stringResource(R.string.confirm_delete_body, fmtNum(selected.size))) },
            confirmButton = {
                TextButton(onClick = {
                    val list = filtered.filter { selected.contains(it.id) }
                    selected.clear()
                    confirmDelete = false
                    onTrash(list)
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (moveSheet) {
        ModalBottomSheet(
            onDismissRequest = { moveSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceVariant
        ) {
            var q by remember { mutableStateOf("") }
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                Text(stringResource(R.string.move_sheet_title, fmtNum(moveCount)), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.move_sheet_sub), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = q, onValueChange = { q = it }, singleLine = true,
                    placeholder = { Text(stringResource(R.string.move_sheet_search), maxLines = 1) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable {
                        val ids = selected.toList(); selected.clear(); moveSheet = false
                        vm.bulkMove(ids, null)
                    }.padding(horizontal = 4.dp, vertical = 14.dp)
                ) {
                    Icon(Icons.Filled.Close, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.move_sheet_remove), fontSize = 16.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Column(modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    val appList = appKeys.filter { q.isBlank() || sectionName(it, collections).contains(q.trim(), true) || it.contains(q.trim(), true) }
                    val catList = catKeys.filter { q.isBlank() || sectionName(it, collections).contains(q.trim(), true) || it.contains(q.trim(), true) }
                    if (appList.isNotEmpty()) {
                        Text(stringResource(R.string.move_sheet_apps), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
                        for (k in appList) {
                            MoveSectionRow(sectionName(k, collections), counts[k] ?: 0, Sec.tint(k)) {
                                val ids = selected.toList(); selected.clear(); moveSheet = false
                                vm.bulkMove(ids, k)
                            }
                        }
                    }
                    if (catList.isNotEmpty()) {
                        Text(stringResource(R.string.move_sheet_mine), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
                        for (k in catList) {
                            MoveSectionRow(sectionName(k, collections), counts[k] ?: 0, Sec.tint(k)) {
                                val ids = selected.toList(); selected.clear(); moveSheet = false
                                vm.bulkMove(ids, k)
                            }
                        }
                    }
                    if (appList.isEmpty() && catList.isEmpty()) {
                        Text(stringResource(R.string.no_results), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MoveSectionRow(name: String, count: Int, tint: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 4.dp, vertical = 14.dp)
    ) {
        Box(modifier = Modifier.size(34.dp).background(tint, RoundedCornerShape(10.dp)))
        Spacer(Modifier.width(12.dp))
        Text(name, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        Text(fmtNum(count), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

fun shortName(name: String): String {
    val noExt = name.substringBeforeLast('.')
    return noExt.removePrefix("Screenshot_").take(22)
}


@Composable
private fun typeName(k: Entity.Kind): String = stringResource(when (k) {
    Entity.Kind.URL -> R.string.type_links
    Entity.Kind.PHONE -> R.string.type_phones
    Entity.Kind.EMAIL -> R.string.type_emails
    else -> R.string.type_accounts
})

@Composable
private fun typeHeadingName(k: Entity.Kind): String = stringResource(when (k) {
    Entity.Kind.URL -> R.string.type_h_links
    Entity.Kind.PHONE -> R.string.type_h_phones
    Entity.Kind.EMAIL -> R.string.type_h_emails
    else -> R.string.type_h_accounts
})
