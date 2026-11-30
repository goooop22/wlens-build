package com.wannoous.wlens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(vm: MainViewModel, onOpenShot: (Long) -> Unit) {
    val query by vm.query.collectAsState()
    val results by vm.results.collectAsState()
    val filterLang by vm.filterLang.collectAsState()
    val filterWeek by vm.filterWeek.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        BigTitle(stringResource(R.string.search_title))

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

        if (query.isNotBlank() && results.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.no_results), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(results.size, key = { results[it].shot.id }) { i ->
                    val r = results[i]
                    Card(
                        onClick = { onOpenShot(r.shot.id) },
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier.fillMaxWidth()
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
        }
    }
}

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
