package com.wannoous.wlens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannoous.wlens.R

@Composable
fun GroupsScreen(
    vm: MainViewModel,
    onOpenSection: (String) -> Unit,   // the host checks locks
    onOpenSpecial: (String) -> Unit,   // "dups" or "phones"
    onReorder: () -> Unit,
    onEditGroup: (String) -> Unit      // a custom group's rules editor
) {
    val collections by vm.collections.collectAsState()
    val counts by vm.categoryCounts.collectAsState()
    val dupCount by vm.duplicateCount.collectAsState()
    val phoneCount by vm.phoneCount.collectAsState()
    val appKeys by vm.appKeys.collectAsState()
    val catKeys by vm.catKeys.collectAsState()
    val visible by vm.visibleShots.collectAsState()
    val locked by vm.lockedNow.collectAsState()
    val starred by vm.starredCount.collectAsState()
    var newGroup by remember { mutableStateOf(false) }

    val pending by vm.pendingCount.collectAsState()
    val indexing = pending > 0
    val liveApps = appKeys.filter { (counts[it] ?: 0) > 0 }
    // while a re-index runs, keep showing the sections that were there before it, greyed as updating
    var lastApps by remember { mutableStateOf(liveApps) }
    LaunchedEffect(liveApps, indexing) { if (!indexing) lastApps = liveApps }
    val shownApps = if (indexing) (liveApps + lastApps).distinct() else liveApps
    val updatingLabel = stringResource(R.string.updating_sections)
    val lockedLabel = stringResource(R.string.sec_locked)

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(end = 16.dp)) {
            Box(modifier = Modifier.weight(1f)) {
                BigTitle(stringResource(R.string.groups_title), stringResource(R.string.sections_count, fmtNum(shownApps.size + catKeys.size)))
            }
            OutlinedButton(onClick = onReorder) {
                Icon(Icons.Filled.SwapVert, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.reorder))
            }
        }

        // favorites
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 5.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(18.dp))
                .clickable { onOpenSection(Sec.FAV) }
                .padding(16.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.fav_title), fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
                Text(
                    if (Sec.FAV in locked) lockedLabel else stringResource(R.string.group_items, fmtNum(starred)),
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                if (Sec.FAV in locked) Icons.Filled.Lock else Icons.Filled.Star, null,
                tint = if (Sec.FAV in locked) MaterialTheme.colorScheme.onSurfaceVariant else Color(0xFFFFC94D)
            )
        }

        if (shownApps.isNotEmpty()) {
            SectionLabel(stringResource(R.string.sections_apps))
            Column(modifier = Modifier.padding(horizontal = 11.dp)) {
                for (pair in shownApps.chunked(2)) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        for (k in pair) {
                            val updating = indexing && (counts[k] ?: 0) == 0
                            AppCard(
                                name = sectionName(k, collections),
                                count = counts[k] ?: 0,
                                key = k,
                                locked = k in locked,
                                lockedLabel = lockedLabel,
                                updating = updating,
                                updatingLabel = updatingLabel,
                                preview = visible.firstOrNull { it.category == k },
                                modifier = Modifier.weight(1f)
                            ) { onOpenSection(k) }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        SectionLabel(stringResource(R.string.sections_cats))
        Column(modifier = Modifier.padding(horizontal = 11.dp)) {
            val all: List<String?> = catKeys + null
            for (pair in all.chunked(2)) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (k in pair) {
                        if (k != null) {
                            val col = collections.firstOrNull { it.key == k }
                            CategoryCard(
                                name = sectionName(k, collections),
                                countText = if (k in locked) lockedLabel else stringResource(R.string.group_items, fmtNum(counts[k] ?: 0)),
                                locked = k in locked,
                                modifier = Modifier.weight(1f),
                                onLongClick = if (col?.custom == true) { { onEditGroup(col.key) } } else null
                            ) { onOpenSection(k) }
                        } else {
                            CategoryCard(
                                name = stringResource(R.string.new_group), countText = "", locked = false,
                                modifier = Modifier.weight(1f)
                            ) { newGroup = true }
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        SectionLabel(stringResource(R.string.smart_suggestions))
        if (phoneCount > 0) {
            SuggestionRow(stringResource(R.string.suggest_phones, fmtNum(phoneCount)), stringResource(R.string.show)) {
                onOpenSpecial("phones")
            }
        }
        if (dupCount > 0) {
            SuggestionRow(stringResource(R.string.suggest_duplicates, fmtNum(dupCount)), stringResource(R.string.show)) {
                onOpenSpecial("dups")
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (newGroup) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newGroup = false },
            title = { Text(stringResource(R.string.new_group)) },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text(stringResource(R.string.new_group_hint)) },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = { if (name.isNotBlank()) { vm.createCollection(name); newGroup = false } }) {
                    Text(stringResource(R.string.create))
                }
            },
            dismissButton = { TextButton(onClick = { newGroup = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
fun AppCard(
    name: String, count: Int, key: String, locked: Boolean, lockedLabel: String,
    updating: Boolean = false, updatingLabel: String = "",
    preview: com.wannoous.wlens.data.Shot?, modifier: Modifier = Modifier, onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .padding(5.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .alpha(if (updating) 0.55f else 1f)
            .clickable(enabled = !updating, onClick = onClick)
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(96.dp).background(Sec.tint(key)), contentAlignment = Alignment.Center) {
            if (locked) {
                Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(30.dp))
            } else if (preview != null && !updating) {
                AsyncImage(preview.uri, null, contentScale = ContentScale.Crop, alignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize())
            }
        }
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
            Text(name, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            Text(
                if (locked) lockedLabel else if (updating) updatingLabel else stringResource(R.string.group_items, fmtNum(count)),
                fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun CategoryCard(name: String, countText: String, locked: Boolean, modifier: Modifier = Modifier, onLongClick: (() -> Unit)? = null, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .padding(5.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(20.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            if (countText.isNotEmpty()) Text(countText, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(34.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
        ) {
            if (locked) Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun GroupCard(name: String, count: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .padding(5.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(16.dp)
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
        )
        Spacer(Modifier.height(12.dp))
        Text(name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
        Text(stringResource(R.string.group_items, fmtNum(count)), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun SuggestionRow(title: String, action: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Text(title, modifier = Modifier.weight(1f), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
        TextButton(onClick = onClick) { Text(action) }
    }
}

/** List of shots for a collection or a smart suggestion: multi-select (share, permanent delete) and a layout button. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun ShotListScreen(
    title: String, shots: List<com.wannoous.wlens.data.Shot>, onOpenShot: (Long, List<Long>) -> Unit, onBack: () -> Unit,
    cols: Int, onCycleLayout: () -> Unit,
    onShare: (List<com.wannoous.wlens.data.Shot>) -> Unit, onTrash: (List<com.wannoous.wlens.data.Shot>) -> Unit,
    lockable: Boolean = false, lockOn: Boolean = false, onToggleLock: () -> Unit = {},
    ruleCol: com.wannoous.wlens.data.Collection? = null, onEditRule: () -> Unit = {}
) {
    val selected = remember { mutableStateListOf<Long>() }
    var confirmDelete by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        if (selected.isNotEmpty()) {
            SelectionBar(
                count = selected.size,
                onSelectAll = { selected.clear(); selected.addAll(shots.map { it.id }) },
                onCancel = { selected.clear() },
                onShare = { onShare(shots.filter { selected.contains(it.id) }) },
                onDelete = { confirmDelete = true }
            )
        } else Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                Text(stringResource(R.string.group_items, fmtNum(shots.size)), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (lockable) {
                IconButton(onClick = onToggleLock) {
                    Icon(
                        if (lockOn) Icons.Filled.Lock else Icons.Filled.LockOpen,
                        contentDescription = stringResource(if (lockOn) R.string.unlock_this else R.string.lock_this),
                        tint = if (lockOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            TextButton(onClick = onBack) { Text("‹ " + stringResource(R.string.done)) }
            LayoutButton(cols, onCycleLayout)
        }
        if (ruleCol != null && ruleCol.keywords.isNotBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.rule_keywords_title), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.7f))
                    Text(
                        ruleCol.keywords.split('\n', ',').filter { it.isNotBlank() }.joinToString("  ·  "),
                        fontSize = 14.sp, color = MaterialTheme.colorScheme.onSecondaryContainer, maxLines = 2
                    )
                }
                TextButton(onClick = onEditRule) { Text(stringResource(R.string.edit)) }
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(cols),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(shots.size, key = { shots[it].id }) { i ->
                val sh = shots[i]
                val isSel = selected.contains(sh.id)
                Box {
                    ShotThumb(
                        sh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(thumbAspect(cols))
                            .combinedClickable(
                                onClick = {
                                    if (selected.isNotEmpty()) { if (isSel) selected.remove(sh.id) else selected.add(sh.id) }
                                    else onOpenShot(sh.id, shots.map { it.id })
                                },
                                onLongClick = { if (isSel) selected.remove(sh.id) else selected.add(sh.id) }
                            ),
                        label = shortName(sh.name)
                    )
                    if (isSel) SelectedOverlay(Modifier.matchParentSize())
                    if (sh.catRule != null) {
                        Text(
                            stringResource(R.string.auto_badge),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(6.dp)
                                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 2.dp)
                        )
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
                    val list = shots.filter { selected.contains(it.id) }
                    selected.clear(); confirmDelete = false
                    onTrash(list)
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}
