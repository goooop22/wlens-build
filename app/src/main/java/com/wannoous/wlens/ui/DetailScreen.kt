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
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
fun DetailScreen(
    vm: MainViewModel,
    shotId: Long,
    onBack: () -> Unit,
    onShare: (Shot) -> Unit,
    onTrash: (Shot) -> Unit
) {
    val shot by vm.shotFlow(shotId).collectAsState(initial = null)
    val collections by vm.collections.collectAsState()
    val tags by vm.tagsFor(shotId).collectAsState(initial = emptyList())
    val context = LocalContext.current
    val cm = LocalClipboardManager.current
    var pickGroup by remember { mutableStateOf(false) }
    var editTags by remember { mutableStateOf(false) }
    val s = shot ?: return

    val entities = remember(s.text) { if (s.text.isBlank()) emptyList() else EntityExtractor.extract(s.text) }
    val copiedMsg = stringResource(R.string.copied)
    val textCopiedMsg = stringResource(R.string.text_copied)

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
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
            TextButton(onClick = onBack) { Text("‹ " + stringResource(R.string.done)) }
        }

        ShotThumb(s, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).aspectRatio(0.62f))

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
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (e in entities.take(4)) {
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
                    onClick = { shareText(context, s.text) },
                    enabled = s.text.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Share, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.share_text), fontSize = 14.sp, maxLines = 1, softWrap = false)
                }
                Button(
                    onClick = { copyText(context, cm, s.text, textCopiedMsg) },
                    enabled = s.text.isNotBlank(),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.ContentCopy, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.copy_text), fontSize = 14.sp, maxLines = 1, softWrap = false)
                }
            }
            Text(
                stringResource(R.string.copy_hint),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onShare(s) }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.share_image), fontSize = 13.sp, maxLines = 1, softWrap = false)
                }
                OutlinedButton(onClick = { pickGroup = true }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.add_to_group), fontSize = 13.sp, maxLines = 1, softWrap = false)
                }
            }
            OutlinedButton(onClick = { onTrash(s) }, modifier = Modifier.fillMaxWidth()) {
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

    if (pickGroup) {
        AlertDialog(
            onDismissRequest = { pickGroup = false },
            title = { Text(stringResource(R.string.add_to_group)) },
            text = {
                Column {
                    TextButton(onClick = { vm.setCategory(shotId, null); pickGroup = false }) {
                        Text(stringResource(R.string.no_group))
                    }
                    for (k in Sec.APPS) {
                        TextButton(onClick = { vm.setCategory(shotId, k); pickGroup = false }) { Text(collectionLabel(k)) }
                    }
                    for (c in collections) {
                        TextButton(onClick = { vm.setCategory(shotId, c.key); pickGroup = false }) {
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
                        TextButton(onClick = { vm.addTag(shotId, newTag); newTag = "" }) { Text("+") }
                    }
                    Spacer(Modifier.height(8.dp))
                    for (t in tags) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t.tag, modifier = Modifier.weight(1f))
                            TextButton(onClick = { vm.removeTag(shotId, t.tag) }) { Text("✕") }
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
