package com.wannoous.wlens.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannoous.wlens.R
import com.wannoous.wlens.data.Shot

private sealed class Row {
    data class Header(val label: String) : Row()
    data class Item(val shot: Shot) : Row()
}


@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    vm: MainViewModel,
    onOpenShot: (Long) -> Unit,
    onGoSearch: () -> Unit,
    onTrash: (List<Shot>) -> Unit,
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
    var filter by remember { mutableStateOf("all") }
    val selected = remember { mutableStateListOf<Long>() }
    var confirmDelete by remember { mutableStateOf(false) }

    val strToday = stringResource(R.string.today)
    val strYesterday = stringResource(R.string.yesterday)
    LaunchedEffect(lockedNow) { if (filter != "all" && filter in lockedNow) filter = "all" }
    val filtered = remember(shots, filter) {
        when (filter) {
            "all" -> shots
            Sec.FAV -> shots.filter { it.starred }
            else -> shots.filter { it.category == filter }
        }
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

    Column(modifier = Modifier.fillMaxSize()) {
        if (selected.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                Text(
                    "${selected.size}",
                    fontSize = 24.sp,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    selected.clear()
                    selected.addAll(filtered.map { it.id })
                }) { Text(stringResource(R.string.select_all)) }
                TextButton(onClick = { selected.clear() }) { Text(stringResource(R.string.cancel)) }
                Button(onClick = { confirmDelete = true }) {
                    Text(stringResource(R.string.delete_selected, fmtNum(selected.size)))
                }
            }
        } else if (filter == Sec.FAV) {
            BigTitle(stringResource(R.string.fav_title), stringResource(R.string.home_count, fmtNum(filtered.size)))
        } else {
            BigTitle(
                stringResource(R.string.home_title),
                stringResource(R.string.home_count, fmtNum(if (filter == "all") shots.size else filtered.size))
            )
        }

        // search bar (tap to go to search tab)
        if (filter != Sec.FAV) Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(28.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .combinedClickable(onClick = onGoSearch)
                .padding(horizontal = 18.dp, vertical = 13.dp)
        ) {
            Text(
                stringResource(R.string.home_search_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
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

        if (pending > 0) {
            Text(
                stringResource(R.string.indexing) + " (" + fmtNum(pending) + ")",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 20.dp)
            )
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
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(
                    count = rows.size,
                    key = { i -> when (val r = rows[i]) { is Row.Header -> "h_" + r.label; is Row.Item -> r.shot.id } },
                    span = { i -> if (rows[i] is Row.Header) GridItemSpan(3) else GridItemSpan(1) },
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
                                        .aspectRatio(0.52f)
                                        .combinedClickable(
                                            onClick = {
                                                if (selected.isNotEmpty()) {
                                                    if (isSel) selected.remove(r.shot.id) else selected.add(r.shot.id)
                                                } else onOpenShot(r.shot.id)
                                            },
                                            onLongClick = {
                                                if (!isSel) selected.add(r.shot.id) else selected.remove(r.shot.id)
                                            }
                                        ),
                                    label = shortName(r.shot.name)
                                )
                                if (isSel) {
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                                            .border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(18.dp))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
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
}

fun shortName(name: String): String {
    val noExt = name.substringBeforeLast('.')
    return noExt.removePrefix("Screenshot_").take(22)
}
