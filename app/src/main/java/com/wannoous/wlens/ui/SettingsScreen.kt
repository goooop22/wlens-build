package com.wannoous.wlens.ui

import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannoous.wlens.BuildConfig
import com.wannoous.wlens.R
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    vm: MainViewModel,
    onOpenTrash: () -> Unit,
    onCleanOld: (Long) -> Unit,
    onOpenDups: () -> Unit,
    onSetAppLock: (Boolean) -> Unit,
    onSetSectionMaster: (Boolean) -> Unit,
    onSetSectionLock: (String, Boolean) -> Unit
) {
    val collections by vm.collections.collectAsState()
    val appKeys by vm.appKeys.collectAsState()
    val catKeys by vm.catKeys.collectAsState()
    val dupCount by vm.duplicateCount.collectAsState()
    val prefs by vm.prefs.collectAsState()
    val scope = rememberCoroutineScope()
    var themeDialog by remember { mutableStateOf(false) }
    var schemeDialog by remember { mutableStateOf(false) }
    var langDialog by remember { mutableStateOf(false) }
    var scopeDialog by remember { mutableStateOf(false) }
    var cleanDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BigTitle(stringResource(R.string.settings_title))

        // ---- text recognition ----
        SectionLabel(stringResource(R.string.section_ocr))
        ToggleRow(
            stringResource(R.string.ocr_arabic), stringResource(R.string.ocr_arabic_sub),
            prefs.ocrArabic
        ) { v -> if (v || prefs.ocrEnglish) scope.launch { vm.settings.setOcrArabic(v) } }
        ToggleRow(
            stringResource(R.string.ocr_english), stringResource(R.string.ocr_english_sub),
            prefs.ocrEnglish
        ) { v -> if (v || prefs.ocrArabic) scope.launch { vm.settings.setOcrEnglish(v) } }
        ToggleRow(
            stringResource(R.string.auto_scan), stringResource(R.string.auto_scan_sub),
            prefs.autoScan
        ) { v -> scope.launch { vm.settings.setAutoScan(v) } }
        ClickRow(stringResource(R.string.rescan_now), stringResource(R.string.rescan_sub), null) { vm.rescanAll() }

        // ---- search scope ----
        SectionLabel(stringResource(R.string.section_scope))
        val scopeLabel = when (prefs.scope) {
            1 -> stringResource(R.string.scope_all_images)
            2 -> stringResource(R.string.scope_folder) + (if (prefs.scopeFolder.isNotEmpty()) ": " + prefs.scopeFolder.trim('/') else "")
            else -> stringResource(R.string.scope_screenshots)
        }
        ClickRow(scopeLabel, null, stringResource(R.string.change)) { scopeDialog = true }

        // ---- appearance ----
        SectionLabel(stringResource(R.string.section_appearance))
        val themeLabel = when (prefs.themeMode) {
            1 -> stringResource(R.string.theme_light)
            2 -> stringResource(R.string.theme_dark)
            else -> stringResource(R.string.theme_system)
        }
        ClickRow(stringResource(R.string.theme), themeLabel, stringResource(R.string.change)) { themeDialog = true }
        ClickRow(
            stringResource(R.string.dynamic_color), stringResource(R.string.dynamic_color_sub),
            stringResource(R.string.change)
        ) { schemeDialog = true }
        ToggleRow(stringResource(R.string.pure_black), null, prefs.pureBlack) { v ->
            scope.launch { vm.settings.setPureBlack(v) }
        }

        // ---- language ----
        SectionLabel(stringResource(R.string.section_language))
        val langLabel = when (prefs.uiLang) {
            "ar" -> stringResource(R.string.lang_arabic)
            "en" -> stringResource(R.string.lang_english)
            else -> stringResource(R.string.lang_system)
        }
        ClickRow(stringResource(R.string.language), langLabel, stringResource(R.string.change)) { langDialog = true }

        // ---- privacy ----
        SectionLabel(stringResource(R.string.section_privacy))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(18.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.on_device), fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(3.dp))
                Text(stringResource(R.string.on_device_sub), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // ---- locks ----
        SectionLabel(stringResource(R.string.section_lock))
        ToggleRow(stringResource(R.string.lock_whole), stringResource(R.string.lock_whole_sub), prefs.appLock) { v -> onSetAppLock(v) }
        ToggleRow(stringResource(R.string.lock_some), stringResource(R.string.lock_some_sub), prefs.sectionLockOn) { v -> onSetSectionMaster(v) }
        if (prefs.sectionLockOn) {
            SectionLabel(stringResource(R.string.locked_sections))
            for (k in catKeys + appKeys + Sec.FAV) {
                ToggleRow(sectionName(k, collections), null, k in prefs.lockedSections) { v -> onSetSectionLock(k, v) }
            }
        }

        // ---- manage ----
        SectionLabel(stringResource(R.string.section_manage))
        ClickRow(stringResource(R.string.dups_title) + (if (dupCount > 0) " (" + fmtNum(dupCount) + ")" else ""), stringResource(R.string.dups_row_sub), null) { onOpenDups() }
        ClickRow(stringResource(R.string.trash), stringResource(R.string.trash_sub), null) { onOpenTrash() }
        ClickRow(stringResource(R.string.clean_old), stringResource(R.string.clean_old_sub), null) { cleanDialog = true }

        // ---- about ----
        SectionLabel(stringResource(R.string.section_about))
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 60.dp, vertical = 10.dp),
            color = Color.Black,
            shape = RoundedCornerShape(16.dp)
        ) {
            Image(
                painter = painterResource(R.drawable.wlens_wordmark),
                contentDescription = null,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp)
            )
        }
        ClickRow(stringResource(R.string.version), BuildConfig.VERSION_NAME, null) { }

        SectionLabel(stringResource(R.string.developer))
        Box(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            DeveloperSection()
        }
        Spacer(Modifier.height(32.dp))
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

    if (scopeDialog) {
        ScopeDialog(vm) { scopeDialog = false }
    }

    if (cleanDialog) {
        AlertDialog(
            onDismissRequest = { cleanDialog = false },
            title = { Text(stringResource(R.string.clean_old)) },
            text = {
                Column {
                    listOf(
                        90L * 24 * 3600 * 1000 to stringResource(R.string.older_than_3),
                        180L * 24 * 3600 * 1000 to stringResource(R.string.older_than_6),
                        365L * 24 * 3600 * 1000 to stringResource(R.string.older_than_12)
                    ).forEach { (age, label) ->
                        TextButton(onClick = { cleanDialog = false; onCleanOld(age) }) { Text(label, fontSize = 16.sp) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { cleanDialog = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}
