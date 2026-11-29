package com.wannoous.wlens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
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
    onOpenCollection: (String) -> Unit,
    onOpenSpecial: (String) -> Unit   // "dups" or "phones"
) {
    val collections by vm.collections.collectAsState()
    val counts by vm.categoryCounts.collectAsState()
    val dupCount by vm.duplicateCount.collectAsState()
    val phoneCount by vm.phoneCount.collectAsState()
    var newGroup by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BigTitle(stringResource(R.string.groups_title), stringResource(R.string.groups_auto))

        val cols = collections
        val rows = (cols.size + 1 + 1) / 2
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            var i = 0
            val all = cols + null // last cell = new group
            while (i < all.size) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (j in 0..1) {
                        val idx = i + j
                        if (idx < all.size) {
                            val c = all[idx]
                            if (c != null) {
                                GroupCard(
                                    name = if (c.custom) c.nameAr else collectionLabel(c.key),
                                    count = counts[c.key] ?: 0,
                                    modifier = Modifier.weight(1f)
                                ) { onOpenCollection(c.key) }
                            } else {
                                GroupCard(
                                    name = stringResource(R.string.new_group),
                                    count = 0,
                                    modifier = Modifier.weight(1f)
                                ) { newGroup = true }
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
                i += 2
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

/** Simple list of shots for a collection or a smart suggestion. */
@Composable
fun ShotListScreen(title: String, shots: List<com.wannoous.wlens.data.Shot>, onOpenShot: (Long) -> Unit, onBack: () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(title, fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
            TextButton(onClick = onBack) { Text("‹ " + stringResource(R.string.done)) }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            items(shots.size, key = { shots[it].id }) { i ->
                ShotThumb(
                    shots[i],
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(0.52f)
                        .clickable { onOpenShot(shots[i].id) },
                    label = shortName(shots[i].name)
                )
            }
        }
    }
}
