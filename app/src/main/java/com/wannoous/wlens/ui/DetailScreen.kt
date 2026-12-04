package com.wannoous.wlens.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import kotlin.math.abs
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannoous.wlens.R
import com.wannoous.wlens.categorize.Entity
import com.wannoous.wlens.categorize.EntityExtractor
import com.wannoous.wlens.data.Shot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun shareText(context: Context, text: String) {
    if (text.isBlank()) return
    try {
        val i = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_TEXT, text)
        }
        val ch = android.content.Intent.createChooser(i, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(ch)
    } catch (e: Exception) { }
}

fun copyText(context: Context, cm: androidx.compose.ui.platform.ClipboardManager, text: String, msg: String) {
    cm.setText(AnnotatedString(text))
    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
fun DetailScreen(
    vm: MainViewModel,
    shotId: Long,
    neighborIds: List<Long> = emptyList(),
    onBack: () -> Unit,
    onShare: (Shot) -> Unit,
    onTrash: (Shot) -> Unit,
    sourceSection: String? = null,
    onRemoveFromSection: (Shot) -> Unit = {}
) {
    var curId by remember(shotId) { mutableStateOf(shotId) }
    val shot by vm.shotFlow(curId).collectAsState(initial = null)
    val collections by vm.collections.collectAsState()
    val tags by vm.tagsFor(curId).collectAsState(initial = emptyList())
    val reReading by vm.reReading.collectAsState()
    val context = LocalContext.current
    val cm = LocalClipboardManager.current
    var pickGroup by remember { mutableStateOf(false) }
    var editTags by remember { mutableStateOf(false) }
    var confirmDeleteShot by remember { mutableStateOf(false) }
    var fullView by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    val s = shot ?: return

    val entities = remember(s.text) { if (s.text.isBlank()) emptyList() else EntityExtractor.extract(s.text) }
    val copiedMsg = stringResource(R.string.copied)
    val textCopiedMsg = stringResource(R.string.text_copied)

    // swipe left/right on the detail page itself moves to the neighbouring shot of the list it was opened from
    val navIds = if (neighborIds.isNotEmpty() && curId in neighborIds) neighborIds else listOf(curId)
    val pageScroll = rememberScrollState()
    LaunchedEffect(curId) { pageScroll.scrollTo(0) }
    val rtlPage = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    Column(modifier = Modifier
        .fillMaxSize()
        .pointerInput(curId, navIds) {
            var total = 0f
            detectHorizontalDragGestures(
                onDragStart = { total = 0f },
                onDragCancel = { total = 0f },
                onDragEnd = {
                    val thresh = size.width * 0.25f
                    val at = navIds.indexOf(curId)
                    val goNext = if (rtlPage) total > thresh else total < -thresh
                    val goPrev = if (rtlPage) total < -thresh else total > thresh
                    if (goNext && at >= 0 && at < navIds.lastIndex) curId = navIds[at + 1]
                    else if (goPrev && at > 0) curId = navIds[at - 1]
                    total = 0f
                }
            ) { _, dx -> total += dx }
        }
        .verticalScroll(pageScroll)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.detail_title), fontSize = 26.sp, color = MaterialTheme.colorScheme.onBackground, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text(
                    SimpleDateFormat("d MMMM yyyy - h:mm a", Locale.getDefault()).format(Date(s.dateAdded)),
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = { vm.toggleStar(s.id, !s.starred) },
                modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, androidx.compose.foundation.shape.CircleShape)
            ) {
                Icon(
                    if (s.starred) Icons.Filled.Star else Icons.Filled.StarBorder,
                    contentDescription = stringResource(if (s.starred) R.string.unfavorite else R.string.favorite),
                    tint = if (s.starred) androidx.compose.ui.graphics.Color(0xFFFFC94D) else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = { showInfo = true },
                modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, androidx.compose.foundation.shape.CircleShape)
            ) {
                Icon(
                    Icons.Filled.Info,
                    contentDescription = stringResource(R.string.info_title),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // top chip: red "حذف", same delete path as the delete button below (asks to confirm, then opens the next shot)
            TextButton(onClick = { onTrash(s) }) {
                Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error, maxLines = 1, softWrap = false)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height((LocalConfiguration.current.screenHeightDp * 0.58f).dp)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .clickable { fullView = true },
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = s.uri,
                contentDescription = s.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (s.catRule != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(18.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.ruled_into, sectionName(s.catRule!!, collections)),
                        fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    if (s.catRuleWords.isNotBlank()) Text(
                        stringResource(R.string.ruled_because, s.catRuleWords.replace(",", "، ")),
                        fontSize = 13.sp, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                    )
                }
                TextButton(onClick = { vm.undoRuleFiling(s.id) }) { Text(stringResource(R.string.undo)) }
            }
        }

        SectionLabel(stringResource(R.string.extracted_text))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(18.dp))
                .padding(16.dp)
        ) {
            if (s.text.isBlank()) {
                Text(stringResource(R.string.no_text_found), color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(highlightEntities(s.text, entities), color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp)
            }
        }

        if (entities.isNotEmpty()) {
            Text(
                stringResource(R.string.tap_to_copy),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (e in entities.distinctBy { it.kind to it.value }.take(8)) {
                    SuggestionChip(
                        onClick = { copyText(context, cm, e.value, copiedMsg) },
                        label = { Text(e.value.take(24), maxLines = 1) }
                    )
                }
            }
        }

        // full text: share or copy in one tap
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { copyText(context, cm, s.text, textCopiedMsg) },
                    enabled = s.text.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.ContentCopy, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.copy_text), fontSize = 14.sp, maxLines = 1, softWrap = false)
                }
                Button(onClick = { onShare(s) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Share, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.share_image), fontSize = 14.sp, maxLines = 1, softWrap = false)
                }
            }
            OutlinedButton(onClick = { pickGroup = true }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.add_to_group), fontSize = 13.sp, maxLines = 1, softWrap = false)
            }
            // only when opened from inside a section the shot really belongs to
            val inSource = sourceSection != null &&
                (if (sourceSection == Sec.FAV) s.starred else s.category == sourceSection)
            if (inSource) {
                OutlinedButton(
                    onClick = { onRemoveFromSection(s) }, modifier = Modifier.fillMaxWidth(),
                    border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Text(stringResource(R.string.remove_from_section_named, sectionName(sourceSection!!, collections)), fontSize = 13.sp, maxLines = 1, softWrap = false, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                }
            }
            OutlinedButton(
                onClick = { onTrash(s) }, modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
            ) {
                Text(stringResource(R.string.delete), fontSize = 13.sp, maxLines = 1, softWrap = false)
            }
        }

        // collection
        SectionLabel(stringResource(R.string.the_group))
        val colName = if (s.category != null) sectionName(s.category, collections) else stringResource(R.string.no_group)
        ClickRow(colName, null, stringResource(R.string.change)) { pickGroup = true }

        // tags
        SectionLabel(stringResource(R.string.tags))
        ClickRow(
            if (tags.isEmpty()) "—" else tags.joinToString(" - ") { it.tag },
            null,
            stringResource(R.string.edit)
        ) { editTags = true }

        Spacer(Modifier.height(24.dp))
    }

    if (showInfo) {
        val fullPath = "/storage/emulated/0/" + (if (s.path.endsWith("/")) s.path else s.path + "/") + s.name
        val sizeTxt = if (s.sizeBytes >= 1048576L) {
            String.format(Locale.getDefault(), "%.1f MB", s.sizeBytes / 1048576f)
        } else {
            String.format(Locale.getDefault(), "%d KB", s.sizeBytes / 1024L)
        }
        AlertDialog(
            onDismissRequest = { showInfo = false },
            confirmButton = { TextButton(onClick = { showInfo = false }) { Text(stringResource(R.string.close)) } },
            title = { Text(stringResource(R.string.info_title), fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    InfoLine(stringResource(R.string.info_folder), folderName(folderKey(s.path)))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f).padding(vertical = 4.dp)) {
                            Text(stringResource(R.string.info_path), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(fullPath, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                        IconButton(onClick = { copyText(context, cm, fullPath, copiedMsg) }) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.copy_text), modifier = Modifier.size(18.dp))
                        }
                    }
                    InfoLine(stringResource(R.string.info_size), sizeTxt)
                    InfoLine(stringResource(R.string.info_dims), "${s.width} × ${s.height}")
                    InfoLine(stringResource(R.string.info_date), SimpleDateFormat("d MMMM yyyy - h:mm a", Locale.getDefault()).format(Date(s.dateAdded)))
                }
            }
        )
    }

    if (fullView) {
        val ids = if (neighborIds.isNotEmpty() && curId in neighborIds) neighborIds else listOf(curId)
        FullViewer(
            ids = ids,
            startId = curId,
            resolveShot = { id -> vm.shots.value.firstOrNull { it.id == id } },
            onShare = onShare,
            onDelete = onTrash,
            onClose = { finalId -> fullView = false; curId = finalId },
            undoHost = { SectionUndoHost(vm, Modifier.align(Alignment.TopCenter).statusBarsPadding(), inDialog = true) }
        )
    }

    if (pickGroup) {
        AlertDialog(
            onDismissRequest = { pickGroup = false },
            title = { Text(stringResource(R.string.add_to_group)) },
            text = {
                Column {
                    TextButton(onClick = { vm.setCategory(curId, null); pickGroup = false }) {
                        Text(stringResource(R.string.no_group))
                    }
                    for (k in Sec.APPS) {
                        TextButton(onClick = { vm.setCategory(curId, k); pickGroup = false }) { Text(collectionLabel(k)) }
                    }
                    for (c in collections) {
                        TextButton(onClick = { vm.setCategory(curId, c.key); pickGroup = false }) {
                            Text(if (c.custom) c.nameAr else collectionLabel(c.key))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickGroup = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    if (editTags) {
        var newTag by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { editTags = false },
            title = { Text(stringResource(R.string.tags)) },
            text = {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = newTag,
                            onValueChange = { newTag = it },
                            placeholder = { Text(stringResource(R.string.add_tag_hint)) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { vm.addTag(curId, newTag); newTag = "" }) { Text("+") }
                    }
                    Spacer(Modifier.height(8.dp))
                    for (t in tags) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t.tag, modifier = Modifier.weight(1f))
                            TextButton(onClick = { vm.removeTag(curId, t.tag) }) { Text("✕") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { editTags = false }) { Text(stringResource(R.string.done)) } }
        )
    }
}

@Composable
fun collectionLabel(key: String): String = when (key) {
    "receipts" -> stringResource(R.string.cat_receipts)
    "chats" -> stringResource(R.string.cat_chats)
    "links" -> stringResource(R.string.cat_links)
    "codes" -> stringResource(R.string.cat_codes)
    "maps" -> stringResource(R.string.cat_maps)
    "study" -> stringResource(R.string.cat_study)
    "tickets" -> stringResource(R.string.cat_tickets)
    "qr" -> stringResource(R.string.cat_qr)
    "whatsapp" -> stringResource(R.string.app_whatsapp)
    "telegram" -> stringResource(R.string.app_telegram)
    "messenger" -> stringResource(R.string.app_messenger)
    "fblite" -> stringResource(R.string.app_fblite)
    "favorites" -> stringResource(R.string.fav_title)
    else -> key
}

@Composable
fun highlightEntities(text: String, entities: List<Entity>): AnnotatedString {
    val accent = MaterialTheme.colorScheme.primary
    return buildAnnotatedString {
        var pos = 0
        for (e in entities) {
            if (e.start > pos) append(text.substring(pos, e.start))
            withStyle(SpanStyle(background = accent.copy(alpha = 0.45f), color = MaterialTheme.colorScheme.onBackground)) {
                append(text.substring(e.start, e.end))
            }
            pos = e.end
        }
        if (pos < text.length) append(text.substring(pos))
    }
}

@Composable
private fun FullViewer(
    ids: List<Long>,
    startId: Long,
    resolveShot: (Long) -> Shot?,
    onShare: (Shot) -> Unit,
    onDelete: (Shot) -> Unit,
    onClose: (Long) -> Unit,
    undoHost: @Composable BoxScope.() -> Unit = {}
) {
    DisposableEffect(Unit) { UndoSurface.inViewer = true; onDispose { UndoSurface.inViewer = false } }
    var rawIndex by remember { mutableIntStateOf(ids.indexOf(startId).coerceAtLeast(0)) }
    // the list shrinks when a shot is deleted from the viewer; never let the page index point past its end
    val index = rawIndex.coerceIn(0, (ids.size - 1).coerceAtLeast(0))
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var dragX by remember { mutableFloatStateOf(0f) }
    var chrome by remember { mutableStateOf(true) }
    var confirmDel by remember { mutableStateOf(false) }
    val cur = resolveShot(ids[index])

    Dialog(
        onDismissRequest = { onClose(ids[index]) },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize().background(Color.Black)
        ) {
            val w = constraints.maxWidth.toFloat()
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl

            // previous, current and next page, sliding with the finger
            for (p in (index - 1)..(index + 1)) {
                if (p < 0 || p > ids.lastIndex) continue
                val sh = resolveShot(ids[p]) ?: continue
                val isCur = p == index
                AsyncImage(
                    model = sh.uri,
                    contentDescription = sh.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = (if (rtl) -1f else 1f) * (p - index) * w + dragX + (if (isCur) offset.x else 0f)
                            translationY = if (isCur) offset.y else 0f
                            scaleX = if (isCur) scale else 1f
                            scaleY = if (isCur) scale else 1f
                        }
                )
            }

            // gestures: pinch + pan + horizontal swipe, no pager so nothing fights over events
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { chrome = !chrome },
                            onDoubleTap = {
                                if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f
                            }
                        )
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var pinching = false
                            var dragging = false
                            var sumX = 0f
                            var sumY = 0f
                            do {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.count { it.pressed }
                                if (pressed >= 2) {
                                    pinching = true
                                    val ns = (scale * event.calculateZoom()).coerceIn(1f, 6f)
                                    scale = ns
                                    offset = if (ns > 1f) offset + event.calculatePan() else Offset.Zero
                                    event.changes.forEach { if (it.position != it.previousPosition) it.consume() }
                                } else if (pressed == 1 && !pinching) {
                                    val ch = event.changes.first()
                                    val d = ch.position - ch.previousPosition
                                    if (scale > 1f) {
                                        offset += d
                                        ch.consume()
                                    } else {
                                        // slow swipes move only a few px per event: judge the drag by the total since the finger went down
                                        var step = 0f
                                        if (!dragging) {
                                            sumX += d.x; sumY += d.y
                                            if (abs(sumX) > viewConfiguration.touchSlop && abs(sumX) > abs(sumY)) { dragging = true; step = sumX }
                                        } else step = d.x
                                        if (dragging) {
                                            var nx = dragX + step
                                            // the previous shot sits to the right in LTR and to the left in RTL: damp only the side with nothing behind it
                                            val towardPrev = if (rtl) nx < 0 else nx > 0
                                            val pastStart = index == 0 && towardPrev
                                            val pastEnd = index == ids.lastIndex && !towardPrev && nx != 0f
                                            if (pastStart || pastEnd) nx = dragX + step * 0.35f
                                            dragX = nx
                                            ch.consume()
                                        }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                            if (dragging) {
                                val thresh = w * 0.15f
                                val goNext = if (rtl) dragX > thresh else dragX < -thresh
                                val goPrev = if (rtl) dragX < -thresh else dragX > thresh
                                when {
                                    goNext && index < ids.lastIndex -> rawIndex = index + 1
                                    goPrev && index > 0 -> rawIndex = index - 1
                                }
                                dragX = 0f
                            }
                            if (scale <= 1f) { scale = 1f; offset = Offset.Zero }
                        }
                    }
            )

            if (chrome) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .statusBarsPadding()
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    IconButton(onClick = { onClose(ids[index]) }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.close), tint = Color.White)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(fmtNum(index + 1) + " / " + fmtNum(ids.size), color = Color.White, fontSize = 14.sp)
                    Spacer(Modifier.width(14.dp))
                }
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .navigationBarsPadding()
                        .padding(vertical = 4.dp)
                ) {
                    TextButton(onClick = { cur?.let(onShare) }) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.Share, contentDescription = null, tint = Color.White)
                            Text(stringResource(R.string.share), color = Color.White, fontSize = 12.sp)
                        }
                    }
                    TextButton(onClick = { cur?.let(onDelete) }) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(Icons.Filled.Delete, contentDescription = null, tint = Color.White)
                            Text(stringResource(R.string.delete), color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }

            undoHost()
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
    }
}


