package com.wannoous.wlens.ui

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannoous.wlens.R
import kotlinx.coroutines.launch

/** Appearance screen: one rounded card with theme, colour scheme and pure black, rows divided by thin lines. */
@Composable
fun AppearanceScreen(vm: MainViewModel, onBack: () -> Unit) {
    val prefs by vm.prefs.collectAsState()
    val scope = rememberCoroutineScope()
    var themeDialog by remember { mutableStateOf(false) }
    var langDialog by remember { mutableStateOf(false) }
    var schemeDialog by remember { mutableStateOf(false) }
    val themeLabel = when (prefs.themeMode) {
        1 -> stringResource(R.string.theme_light)
        2 -> stringResource(R.string.theme_dark)
        else -> stringResource(R.string.theme_system)
    }
    val langLabel = when (prefs.uiLang) {
        "ar" -> stringResource(R.string.lang_arabic)
        "en" -> stringResource(R.string.lang_english)
        else -> stringResource(R.string.lang_system)
    }
    val schemeLabel = if (prefs.scheme < 0) stringResource(R.string.color_auto) else stringResource(R.string.color_custom)

    Column(modifier = Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.done), tint = MaterialTheme.colorScheme.onBackground)
            }
            Text(stringResource(R.string.look_title), fontSize = 22.sp, color = MaterialTheme.colorScheme.onBackground)
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(24.dp))
        ) {
            AppearanceRow(stringResource(R.string.language), langLabel) { langDialog = true }
            HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            AppearanceRow(stringResource(R.string.theme), themeLabel) { themeDialog = true }
            HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            AppearanceRow(stringResource(R.string.dynamic_color), schemeLabel) { schemeDialog = true }
            HorizontalDivider(modifier = Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { scope.launch { vm.settings.setPureBlack(!prefs.pureBlack) } }
                    .padding(horizontal = 20.dp, vertical = 16.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.pure_black), fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                    Spacer(Modifier.height(3.dp))
                    Text(stringResource(R.string.pure_black_sub), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = prefs.pureBlack, onCheckedChange = { v -> scope.launch { vm.settings.setPureBlack(v) } })
            }
        }
    }

    if (langDialog) {
        AlertDialog(
            onDismissRequest = { langDialog = false },
            title = { Text(stringResource(R.string.language)) },
            text = {
                Column {
                    listOf(
                        "" to stringResource(R.string.lang_system),
                        "ar" to stringResource(R.string.lang_arabic),
                        "en" to stringResource(R.string.lang_english)
                    ).forEach { (v, label) ->
                        TextButton(onClick = { scope.launch { vm.settings.setUiLang(v) }; langDialog = false }) {
                            Text(label, fontSize = 16.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { langDialog = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    if (themeDialog) {
        AlertDialog(
            onDismissRequest = { themeDialog = false },
            title = { Text(stringResource(R.string.theme)) },
            text = {
                Column {
                    listOf(
                        0 to stringResource(R.string.theme_system),
                        1 to stringResource(R.string.theme_light),
                        2 to stringResource(R.string.theme_dark)
                    ).forEach { (v, label) ->
                        TextButton(onClick = { scope.launch { vm.settings.setThemeMode(v) }; themeDialog = false }) {
                            Text(label, fontSize = 16.sp)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { themeDialog = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    if (schemeDialog) {
        AlertDialog(
            onDismissRequest = { schemeDialog = false },
            title = { Text(stringResource(R.string.dynamic_color)) },
            text = {
                Column {
                    for (r in 0..3) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                            for (c in 0..3) {
                                val i = r * 4 + c
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .padding(8.dp)
                                        .size(52.dp)
                                        .background(WColors.seeds[i], CircleShape)
                                        .clickable { scope.launch { vm.settings.setScheme(i) }; schemeDialog = false }
                                ) {
                                    if (prefs.scheme == i) Text("✓", fontSize = 22.sp, color = androidx.compose.ui.graphics.Color(0xFF1B1B21))
                                }
                            }
                        }
                    }
                    if (Build.VERSION.SDK_INT >= 31) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable { scope.launch { vm.settings.setScheme(-1) }; schemeDialog = false }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .padding(8.dp)
                                    .size(52.dp)
                                    .background(WColors.fallbackAccent, CircleShape)
                            ) {
                                if (prefs.scheme < 0) Text("✓", fontSize = 22.sp, color = androidx.compose.ui.graphics.Color.White)
                            }
                            Text(stringResource(R.string.dynamic_color_sub), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { schemeDialog = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

}

@Composable
private fun AppearanceRow(title: String, value: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Text(title, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
        Spacer(Modifier.height(3.dp))
        Text(value, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
