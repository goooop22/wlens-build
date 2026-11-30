package com.wannoous.wlens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.wannoous.wlens.R
import com.wannoous.wlens.data.Shot
import java.text.SimpleDateFormat
import java.util.Date
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.Column
import java.util.Locale

enum class Tab { HOME, SEARCH, GROUPS, SETTINGS }

fun fmtNum(n: Number): String = String.format(Locale.US, "%,d", n.toLong())

fun fmtDate(ts: Long): String = SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(Date(ts))

fun dayLabel(ts: Long, today: String, yesterday: String): String {
    val now = System.currentTimeMillis()
    val day = 24L * 3600 * 1000
    val calNow = java.util.Calendar.getInstance()
    val calT = java.util.Calendar.getInstance().apply { timeInMillis = ts }
    return when {
        calNow.get(java.util.Calendar.YEAR) == calT.get(java.util.Calendar.YEAR) &&
            calNow.get(java.util.Calendar.DAY_OF_YEAR) == calT.get(java.util.Calendar.DAY_OF_YEAR) -> today
        run {
            calNow.add(java.util.Calendar.DAY_OF_YEAR, -1)
            calNow.get(java.util.Calendar.YEAR) == calT.get(java.util.Calendar.YEAR) &&
                calNow.get(java.util.Calendar.DAY_OF_YEAR) == calT.get(java.util.Calendar.DAY_OF_YEAR)
        } -> yesterday
        else -> fmtDate(ts)
    }
}

@Composable
fun WBottomBar(current: Tab, onSelect: (Tab) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.background) {
        NavigationBarItem(
            selected = current == Tab.HOME, onClick = { onSelect(Tab.HOME) },
            icon = { Icon(Icons.Filled.Home, null) },
            label = { Text(stringResource(R.string.nav_home)) }
        )
        NavigationBarItem(
            selected = current == Tab.SEARCH, onClick = { onSelect(Tab.SEARCH) },
            icon = { Icon(Icons.Filled.Search, null) },
            label = { Text(stringResource(R.string.nav_search)) }
        )
        NavigationBarItem(
            selected = current == Tab.GROUPS, onClick = { onSelect(Tab.GROUPS) },
            icon = { Icon(Icons.Filled.GridView, null) },
            label = { Text(stringResource(R.string.nav_groups)) }
        )
        NavigationBarItem(
            selected = current == Tab.SETTINGS, onClick = { onSelect(Tab.SETTINGS) },
            icon = { Icon(Icons.Filled.Settings, null) },
            label = { Text(stringResource(R.string.nav_settings)) }
        )
    }
}

@Composable
fun BigTitle(title: String, subtitle: String? = null) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp)) {
        Text(title, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        if (subtitle != null) {
            Spacer(Modifier.height(2.dp))
            Text(subtitle, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text,
        fontSize = 15.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 8.dp)
    )
}

@Composable
fun ShotThumb(shot: Shot, modifier: Modifier = Modifier, label: String? = null) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surface)
    ) {
        AsyncImage(
            model = shot.uri,
            contentDescription = shot.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        if (shot.starred) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .size(28.dp)
                    .background(androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f), androidx.compose.foundation.shape.CircleShape)
            ) {
                Icon(Icons.Filled.Star, null, tint = androidx.compose.ui.graphics.Color(0xFFFFC94D), modifier = Modifier.size(17.dp))
            }
        }
        if (label != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background.copy(alpha = 0.35f))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(label, color = MaterialTheme.colorScheme.onBackground, fontSize = 14.sp, maxLines = 1)
            }
        }
    }
}

@Composable
fun ToggleRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(18.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
            if (subtitle != null) {
                Spacer(Modifier.height(3.dp))
                Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun ClickRow(title: String, subtitle: String?, action: String?, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
            if (subtitle != null) {
                Spacer(Modifier.height(3.dp))
                Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (action != null) {
            TextButton(onClick = onClick) { Text(action) }
        }
    }
}

@Composable
fun ScopeDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.section_scope)) },
        text = {
            Column {
                listOf(
                    0 to stringResource(R.string.scope_screenshots),
                    1 to stringResource(R.string.scope_all_images),
                    2 to stringResource(R.string.scope_folder)
                ).forEach { (v, label) ->
                    TextButton(onClick = {
                        scope.launch { vm.settings.setScope(v, if (v == 2) "DCIM/Screenshots/" else "") }
                        onDismiss()
                        if (v != 2) vm.scanNow()
                    }) { Text(label, fontSize = 16.sp, maxLines = 1, softWrap = false) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}
