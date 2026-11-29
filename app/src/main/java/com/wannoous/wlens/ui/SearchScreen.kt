package com.wannoous.wlens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(vm: MainViewModel, onOpenShot: (Long) -> Unit) {
    val query by vm.query.collectAsState()
    val results by vm.results.collectAsState()
    val filterLang by vm.filterLang.collectAsState()
    val filterWeek by vm.filterWeek.collectAsState()

    Column(modifier = Modifier.fillMaxSize()) {
        BigTitle(stringResource(R.string.search_title))

        OutlinedTextField(
            value = query,
            onValueChange = { vm.query.value = it },
            placeholder = { Text(stringResource(R.string.search_field_hint)) },
            trailingIcon = { Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.primary) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { }),
            shape = RoundedCornerShape(28.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        )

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
