package com.wannoous.wlens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.zIndex
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.animation.core.VectorConverter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.composed
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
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
    onEditGroup: (String) -> Unit,     // a custom group's rules editor
    onCleanOld: (Long) -> Unit = {}    // old-shots cleanup, now a smart suggestion
) {
    val collections by vm.collections.collectAsState()
    val counts by vm.categoryCounts.collectAsState()
    var cleanDialog by remember { mutableStateOf(false) }
    val dupCount by vm.duplicateCount.collectAsState()
    val phoneCount by vm.phoneCount.collectAsState()
    val appKeys by vm.appKeys.collectAsState()
    val catKeys by vm.catKeys.collectAsState()
    val visible by vm.visibleShots.collectAsState()
    val locked by vm.lockedNow.collectAsState()
    val starred by vm.starredCount.collectAsState()
    var newGroup by remember { mutableStateOf(false) }
    android.util.Log.d("WLDRAG", "compose appKeys=$appKeys")
    val workApps = remember(appKeys) { mutableStateListOf<String>().apply { addAll(appKeys) } }
    val workCats = remember(catKeys) { mutableStateListOf<String>().apply { addAll(catKeys) } }
    val cardBounds = remember { HashMap<String, Rect>() }
    var dragKey by remember { mutableStateOf<String?>(null) }
    // the cell under the finger; the swap happens on release, so no card is moved in the layout during the gesture (moving a laid-out node cancels its own touch gesture)
    var dropKey by remember { mutableStateOf<String?>(null) }
    fun saveOrder() = vm.setSectionOrder(workApps.toList() + workCats.toList())
    val scroll = rememberScrollState()
    var dragPos by remember { mutableStateOf(Offset.Zero) }
    var dragStartPos by remember { mutableStateOf(Offset.Zero) }
    var dragStartScroll by remember { mutableStateOf(0) }
    var viewport by remember { mutableStateOf<Rect?>(null) }
    var dragList by remember { mutableStateOf<List<String>?>(null) }
    fun hover(k: String, list: List<String>, abs: Offset) {
        val over = list.firstOrNull { it != k && cardBounds[it]?.contains(abs) == true }
        // keep the last cell the finger was over when it drifts into a gap or past the edge; clear only when it returns to its own cell
        if (over != null) dropKey = over else if (cardBounds[k]?.contains(abs) == true) dropKey = null
    }
    // auto-scroll while a card is held near the top or bottom edge of the screen
    LaunchedEffect(dragKey) {
        while (dragKey != null) {
            val vp = viewport
            if (vp != null) {
                val step = when {
                    dragPos.y < vp.top + 140f -> -22f
                    dragPos.y > vp.bottom - 140f -> 22f
                    else -> 0f
                }
                if (step != 0f) {
                    scroll.scrollBy(step)
                    dragList?.let { l -> dragKey?.let { hover(it, l, dragPos) } }
                }
            }
            kotlinx.coroutines.delay(16)
        }
    }
    fun dragMod(k: String, list: androidx.compose.runtime.snapshots.SnapshotStateList<String>, custom: Boolean): Modifier =
        Modifier.gridDrag(k, cardBounds,
            // the other cards slide into the places they would take if the held card were dropped now; null = no drag running
            shift = {
                val dk = dragKey; val hit = dropKey
                if (dk == null) null
                else if (dk == k || hit == null) Offset.Zero
                else {
                    val me = list.indexOf(k); val from = list.indexOf(dk); val to = list.indexOf(hit)
                    if (me < 0 || from < 0 || to < 0) Offset.Zero
                    else {
                        val p = list.toMutableList(); p.removeAt(from); p.add(to, dk)
                        val slotKey = list.getOrNull(p.indexOf(k))
                        val a = cardBounds[k]?.topLeft; val b = slotKey?.let { cardBounds[it]?.topLeft }
                        if (a != null && b != null) b - a else Offset.Zero
                    }
                }
            },
            offset = { if (dragKey == k) (dragPos - dragStartPos) + Offset(0f, (scroll.value - dragStartScroll).toFloat()) else Offset.Zero },
            onStart = { start -> dragKey = k; dragList = list.toList(); dragStartPos = start; dragPos = start; dragStartScroll = scroll.value },
            onMove = { abs -> dragPos = abs; hover(k, list, abs) },
            onEnd = { moved ->
                val hit = dropKey
                dragKey = null; dropKey = null; dragList = null
                val me = list.indexOf(k)
                android.util.Log.d("WLDRAG", "end k=$k hit=$hit me=$me list=$list workApps=${workApps.toList()} appKeys=$appKeys")
                if (hit != null && me >= 0) {
                    val hi = list.indexOf(hit)
                    // insert at the drop spot; the cards in between shift by one place
                    if (hi >= 0) { list.removeAt(me); list.add(hi, k); android.util.Log.d("WLDRAG", "after list=$list"); saveOrder() }
                } else if (!moved && custom) onEditGroup(k)
            })

    val pending by vm.pendingCount.collectAsState()
    val indexing = pending > 0
    val liveApps = workApps.filter { (counts[it] ?: 0) > 0 }
    // while a re-index runs, keep showing the sections that were there before it, greyed as updating
    var lastApps by remember { mutableStateOf(liveApps) }
    LaunchedEffect(liveApps, indexing) { if (!indexing) lastApps = liveApps }
    val shownApps = if (indexing) (liveApps + lastApps).distinct() else liveApps
    val updatingLabel = stringResource(R.string.updating_sections)
    val lockedLabel = stringResource(R.string.sec_locked)

    Column(modifier = Modifier.fillMaxSize().onGloballyPositioned { viewport = it.boundsInRoot() }.verticalScroll(scroll)) {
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
                run {
                    @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                    androidx.compose.foundation.layout.FlowRow(maxItemsInEachRow = 2, modifier = Modifier.fillMaxWidth()) {
                        for (k in shownApps) key(k) {
                            val updating = indexing && (counts[k] ?: 0) == 0
                            AppCard(
                                name = sectionName(k, collections),
                                count = counts[k] ?: 0,
                                key = k,
                                locked = k in locked,
                                lockedLabel = lockedLabel,
                                updating = updating,
                                updatingLabel = updatingLabel,
                                preview = null,
                                highlighted = dragKey == k,
                                modifier = Modifier.fillMaxWidth(0.5f).then(dragMod(k, workApps, false))
                            ) { onOpenSection(k) }
                        }
                    }
                }
            }
        }

        SectionLabel(stringResource(R.string.sections_cats))
        Column(modifier = Modifier.padding(horizontal = 11.dp)) {
            val all: List<String?> = workCats.toList() + null
            run {
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(maxItemsInEachRow = 2, modifier = Modifier.fillMaxWidth()) {
                    for (k in all) key(k ?: "+") {
                        if (k != null) {
                            val col = collections.firstOrNull { it.key == k }
                            CategoryCard(
                                name = sectionName(k, collections),
                                countText = if (k in locked) lockedLabel else stringResource(R.string.group_items, fmtNum(counts[k] ?: 0)),
                                locked = k in locked,
                                iconKey = k, custom = col?.custom == true,
                                highlighted = dragKey == k,
                                modifier = Modifier.fillMaxWidth(0.5f).then(dragMod(k, workCats, col?.custom == true))
                            ) { onOpenSection(k) }
                        } else {
                            CategoryCard(
                                name = stringResource(R.string.numbers_title), countText = stringResource(R.string.group_items, fmtNum(phoneCount)), locked = false,
                                iconKey = "numbers",
                                modifier = Modifier.fillMaxWidth(0.5f)
                            ) { onOpenSpecial("phones") }
                            CategoryCard(
                                name = stringResource(R.string.new_group), countText = stringResource(R.string.new_group_sub), locked = false,
                                iconKey = "+",
                                modifier = Modifier.fillMaxWidth(0.5f)
                            ) { newGroup = true }
                        }
                    }
                }
            }
        }

        SectionLabel(stringResource(R.string.smart_suggestions))
        if (dupCount > 0) {
            SuggestionRow(stringResource(R.string.suggest_duplicates, fmtNum(dupCount)), stringResource(R.string.show)) {
                onOpenSpecial("dups")
            }
        }
        SuggestionRow(stringResource(R.string.suggest_old), stringResource(R.string.clean_title)) { cleanDialog = true }
        Spacer(Modifier.height(24.dp))
    }

    if (cleanDialog) {
        AlertDialog(
            onDismissRequest = { cleanDialog = false },
            title = { Text(stringResource(R.string.clean_old)) },
            text = {
                Column {
                    listOf(
                        90L * 24 * 3600 * 1000 to stringResource(R.string.older_than_3),
                        180L * 24 * 3600 * 1000 to stringResource(R.string.older_than_6),
                        365L * 24 * 3600 * 1000 to stringResource(R.string.older_than_12)
                    ).forEach { (age, label) ->
                        TextButton(onClick = { cleanDialog = false; onCleanOld(age) }) { Text(label, fontSize = 16.sp) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { cleanDialog = false }) { Text(stringResource(R.string.cancel)) } }
        )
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
    preview: com.wannoous.wlens.data.Shot? = null, highlighted: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit
) {
    SectionCard(
        name = name,
        countText = if (locked) lockedLabel else if (updating) updatingLabel else stringResource(R.string.group_items, fmtNum(count)),
        locked = locked, iconKey = key, custom = false, highlighted = highlighted,
        modifier = modifier.alpha(if (updating) 0.55f else 1f), onClick = { if (!updating) onClick() }
    )
}

@Composable
fun CategoryCard(name: String, countText: String, locked: Boolean, modifier: Modifier = Modifier, iconKey: String = "", custom: Boolean = false, highlighted: Boolean = false, onClick: () -> Unit) {
    SectionCard(name, countText, locked, iconKey, custom, highlighted, modifier, onClick)
}

/** One card size for apps and categories: icon on the start, name + count. */
@Composable
fun SectionCard(name: String, countText: String, locked: Boolean, iconKey: String, custom: Boolean, highlighted: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(modifier = modifier.padding(5.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(88.dp)
                .background(if (highlighted) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f).compositeOver(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)) else MaterialTheme.colorScheme.surfaceVariant, shape)
                .then(if (highlighted) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                .clip(shape)
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(name, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, lineHeight = 18.sp)
                Text(countText, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
            SectionIcon(iconKey, locked, custom)
        }
    }
}

@Composable
fun SectionIcon(key: String, locked: Boolean, custom: Boolean) {
    // real brand logo (vector, drawn white on the brand color) instead of a plain letter
    val brand: Pair<Color, String>? = when (key) {
        "whatsapp" -> Color(0xFF25D366) to "whatsapp"
        "telegram" -> Color(0xFF26A5E4) to "telegram"
        "messenger" -> Color(0xFF7B4DFF) to "messenger"
        "fblite" -> Color(0xFF1877F2) to "fblite"
        "facebook" -> Color(0xFF1877F2) to "facebook"
        else -> null
    }
    if (brand != null) {
        if (brand.second == "facebook" && !locked) {
            // Facebook: its logo as is, a blue disc with a white "f" filling the whole avatar
            Box(modifier = Modifier.size(34.dp).background(Color.White, androidx.compose.foundation.shape.CircleShape)) {
                LogoIcon("facebook", brand.first, Modifier.fillMaxSize())
            }
        } else if (brand.second == "fblite" && !locked) {
            // Facebook Lite has its own icon: a white disc with a blue "f" (the inverse of Facebook's). The logo path is a disc with the "f" cut out,
            // so a blue disc under it, covered by the white path, leaves only the "f" blue.
            Box(modifier = Modifier.size(34.dp).background(Color.White, androidx.compose.foundation.shape.CircleShape)) {
                Box(modifier = Modifier.fillMaxSize().padding(1.dp).background(brand.first, androidx.compose.foundation.shape.CircleShape))
                LogoIcon("facebook", Color.White, Modifier.fillMaxSize())
            }
        } else
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(34.dp).background(brand.first, androidx.compose.foundation.shape.CircleShape)) {
            if (locked) Icon(Icons.Filled.Lock, null, tint = Color.White, modifier = Modifier.size(18.dp))
            else LogoIcon(brand.second, Color.White, Modifier.size(22.dp))
        }
    } else {
        val vec = when (key) {
            "receipts" -> Icons.Filled.Receipt
            "chats" -> Icons.Filled.ChatBubbleOutline
            "links" -> Icons.Filled.Link
            "codes" -> Icons.Filled.Code
            "maps" -> Icons.Filled.Place
            "study" -> Icons.Filled.MenuBook
            "tickets" -> Icons.Filled.ConfirmationNumber
            "qr" -> Icons.Filled.QrCode2
            "numbers" -> Icons.Filled.Dialpad
            "+" -> Icons.Filled.Add
            else -> Icons.Filled.Folder
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(34.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
        ) {
            Icon(if (locked) Icons.Filled.Lock else vec, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
        }
    }
}

/** Long-press then drag; the card stays in its cell and swaps with the cell under the finger. */
fun Modifier.gridDrag(
    key: String, bounds: HashMap<String, Rect>,
    offset: () -> Offset,
    shift: () -> Offset?,
    onStart: (Offset) -> Unit, onMove: (Offset) -> Unit, onEnd: (Boolean) -> Unit
): Modifier = composed {
    val start0 by rememberUpdatedState(onStart)
    val move0 by rememberUpdatedState(onMove)
    val end0 by rememberUpdatedState(onEnd)
    val off0 by rememberUpdatedState(offset)
    val target = shift()
    val anim = remember { androidx.compose.animation.core.Animatable(Offset.Zero, Offset.VectorConverter) }
    LaunchedEffect(target) {
        if (target == null) anim.snapTo(Offset.Zero)
        else anim.animateTo(target, androidx.compose.animation.core.spring(stiffness = 500f))
    }
    this
        .onGloballyPositioned { bounds[key] = it.boundsInRoot() }
        .pointerInput(key) {
            var abs = Offset.Zero; var start = Offset.Zero; var moved = false
            detectDragGesturesAfterLongPress(
                onDragStart = { o -> abs = (bounds[key]?.topLeft ?: Offset.Zero) + o; start = abs; moved = false; start0(abs) },
                onDrag = { change, amt ->
                    change.consume(); abs += amt
                    if ((abs - start).getDistance() > 24f) moved = true
                    move0(abs)
                },
                onDragEnd = { end0(moved) },
                onDragCancel = { end0(false) }
            )
        }
        .graphicsLayer {
            val o = off0() + anim.value
            translationX = o.x; translationY = o.y
            val lifted = off0() != Offset.Zero
            scaleX = if (lifted) 1.04f else 1f; scaleY = scaleX
            shadowElevation = if (lifted) 24f else 0f
        }
        .zIndex(if (offset() != Offset.Zero) 1f else 0f)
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
