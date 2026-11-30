package com.wannoous.wlens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannoous.wlens.R

/** Edit a custom group: name, auto-filing keyword chips, any/all match, on/off, backfill shortcut. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GroupEditScreen(vm: MainViewModel, groupKey: String, onBack: () -> Unit) {
    val collections by vm.collections.collectAsState()
    val col = collections.firstOrNull { it.key == groupKey && it.custom }
    if (col == null) return  // still loading, or the group was removed; system back still closes

    var name by remember(groupKey) { mutableStateOf(col.nameAr) }
    val words = remember(groupKey) {
        mutableStateListOf<String>().apply {
            addAll(col.keywords.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() })
        }
    }
    var matchAll by remember(groupKey) { mutableStateOf(col.matchAll) }
    var rulesOn by remember(groupKey) { mutableStateOf(col.rulesOn) }
    var newWord by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    // live count of existing shots the current (unsaved) words would file
    var refresh by remember { mutableStateOf(0) }
    val edited = col.copy(nameAr = name, keywords = words.joinToString("\n"), matchAll = matchAll, rulesOn = rulesOn)
    val matchCount by produceState(initialValue = -1, words.toList(), matchAll, refresh) {
        value = if (words.isEmpty()) 0 else vm.countRuleMatches(edited)
    }

    fun addWord() {
        val w = newWord.trim()
        if (w.isNotEmpty() && w !in words) words.add(w)
        newWord = ""
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(stringResource(R.string.edit_group), fontSize = 24.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f).padding(start = 8.dp))
            Button(onClick = {
                if (name.isNotBlank()) {
                    vm.updateCollection(groupKey, name.trim(), words.joinToString("\n"), matchAll, rulesOn)
                    onBack()
                }
            }) { Text(stringResource(R.string.save)) }
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(R.string.group_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)
        )

        SectionLabel(stringResource(R.string.rule_keywords_title))
        Text(
            stringResource(R.string.rule_keywords_sub),
            fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp)
        )
        Spacer(Modifier.height(10.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (w in words) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(18.dp))
                        .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                ) {
                    Text(w, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                    IconButton(onClick = { words.remove(w) }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.Close, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(18.dp))
                    .clickable { focusRequester.requestFocus() }
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Filled.Add, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.add_keyword_chip), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            OutlinedTextField(
                value = newWord,
                onValueChange = { newWord = it },
                placeholder = { Text(stringResource(R.string.new_keyword_hint), maxLines = 1, softWrap = false) },
                singleLine = true,
                modifier = Modifier.weight(1f).focusRequester(focusRequester)
            )
            Spacer(Modifier.width(8.dp))
            Button(onClick = { addWord() }, enabled = newWord.isNotBlank()) { Text(stringResource(R.string.add)) }
        }

        SectionLabel(stringResource(R.string.match_condition))
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !matchAll, onClick = { matchAll = false }, label = { Text(stringResource(R.string.match_any)) }, modifier = Modifier.weight(1f))
            FilterChip(selected = matchAll, onClick = { matchAll = true }, label = { Text(stringResource(R.string.match_all)) }, modifier = Modifier.weight(1f))
        }

        Spacer(Modifier.height(12.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(20.dp))
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.rule_new_shots), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(stringResource(R.string.rule_new_shots_sub), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = rulesOn, onCheckedChange = { rulesOn = it })
        }

        if (words.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(20.dp))
                    .clickable(enabled = matchCount > 0) { vm.backfillRule(edited) { refresh++ } }
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Text(
                    if (matchCount > 0) stringResource(R.string.rule_existing, matchCount) + "\n" + stringResource(R.string.rule_existing_sub)
                    else stringResource(R.string.rule_none_match),
                    fontSize = 14.sp,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}
