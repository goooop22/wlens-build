package com.wannoous.wlens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannoous.wlens.R
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun SearchScreen(
    vm: MainViewModel, onOpenShot: (Long) -> Unit,
    onShare: (List<com.wannoous.wlens.data.Shot>) -> Unit, onTrash: (List<com.wannoous.wlens.data.Shot>) -> Unit
) {
    val query by vm.query.collectAsState()
    val results by vm.results.collectAsState()
    val filterLang by vm.filterLang.collectAsState()
    val filterWeek by vm.filterWeek.collectAsState()
    val searchFolder by vm.searchFolder.collectAsState()
    val folders by vm.folders.collectAsState()
    val pending by vm.pendingCount.collectAsState()
    val total by vm.totalCount.collectAsState()
    val prefsL by vm.prefs.collectAsState()
    val cols = prefsL.layouts["search"] ?: 1
    val selected = remember { mutableStateListOf<Long>() }
    var confirmDelete by remember { mutableStateOf(false) }
    var folderDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        if (selected.isNotEmpty()) {
            SelectionBar(
                count = selected.size,
                onSelectAll = { selected.clear(); selected.addAll(results.map { it.shot.id }) },
                onCancel = { selected.clear() },
                onShare = { onShare(results.map { it.shot }.filter { selected.contains(it.id) }) },
                onDelete = { confirmDelete = true }
            )
        } else BigTitle(stringResource(R.string.search_title))

        var scopeDialog by remember { mutableStateOf(false) }
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query,
                onValueChange = { vm.query.value = it },
                placeholder = { Text(stringResource(R.string.search_field_hint), maxLines = 1, softWrap = false) },
                trailingIcon = { Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.primary) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { }),
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { scopeDialog = true }) {
                Icon(Icons.Filled.Folder, stringResource(R.string.section_scope), tint = MaterialTheme.colorScheme.primary)
            }
            LayoutButton(cols) { vm.cycleLayout("search", cols) }
        }
        val prefsScope by vm.prefs.collectAsState()
        val scopeLabel = if (prefsScope.scope == 1) stringResource(R.string.search_scope_all) else stringResource(R.string.search_scope_specific)
        Text(
            stringResource(R.string.searching_in) + " " + scopeLabel,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.sp,
            maxLines = 1, softWrap = false,
            modifier = Modifier.padding(horizontal = 28.dp, vertical = 4.dp).clickable { scopeDialog = true }
        )
        if (scopeDialog) {
            val scope2 = rememberCoroutineScope()
            AlertDialog(
                onDismissRequest = { scopeDialog = false },
                title = { Text(stringResource(R.string.section_scope)) },
                text = {
                    Column {
                        listOf(
                            1 to stringResource(R.string.search_scope_all),
                            2 to stringResource(R.string.search_scope_specific)
                        ).forEach { (v, label) ->
                            val folder = if (v == 2) (if (prefsScope.scopeFolder.isNotEmpty()) prefsScope.scopeFolder else "DCIM/Screenshots/") else ""
                            TextButton(onClick = {
                                scope2.launch { vm.settings.setScope(v, folder) }
                                scopeDialog = false
                                vm.scanNow()
                            }) { Text(label, fontSize = 16.sp, maxLines = 1, softWrap = false) }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { scopeDialog = false }) { Text(stringResource(R.string.cancel)) } }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = filterLang == 0 && !filterWeek,
                onClick = { vm.filterLang.value = 0; vm.filterWeek.value = false },
                label = { Text(stringResource(R.string.filter_results, fmtNum(results.size))) }
            )
            FilterChip(
                selected = filterLang == 1,
                onClick = { vm.filterLang.value = if (filterLang == 1) 0 else 1 },
                label = { Text(stringResource(R.string.filter_arabic)) }
            )
            FilterChip(
                selected = filterLang == 2,
                onClick = { vm.filterLang.value = if (filterLang == 2) 0 else 2 },
                label = { Text(stringResource(R.string.filter_english)) }
            )
            FilterChip(
                selected = searchFolder.isNotEmpty(),
                onClick = { folderDialog = true },
                label = { Text(stringResource(R.string.search_folder) + ": " + (if (searchFolder.isEmpty()) stringResource(R.string.search_folder_all) else folderLabel(searchFolder)), maxLines = 1) }
            )
            FilterChip(
                selected = filterWeek,
                onClick = { vm.filterWeek.value = !filterWeek },
                label = { Text(stringResource(R.string.filter_this_week)) }
            )
        }

        if (query.isNotBlank()) {
            Text(
                stringResource(R.string.results_count, fmtNum(results.size)),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
        }

        if (query.isNotBlank() && pending > 0) {
            Text(
                stringResource(R.string.search_incomplete, fmtNum((total - pending).coerceAtLeast(0)), fmtNum(total)),
                color = MaterialTheme.colorScheme.primary,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
        }

        if (query.isNotBlank() && results.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.no_results), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (cols == 1) {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(results.size, key = { results[it].shot.id }) { i ->
                    val r = results[i]
                    val isSel = selected.contains(r.shot.id)
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSel) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceVariant
                        ),
                        modifier = Modifier.fillMaxWidth().combinedClickable(
                            onClick = {
                                if (selected.isNotEmpty()) { if (isSel) selected.remove(r.shot.id) else selected.add(r.shot.id) }
                                else onOpenShot(r.shot.id)
                            },
                            onLongClick = { if (isSel) selected.remove(r.shot.id) else selected.add(r.shot.id) }
                        )
                    ) {
                        Row(modifier = Modifier.padding(14.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    shortName(r.shot.name),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(highlightSnippet(r), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3)
                                Spacer(Modifier.height(6.dp))
                                Text(fmtDate(r.shot.dateAdded), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.width(12.dp))
                            ShotThumb(r.shot, modifier = Modifier.size(72.dp, 110.dp))
                        }
                    }
                }
            }
        } else {
            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(cols),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(results.size, key = { results[it].shot.id }) { i ->
                    val sh = results[i].shot
                    val isSel = selected.contains(sh.id)
                    Box {
                        ShotThumb(
                            sh,
                            modifier = Modifier.fillMaxWidth().aspectRatio(thumbAspect(cols)).combinedClickable(
                                onClick = {
                                    if (selected.isNotEmpty()) { if (isSel) selected.remove(sh.id) else selected.add(sh.id) }
                                    else onOpenShot(sh.id)
                                },
                                onLongClick = { if (isSel) selected.remove(sh.id) else selected.add(sh.id) }
                            ),
                            label = shortName(sh.name)
                        )
                        if (isSel) SelectedOverlay(Modifier.matchParentSize())
                    }
                }
            }
        }
    }

    if (folderDialog) {
        AlertDialog(
            onDismissRequest = { folderDialog = false },
            title = { Text(stringResource(R.string.search_folder_pick)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    TextButton(onClick = { vm.setSearchFolder(""); folderDialog = false }) {
                        Text(stringResource(R.string.search_folder_all), fontSize = 16.sp, maxLines = 1, softWrap = false)
                    }
                    for (f in folders) {
                        TextButton(onClick = { vm.setSearchFolder(f.path); folderDialog = false }) {
                            Text(folderLabel(f.path) + "  (" + fmtNum(f.c) + ")", fontSize = 16.sp, maxLines = 1)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { folderDialog = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.confirm_delete_title)) },
            text = { Text(stringResource(R.string.confirm_delete_body, fmtNum(selected.size))) },
            confirmButton = {
                TextButton(onClick = {
                    val list = results.map { it.shot }.filter { selected.contains(it.id) }
                    selected.clear(); confirmDelete = false
                    onTrash(list)
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

/** Last folder name of a RELATIVE_PATH such as "DCIM/Screenshots/" -> "Screenshots". */
fun folderLabel(path: String): String = path.trimEnd('/').substringAfterLast('/').ifEmpty { path }

@Composable
fun highlightSnippet(r: SearchResult): androidx.compose.ui.text.AnnotatedString {
    val accent = MaterialTheme.colorScheme.primary
    return buildAnnotatedString {
        if (r.matchStart < 0) {
            append(r.snippet)
        } else {
            append(r.snippet.substring(0, r.matchStart))
            withStyle(SpanStyle(background = accent.copy(alpha = 0.55f), color = MaterialTheme.colorScheme.onBackground)) {
                append(r.snippet.substring(r.matchStart, minOf(r.matchEnd, r.snippet.length)))
            }
            append(r.snippet.substring(minOf(r.matchEnd, r.snippet.length)))
        }
    }
}
