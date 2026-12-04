package com.wannoous.wlens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.wannoous.wlens.R
import com.wannoous.wlens.categorize.Entity
import kotlin.math.abs
import kotlin.math.roundToInt


val TYPE_KINDS = listOf(Entity.Kind.URL, Entity.Kind.PHONE, Entity.Kind.EMAIL, Entity.Kind.ACCOUNT)

/** Saved order (names) completed with any type not in it yet. */
fun resolveTypeOrder(saved: List<String>): List<Entity.Kind> {
    val out = ArrayList<Entity.Kind>()
    for (n in saved) { val k = TYPE_KINDS.firstOrNull { it.name == n }; if (k != null && k !in out) out.add(k) }
    for (k in TYPE_KINDS) if (k !in out) out.add(k)
    return out
}

@Composable
fun typeName(k: Entity.Kind): String = stringResource(when (k) {
    Entity.Kind.URL -> R.string.type_links
    Entity.Kind.PHONE -> R.string.type_phones
    Entity.Kind.EMAIL -> R.string.type_emails
    else -> R.string.type_accounts
})

@Composable
fun typeHeadingName(k: Entity.Kind): String = stringResource(when (k) {
    Entity.Kind.URL -> R.string.type_h_links
    Entity.Kind.PHONE -> R.string.type_h_phones
    Entity.Kind.EMAIL -> R.string.type_h_emails
    else -> R.string.type_h_accounts
})

/**
 * The data-type chip strip: tap filters, long-press then drag reorders (saved on release),
 * the gear at the end opens the manage sheet.
 */
@Composable
fun TypeChipsRow(
    order: List<Entity.Kind>, counts: Map<Entity.Kind, Int>, hidden: Set<Entity.Kind>, selected: Entity.Kind?,
    onSelect: (Entity.Kind?) -> Unit, onReorder: (List<Entity.Kind>) -> Unit, onOpenSettings: () -> Unit,
    leading: @Composable RowScope.() -> Unit = {}
) {
    val work = remember(order) { mutableStateListOf<Entity.Kind>().apply { addAll(order) } }
    val bounds = remember { HashMap<Entity.Kind, Pair<Float, Float>>() }
    var dragK by remember { mutableStateOf<Entity.Kind?>(null) }
    var dragDx by remember { mutableStateOf(0f) }
    var dropK by remember { mutableStateOf<Entity.Kind?>(null) }
    fun shown(k: Entity.Kind) = k !in hidden && ((counts[k] ?: 0) > 0 || selected == k)
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(), enabled = dragK == null).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leading()
        if (work.any { shown(it) }) Box(Modifier.width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outlineVariant))
        for (k in work.toList()) {
            if (!shown(k)) continue
            key(k) {
                val isDrag = dragK == k
                Box(
                    modifier = Modifier
                        .onGloballyPositioned { c -> val p = c.positionInParent(); bounds[k] = p.x to (p.x + c.size.width) }
                        .zIndex(if (isDrag) 1f else 0f)
                        .then(if (isDrag || dropK == k) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)) else Modifier)
                        .pointerInput(k) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { dragK = k; dragDx = 0f },
                                onDrag = { change, amt ->
                                    change.consume()
                                    dragDx += amt.x
                                    val me = bounds[k]
                                    if (me != null) {
                                        val cx = (me.first + me.second) / 2 + dragDx
                                        dropK = work.firstOrNull { j -> j != k && shown(j) && bounds[j]?.let { cx >= it.first && cx <= it.second } == true }
                                    }
                                },
                                onDragEnd = {
                                    val j = dropK
                                    if (j != null) { val a = work.indexOf(k); val c = work.indexOf(j); if (a >= 0 && c >= 0) { work[a] = j; work[c] = k; onReorder(work.toList()) } }
                                    dragK = null; dropK = null; dragDx = 0f
                                },
                                onDragCancel = { dragK = null; dropK = null; dragDx = 0f }
                            )
                        }
                ) {
                    FilterChip(
                        selected = selected == k,
                        onClick = { onSelect(if (selected == k) null else k) },
                        label = { Text(typeName(k), maxLines = 1, softWrap = false) }
                    )
                }
            }
        }
        AssistChip(
            onClick = onOpenSettings,
            label = { Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.type_settings_title), modifier = Modifier.size(18.dp)) }
        )
    }
}

/** One section chip as shown in the manage sheet: stable key, display label, shot count. */
data class SecChipEntry(val key: String, val label: String, val count: Int)

