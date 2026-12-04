package com.wannoous.wlens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.wannoous.wlens.R
import com.wannoous.wlens.data.Shot
import kotlin.math.roundToInt

// ---------------------------------------------------------------- reorder

@Composable
fun ReorderScreen(vm: MainViewModel, onDone: () -> Unit) {
    val apps by vm.appKeys.collectAsState()
    val cats by vm.catKeys.collectAsState()
    val collections by vm.collections.collectAsState()
    val counts by vm.categoryCounts.collectAsState()
    val shots by vm.shots.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.reorder_title), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                Text(stringResource(R.string.reorder_hint), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(onClick = onDone, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer)) {
                Text(stringResource(R.string.done))
            }
        }
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            SectionLabel(stringResource(R.string.sections_apps))
            ReorderGroup(apps, { vm.setSectionOrder(it + cats) }) { k, mod, handle ->
                ReorderRow(sectionName(k, collections), counts[k] ?: 0, k, shots.firstOrNull { it.category == k }, mod, handle)
            }
            SectionLabel(stringResource(R.string.sections_cats))
            ReorderGroup(cats, { vm.setSectionOrder(apps + it) }) { k, mod, handle ->
                ReorderRow(sectionName(k, collections), counts[k] ?: 0, k, null, mod, handle)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private val ROW_H = 76.dp
private val ROW_GAP = 10.dp

@Composable
private fun ReorderGroup(
    keys: List<String>,
    onChange: (List<String>) -> Unit,
    row: @Composable (String, Modifier, Modifier) -> Unit
) {
    var list by remember(keys) { mutableStateOf(keys) }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(0f) }
    val stepPx = with(LocalDensity.current) { (ROW_H + ROW_GAP).toPx() }
    val onChangeNow by rememberUpdatedState(onChange)

    Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(ROW_GAP)) {
        for (k in list) {
            key(k) {
                val dragging = dragKey == k
                val handle = Modifier.pointerInput(k) {
                    detectDragGestures(
                        onDragStart = { dragKey = k; dragOffset = 0f },
                        onDragEnd = { dragKey = null; dragOffset = 0f; onChangeNow(list) },
                        onDragCancel = { dragKey = null; dragOffset = 0f },
                        onDrag = { change, amount ->
                            change.consume()
                            dragOffset += amount.y
                            val i = list.indexOf(k)
                            val target = (i + (dragOffset / stepPx).roundToInt()).coerceIn(0, list.lastIndex)
                            if (target != i) {
                                val m = list.toMutableList()
                                m.removeAt(i); m.add(target, k)
                                list = m
                                dragOffset -= (target - i) * stepPx
                            }
                        }
                    )
                }
                val mod = Modifier
                    .fillMaxWidth()
                    .height(ROW_H)
                    .zIndex(if (dragging) 1f else 0f)
                    .graphicsLayer { translationY = if (dragging) dragOffset else 0f }
                row(k, mod, handle)
            }
        }
    }
}

