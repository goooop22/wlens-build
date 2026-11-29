package com.wannoous.wlens.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannoous.wlens.R
import com.wannoous.wlens.data.Shot

@Composable
fun TrashScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onRestore: (List<Shot>) -> Unit,
    onDeleteForever: (List<Shot>) -> Unit
) {
    val trash by vm.trash.collectAsState()
    val selected = remember { mutableStateListOf<Long>() }
    var confirm by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(stringResource(R.string.trash_title), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
            TextButton(onClick = onBack) { Text("‹ " + stringResource(R.string.done)) }
        }

        if (trash.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.trash_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(onClick = {
                    selected.clear(); selected.addAll(trash.map { it.id })
                }) { Text(stringResource(R.string.select_all)) }
                Spacer(Modifier.weight(1f))
                OutlinedButton(
                    onClick = { onRestore(trash.filter { selected.contains(it.id) }); selected.clear() },
                    enabled = selected.isNotEmpty()
                ) { Text(stringResource(R.string.restore)) }
                Button(
                    onClick = { confirm = true },
                    enabled = selected.isNotEmpty()
                ) { Text(stringResource(R.string.delete_forever)) }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(trash.size, key = { trash[it].id }) { i ->
                    val s = trash[i]
                    val isSel = selected.contains(s.id)
                    ShotThumb(
                        s,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.52f)
                            .clickable { if (isSel) selected.remove(s.id) else selected.add(s.id) },
                        label = if (isSel) "✓" else shortName(s.name)
                    )
                }
            }
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(stringResource(R.string.delete_forever)) },
            text = { Text(stringResource(R.string.confirm_delete_forever)) },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteForever(trash.filter { selected.contains(it.id) })
                    selected.clear()
                    confirm = false
                }) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}