/** One Undo snackbar for the whole app: bulk move / remove from section, and a pending delete (file removed only after it expires). */
object UndoSurface { var inViewer by mutableStateOf(false) }

@Composable
fun SectionUndoHost(vm: MainViewModel, modifier: Modifier = Modifier, inDialog: Boolean = false) {
    // the full-screen viewer is its own window, so while it is open the undo bar is drawn inside it (and only there)
    val active = inDialog == UndoSurface.inViewer
    val host = remember { androidx.compose.material3.SnackbarHostState() }
    val ev by vm.bulkEvent.collectAsState()
    val del by vm.pendingDelete.collectAsState()
    val collections by vm.collections.collectAsState()
    val undoLabel = stringResource(R.string.undo)
    val msg = ev?.let {
        if (it.target != null) stringResource(R.string.moved_snackbar, fmtNum(it.count), sectionName(it.target, collections))
        else stringResource(R.string.removed_snackbar, fmtNum(it.count))
    }
    val delMsg = stringResource(R.string.deleted_snackbar)
    LaunchedEffect(ev, active) {
        if (active && ev != null) {
            val res = showFor3s(host, msg ?: "", undoLabel)
            if (res == androidx.compose.material3.SnackbarResult.ActionPerformed) vm.undoLastBulk() else vm.clearBulkEvent()
        }
    }
    LaunchedEffect(del, active) {
        if (active && del != null) {
            val res = showFor3s(host, delMsg, undoLabel)
            if (res == androidx.compose.material3.SnackbarResult.ActionPerformed) vm.undoDelete() else vm.commitDelete()
        }
    }
    androidx.compose.material3.SnackbarHost(host, modifier = modifier.padding(top = 8.dp))
}


/** Undo snackbar that stays exactly 3 seconds (Material's own presets are 4 s and 10 s). */
private suspend fun showFor3s(host: androidx.compose.material3.SnackbarHostState, msg: String, action: String): androidx.compose.material3.SnackbarResult =
    kotlinx.coroutines.coroutineScope {
        val timer = launch { kotlinx.coroutines.delay(3000); host.currentSnackbarData?.dismiss() }
        val res = host.showSnackbar(msg, actionLabel = action, duration = androidx.compose.material3.SnackbarDuration.Indefinite)
        timer.cancel()
        res
    }