/**
 * Manage sheet: one row per data type with a count, a drag handle to reorder, and a show/hide
 * switch, then the strip's section chips (favorites, apps, categories) with the same controls.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TypeSettingsSheet(
    order: List<Entity.Kind>, counts: Map<Entity.Kind, Int>, hidden: Set<Entity.Kind>,
    sections: List<SecChipEntry>, sectionHidden: Set<String>,
    onSectionReorder: (List<String>) -> Unit, onSectionHiddenChange: (Set<String>) -> Unit,
    onReorder: (List<Entity.Kind>) -> Unit, onHiddenChange: (Set<Entity.Kind>) -> Unit, onDismiss: () -> Unit
) {
    val work = remember { mutableStateListOf<Entity.Kind>().apply { addAll(order) } }
    val workS = remember { mutableStateListOf<SecChipEntry>().apply { addAll(sections) } }
    val pitch = with(LocalDensity.current) { 76.dp.toPx() }
    var dragK by remember { mutableStateOf<Entity.Kind?>(null) }
    var dragDy by remember { mutableStateOf(0f) }
    var dragS by remember { mutableStateOf<String?>(null) }
    var dragSDy by remember { mutableStateOf(0f) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MaterialTheme.colorScheme.surface) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text(stringResource(R.string.type_settings_title), fontSize = 22.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Text(stringResource(R.string.type_settings_sub), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
            Column(modifier = Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(rememberScrollState(), enabled = dragK == null && dragS == null)) {
                for (k in work.toList()) {
                    key(k) {
                        val isDrag = dragK == k
                        val on = k !in hidden
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth().padding(bottom = 12.dp).height(64.dp)
                                .zIndex(if (isDrag) 1f else 0f)
                                .offset { IntOffset(0, if (isDrag) dragDy.roundToInt() else 0) }
                                .graphicsLayer { if (isDrag) shadowElevation = 16f }
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(18.dp))
                                .padding(horizontal = 12.dp)
                        ) {
                            Text(
                                typeName(k), fontSize = 17.sp, modifier = Modifier.weight(1f).alpha(if (on) 1f else 0.5f)
                            )
                            Text(fmtNum(counts[k] ?: 0), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp))
                            Switch(checked = on, onCheckedChange = { v -> onHiddenChange(if (v) hidden - k else hidden + k) })
                            Icon(
                                Icons.Filled.Menu, null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 12.dp).size(28.dp).pointerInput(k) {
                                    detectDragGestures(
                                        onDragStart = { dragK = k; dragDy = 0f },
                                        onDrag = { change, amt ->
                                            change.consume(); dragDy += amt.y
                                            val i = work.indexOf(k)
                                            if (dragDy > pitch / 2 && i < work.lastIndex) { work.removeAt(i); work.add(i + 1, k); dragDy -= pitch }
                                            else if (dragDy < -pitch / 2 && i > 0) { work.removeAt(i); work.add(i - 1, k); dragDy += pitch }
                                        },
                                        onDragEnd = { dragK = null; dragDy = 0f; onReorder(work.toList()) },
                                        onDragCancel = { dragK = null; dragDy = 0f }
                                    )
                                }
                            )
                        }
                    }
                }
                if (workS.isNotEmpty()) {
                    Text(stringResource(R.string.type_settings_sections), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                }
                for (e in workS.toList()) {
                    key(e.key) {
                        val isDrag = dragS == e.key
                        val on = e.key !in sectionHidden
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth().padding(bottom = 12.dp).height(64.dp)
                                .zIndex(if (isDrag) 1f else 0f)
                                .offset { IntOffset(0, if (isDrag) dragSDy.roundToInt() else 0) }
                                .graphicsLayer { if (isDrag) shadowElevation = 16f }
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(18.dp))
                                .padding(horizontal = 12.dp)
                        ) {
                            Text(
                                e.label, fontSize = 17.sp, maxLines = 1, softWrap = false, modifier = Modifier.weight(1f).alpha(if (on) 1f else 0.5f)
                            )
                            Text(fmtNum(e.count), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp))
                            Switch(checked = on, onCheckedChange = { v -> onSectionHiddenChange(if (v) sectionHidden - e.key else sectionHidden + e.key) })
                            Icon(
                                Icons.Filled.Menu, null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 12.dp).size(28.dp).pointerInput(e.key) {
                                    detectDragGestures(
                                        onDragStart = { dragS = e.key; dragSDy = 0f },
                                        onDrag = { change, amt ->
                                            change.consume(); dragSDy += amt.y
                                            val i = workS.indexOfFirst { it.key == e.key }
                                            if (i >= 0) {
                                                if (dragSDy > pitch / 2 && i < workS.lastIndex) { val m = workS.removeAt(i); workS.add(i + 1, m); dragSDy -= pitch }
                                                else if (dragSDy < -pitch / 2 && i > 0) { val m = workS.removeAt(i); workS.add(i - 1, m); dragSDy += pitch }
                                            }
                                        },
                                        onDragEnd = { dragS = null; dragSDy = 0f; onSectionReorder(workS.map { it.key }) },
                                        onDragCancel = { dragS = null; dragSDy = 0f }
                                    )
                                }
                            )
                        }
                    }
                }
            }
            Text(stringResource(R.string.type_hidden_note), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 4.dp))
            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) { Text(stringResource(R.string.done)) }
        }
    }
}
