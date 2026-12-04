package com.wannoous.wlens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.platform.LocalContext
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
    vm: MainViewModel, onOpenShot: (Long, List<Long>) -> Unit,
    onShare: (List<com.wannoous.wlens.data.Shot>) -> Unit, onTrash: (List<com.wannoous.wlens.data.Shot>) -> Unit,
    onBack: () -> Unit
) {
    val query by vm.query.collectAsState()
    val results by vm.results.collectAsState()
    val similar by vm.similarResults.collectAsState()
    val showSim by vm.showSimilar.collectAsState()
    val searchFolders by vm.searchFolders.collectAsState()
    val folders by vm.folderGroups.collectAsState()
    val pending by vm.pendingCount.collectAsState()
    val total by vm.totalCount.collectAsState()
    val prefsL by vm.prefs.collectAsState()
    val cols = prefsL.layouts["search"] ?: 1
    val selected = remember { mutableStateListOf<Long>() }
    var confirmDelete by remember { mutableStateOf(false) }
    var folderDialog by remember { mutableStateOf(false) }
    val folderTotal = folders.sumOf { it.count }
    val folderCount = folders.filter { it.key in searchFolders }.sumOf { it.count }
    val scopeLabel = if (searchFolders.size == 1) folderName(searchFolders.first()) else stringResource(R.string.folders_selected_count, fmtNum(searchFolders.size))

    // opening search from Home: field focused and keyboard up (not when coming back to a typed query)
    val searchFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        if (query.isEmpty()) {
            try { searchFocus.requestFocus(); keyboard?.show() } catch (e: Exception) { }
        }
    }

    // a NEW query starts at the top; coming back from a shot keeps the scroll spot
    LaunchedEffect(query) {
        if (vm.scrollQuery != query) { vm.scrollQuery = query; vm.searchList.scrollToItem(0); vm.searchGrid.scrollToItem(0) }
    }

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

        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.done), tint = MaterialTheme.colorScheme.onBackground)
            }
            OutlinedTextField(
                value = query,
                onValueChange = { vm.query.value = it },
                placeholder = { Text(stringResource(R.string.search_field_hint), maxLines = 1, softWrap = false) },
                trailingIcon = { Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.primary) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { }),
                shape = RoundedCornerShape(percent = 50),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.background,
                    focusedContainerColor = MaterialTheme.colorScheme.background,
                    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedBorderColor = MaterialTheme.colorScheme.primary
                ),
                modifier = Modifier.weight(1f).focusRequester(searchFocus)
            )
            IconButton(onClick = { folderDialog = true }) {
                Icon(Icons.Filled.Folder, stringResource(R.string.search_folder_pick), tint = MaterialTheme.colorScheme.primary)
            }
            LayoutButton(cols) { vm.cycleLayout("search", cols) }
        }
        if (searchFolders.isEmpty()) {
            Text(
                stringResource(R.string.searching_in) + stringResource(R.string.search_folder_all),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1, softWrap = false,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 4.dp).clickable { folderDialog = true }
            )
        } else {
            val clearDesc = stringResource(R.string.folder_clear)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(14.dp))
                    .clickable { folderDialog = true }
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(
                    Icons.Filled.Close, clearDesc, modifier = Modifier.size(20.dp)
                        .clickable { vm.clearSearchFolders() },
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.searching_in) + scopeLabel, fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 1
                )
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Filled.Folder, null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }

        if (query.isNotBlank()) {
            Text(
                if (searchFolders.isEmpty()) stringResource(R.string.results_count, fmtNum(results.size))
                else stringResource(R.string.results_in_folder, fmtNum(results.size), scopeLabel),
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

        if (query.isBlank() && searchFolders.isNotEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(88.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(24.dp))
                    ) { Icon(Icons.Filled.Folder, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp)) }
                    Spacer(Modifier.height(20.dp))
                    Text(stringResource(R.string.folder_empty_title, scopeLabel), fontWeight = FontWeight.Bold, fontSize = 18.sp, color = MaterialTheme.colorScheme.onBackground)
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.folder_empty_sub, fmtNum(folderCount)), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else if (query.isNotBlank() && results.isEmpty() && !showSim && similar.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.no_results), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (cols == 1) {
            LazyColumn(
                state = vm.searchList,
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
                                else onOpenShot(r.shot.id, (results + (if (showSim) similar else emptyList())).map { it.shot.id })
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
                if (similar.isNotEmpty() || showSim) {
                    item(key = "similar_chip") { SimilarChip(showSim, similar.size) { vm.setShowSimilar(!showSim) } }
                }
                if (showSim) {
                    item(key = "similar_head") { SimilarHeader() }
                    items(similar.size, key = { "s" + similar[it].shot.id }) { i ->
                        val r = similar[i]
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth().combinedClickable(
                                onClick = { onOpenShot(r.shot.id, (results + similar).map { it.shot.id }) },
                                onLongClick = { }
                            )
                        ) {
                            Row(modifier = Modifier.padding(14.dp)) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(shortName(r.shot.name), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                                    Spacer(Modifier.height(6.dp))
                                    Text(highlightSnippet(r, MaterialTheme.colorScheme.tertiary), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3)
                                    Spacer(Modifier.height(6.dp))
                                    Text(fmtDate(r.shot.dateAdded), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.width(12.dp))
                                ShotThumb(r.shot, modifier = Modifier.size(72.dp, 110.dp))
                            }
                        }
                    }
                }
            }
        } else {
            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                state = vm.searchGrid,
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
                                    else onOpenShot(sh.id, (results + (if (showSim) similar else emptyList())).map { it.shot.id })
                                },
                                onLongClick = { if (isSel) selected.remove(sh.id) else selected.add(sh.id) }
                            ),
                            label = shortName(sh.name)
                        )
                        if (isSel) SelectedOverlay(Modifier.matchParentSize())
                    }
                }
                if (similar.isNotEmpty() || showSim) {
                    item(key = "similar_chip", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { SimilarChip(showSim, similar.size) { vm.setShowSimilar(!showSim) } }
                }
                if (showSim) {
                    item(key = "similar_head", span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) { SimilarHeader() }
                    items(similar.size, key = { "s" + similar[it].shot.id }) { i ->
                        val sh = similar[i].shot
                        ShotThumb(
                            sh,
                            modifier = Modifier.fillMaxWidth().aspectRatio(thumbAspect(cols)).alpha(0.75f).clickable { onOpenShot(sh.id, (results + similar).map { it.shot.id }) },
                            label = shortName(sh.name)
                        )
                    }
                }
            }
        }
    }

    if (folderDialog) {
        var folderFilter by remember { mutableStateOf("") }
        val sheetCtx = LocalContext.current
        val shownFolders = folders.filter { folderFilter.isBlank() || folderName0(it.key, sheetCtx).contains(folderFilter.trim(), true) || it.key.contains(folderFilter.trim(), true) }
        ModalBottomSheet(onDismissRequest = { folderDialog = false }, containerColor = MaterialTheme.colorScheme.surfaceVariant) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                    Text(stringResource(R.string.folder_sheet_title), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(start = 4.dp).weight(1f))
                    TextButton(onClick = { folderDialog = false }) { Text(stringResource(R.string.done), maxLines = 1, softWrap = false) }
                }
                OutlinedTextField(
                    value = folderFilter, onValueChange = { folderFilter = it },
                    placeholder = { Text(stringResource(R.string.folder_find), maxLines = 1) },
                    trailingIcon = { Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.primary) },
                    singleLine = true, shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 460.dp)) {
                    item {
                        FolderRow(stringResource(R.string.search_folder_all), folderTotal, searchFolders.isEmpty()) { vm.clearSearchFolders() }
                    }
                    items(shownFolders.size, key = { shownFolders[it].key }) { i ->
                        val g = shownFolders[i]
                        FolderRow(folderName(g.key), g.count, g.key in searchFolders) { vm.toggleSearchFolder(g.key) }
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
                    val list = results.map { it.shot }.filter { selected.contains(it.id) }
                    selected.clear(); confirmDelete = false
                    onTrash(list)
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun FolderRow(name: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f) else androidx.compose.ui.graphics.Color.Transparent, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Icon(Icons.Filled.Folder, null, tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(14.dp))
        Text(name, fontSize = 17.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, modifier = Modifier.weight(1f))
        Text(stringResource(R.string.group_items, fmtNum(count)), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(8.dp))
        Checkbox(checked = selected, onCheckedChange = { onClick() })
    }
}