@Composable
private fun ReorderRow(name: String, count: Int, key: String, preview: Shot?, modifier: Modifier, handle: Modifier) {
    val dragBg = MaterialTheme.colorScheme.surfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .background(dragBg, RoundedCornerShape(18.dp))
            .padding(horizontal = 14.dp)
    ) {
        Box(
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(if (Sec.isApp(key)) Sec.tint(key) else MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        ) {
            if (preview != null) AsyncImage(preview.uri, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(name, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
            Text(stringResource(R.string.group_items, fmtNum(count)), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Box(modifier = handle.size(48.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Menu, "drag", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------- duplicates

@Composable
fun DuplicatesScreen(vm: MainViewModel, onBack: () -> Unit, onTrash: (List<Shot>) -> Unit, onOpenShot: (Long, List<Long>) -> Unit = { _, _ -> }) {
    val groups by vm.dupGroups.collectAsState()
    val nearPairs by vm.nearDupPairs.collectAsState()
    val kept = vm.dupKept   // dups the user chose to keep
    val similarSel = vm.dupSimilarSel // similar shots: NOTHING pre-selected, he picks
    var confirmSimilar by remember { mutableStateOf(false) }
    val allDups = groups.flatMap { it.dups }
    val chosen = allDups.filter { it.id !in kept }
    val mb = chosen.sumOf { it.sizeBytes } / 1048576.0
    val similarChosen = nearPairs.flatMap { listOf(it.first, it.second) }.distinctBy { it.id }.filter { it.id in similarSel }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.dups_title), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
                Text(
                    stringResource(R.string.dups_summary, fmtNum(chosen.size), String.format(java.util.Locale.US, "%.0f", mb)),
                    fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (allDups.isNotEmpty()) {
                TextButton(onClick = {
                    if (kept.isEmpty()) kept.addAll(allDups.map { it.id }) else kept.clear()
                }) { Text(stringResource(R.string.select_all)) }
            }
        }

        if (groups.isEmpty() && nearPairs.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.dups_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(state = vm.dupsList, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                itemsIndexed(groups, key = { _, g -> g.keep.id }) { idx, g ->
                    val sameFolder = g.dups.all { it.path == g.keep.path }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 8.dp)) {
                        Text(
                            stringResource(R.string.dups_group, idx + 1, groups.size),
                            fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            stringResource(if (sameFolder) R.string.dups_same_folder else R.string.dups_diff_folders),
                            fontSize = 12.sp,
                            color = if (sameFolder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.background(
                                (if (sameFolder) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary).copy(alpha = 0.16f),
                                RoundedCornerShape(10.dp)
                            ).padding(horizontal = 10.dp, vertical = 2.dp)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DupThumb(g.keep, stringResource(R.string.dups_keep), selected = false, isKeep = true, onOpen = { onOpenShot(g.keep.id, listOf(g.keep.id) + g.dups.map { it.id }) }) { }
                            for (d in g.dups) {
                                val sel = d.id !in kept
                                DupThumb(d, stringResource(R.string.dups_del), selected = sel, isKeep = false, onOpen = { onOpenShot(d.id, listOf(g.keep.id) + g.dups.map { it.id }) }) {
                                    if (sel) kept.add(d.id) else kept.remove(d.id)
                                }
                            }
                        }
                        Column(modifier = Modifier.padding(start = 12.dp).width(96.dp)) {
                            Text(stringResource(R.string.dups_match, g.matchPct), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                stringResource(R.string.dups_size, String.format(java.util.Locale.US, "%.1f", g.keep.sizeBytes / 1048576.0)),
                                fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                if (nearPairs.isNotEmpty()) {
                    item(key = "similar-header") {
                        Text(
                            stringResource(R.string.similar_shots),
                            fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.padding(start = 4.dp, top = 24.dp, bottom = 2.dp)
                        )
                        Text(
                            stringResource(R.string.similar_hint),
                            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                        )
                    }
                    itemsIndexed(nearPairs, key = { _, pr -> "near-" + pr.first.id + "-" + pr.second.id }) { _, pr ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(vertical = 6.dp)
                        ) {
                            for (sh in listOf(pr.first, pr.second)) {
                                val sel = sh.id in similarSel
                                DupThumb(sh, sh.name.removePrefix("Screenshot_").removeSuffix(".png"), selected = sel, isKeep = false, onOpen = { onOpenShot(sh.id, listOf(pr.first.id, pr.second.id)) }) {
                                    if (sel) similarSel.remove(sh.id) else similarSel.add(sh.id)
                                }
                            }
                        }
                    }
                }
            }
        }

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (groups.isNotEmpty()) {
                Button(
                    onClick = { onTrash(chosen) },
                    enabled = chosen.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) { Text(stringResource(R.string.dups_move, fmtNum(chosen.size)), fontSize = 16.sp) }
                Spacer(Modifier.height(6.dp))
                Text(stringResource(R.string.dups_move_sub), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (nearPairs.isNotEmpty()) {
                if (groups.isNotEmpty()) Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { confirmSimilar = true },
                    enabled = similarChosen.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) { Text(stringResource(R.string.delete_selected, fmtNum(similarChosen.size)), fontSize = 16.sp) }
            }
        }
        if (confirmSimilar) {
            AlertDialog(
                onDismissRequest = { confirmSimilar = false },
                confirmButton = {
                    TextButton(onClick = {
                        confirmSimilar = false
                        onTrash(similarChosen)
                        similarSel.clear()
                    }) { Text(stringResource(R.string.delete)) }
                },
                dismissButton = {
                    TextButton(onClick = { confirmSimilar = false }) { Text(stringResource(R.string.cancel)) }
                },
                title = { Text(stringResource(R.string.confirm_delete_title)) },
                text = { Text(stringResource(R.string.confirm_delete_body, fmtNum(similarChosen.size))) }
            )
        }
    }
}

@Composable
private fun DupThumb(shot: Shot, label: String, selected: Boolean, isKeep: Boolean, onOpen: () -> Unit, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(102.dp)) {
    Box(
        modifier = Modifier
            .width(102.dp)
            .height(124.dp)
            .clip(RoundedCornerShape(16.dp))
            .then(if (selected) Modifier.border(2.dp, primary, RoundedCornerShape(16.dp)) else Modifier)
            .clickable(enabled = !isKeep, onClick = onClick)
    ) {
        AsyncImage(shot.uri, shot.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        if (selected) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.align(Alignment.TopStart).padding(8.dp).size(26.dp).background(primary, CircleShape)
            ) { Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp)) }
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(26.dp)
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.72f), CircleShape)
                .clickable(onClick = onOpen)
        ) { Icon(Icons.Filled.OpenInFull, null, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(14.dp)) }
        Box(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.72f)).padding(vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) { Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onBackground, maxLines = 1) }
    }
    Text(
        folderName(folderKey(shot.path)),
        fontSize = 11.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
        modifier = Modifier.padding(top = 4.dp)
    )
    }
}

// ---------------------------------------------------------------- locked-section sheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockSheet(name: String, fingerprintAvailable: Boolean, onFingerprint: () -> Unit, onPin: () -> Unit, onCancel: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onCancel, containerColor = MaterialTheme.colorScheme.surfaceVariant) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(64.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
            ) { Icon(Icons.Filled.Lock, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(30.dp)) }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.sec_locked_title, name), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.sec_locked_sub), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(20.dp))
            if (fingerprintAvailable) {
                Button(onClick = onFingerprint, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(stringResource(R.string.unlock_fp), fontSize = 16.sp) }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = onPin, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(stringResource(R.string.unlock_pin), fontSize = 16.sp) }
            } else {
                Button(onClick = onPin, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text(stringResource(R.string.unlock_pin), fontSize = 16.sp) }
            }
            TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) }
        }
    }
}