data class FolderGroup(val key: String, val count: Int)

/** Groups RELATIVE_PATH values by the app or folder they belong to: whatsapp, telegram, screenshots, or the last folder name. */
fun folderKey(path: String): String {
    val l = path.lowercase()
    return when {
        l == "whatsapp" || l == "telegram" || l == "screenshots" -> l
        l.contains("whatsapp") -> "whatsapp"
        l.contains("telegram") -> "telegram"
        l.contains("screenshot") -> "screenshots"
        else -> path.trimEnd('/').substringAfterLast('/').ifEmpty { "other" }
    }
}

fun folderName0(key: String, ctx: android.content.Context?): String = when (key) {
    "whatsapp" -> ctx?.getString(R.string.folder_whatsapp) ?: key
    "telegram" -> ctx?.getString(R.string.folder_telegram) ?: key
    "screenshots" -> ctx?.getString(R.string.folder_screenshots) ?: key
    "camera" -> ctx?.getString(R.string.folder_camera) ?: key
    "download", "downloads" -> ctx?.getString(R.string.folder_download) ?: key
    "other" -> ctx?.getString(R.string.folder_other) ?: key
    else -> key
}

@Composable
fun folderName(key: String): String = when (key) {
    "whatsapp" -> stringResource(R.string.folder_whatsapp)
    "telegram" -> stringResource(R.string.folder_telegram)
    "screenshots" -> stringResource(R.string.folder_screenshots)
    "other" -> stringResource(R.string.folder_other)
    else -> key
}

/** Last folder name of a RELATIVE_PATH such as "DCIM/Screenshots/" -> "Screenshots". */
fun folderLabel(path: String): String = path.trimEnd('/').substringAfterLast('/').ifEmpty { path }

@Composable
fun highlightSnippet(r: SearchResult, color: androidx.compose.ui.graphics.Color? = null): androidx.compose.ui.text.AnnotatedString {
    val accent = color ?: MaterialTheme.colorScheme.primary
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

@Composable
private fun SimilarChip(on: Boolean, n: Int, onToggle: () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
        AssistChip(
            onClick = onToggle,
            label = { Text(if (on) stringResource(R.string.similar_hide) else if (n > 0) stringResource(R.string.similar_show_n, fmtNum(n) + (if (n >= 100) "+" else "")) else stringResource(R.string.similar_show), maxLines = 1) }
        )
    }
}

@Composable
private fun SimilarHeader() {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 4.dp)) {
        Text(stringResource(R.string.similar_title), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onBackground)
        Text(stringResource(R.string.similar_note), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
