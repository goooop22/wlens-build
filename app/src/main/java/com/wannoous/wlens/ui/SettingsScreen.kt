package com.wannoous.wlens.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannoous.wlens.BuildConfig
import com.wannoous.wlens.R
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    vm: MainViewModel,
    lastBackupName: String?,
    onOpenAppearance: () -> Unit,
    onOpenUpdates: () -> Unit = {},
    onOpenDeveloper: () -> Unit = {},
    onCleanOld: (Long) -> Unit,
    onOpenDups: () -> Unit,
    onSetAppLock: (Boolean) -> Unit,
    onSetSectionMaster: (Boolean) -> Unit,
    onSetSectionLock: (String, Boolean) -> Unit,
    onBackupNow: () -> Unit,
    onRestorePick: () -> Unit
) {
    val collections by vm.collections.collectAsState()
    val appKeys by vm.appKeys.collectAsState()
    val catKeys by vm.catKeys.collectAsState()
    val dupCount by vm.duplicateCount.collectAsState()
    val prefs by vm.prefs.collectAsState()
    val scope = rememberCoroutineScope()
    var langDialog by remember { mutableStateOf(false) }
    var rescanConfirm by remember { mutableStateOf(false) }
    var scanFolderSheet by remember { mutableStateOf(false) }
    var cleanDialog by remember { mutableStateOf(false) }
    var lockPicker by remember { mutableStateOf(false) }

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
        // The notification needs the runtime permission on Android 13+: ask when the toggle is switched on; if refused, keep it off and explain.
        val notifCtx = LocalContext.current
        fun notifAllowed() = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(notifCtx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        var notifGranted by remember { mutableStateOf(notifAllowed()) }
        var notifDenied by remember { mutableStateOf(false) }
        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
            val ob = LifecycleEventObserver { _, ev -> if (ev == Lifecycle.Event.ON_RESUME) notifGranted = notifAllowed() }
            lifecycleOwner.lifecycle.addObserver(ob)
            onDispose { lifecycleOwner.lifecycle.removeObserver(ob) }
        }
        val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            notifGranted = ok
            if (ok) scope.launch { vm.settings.setIndexNotif(true) } else { scope.launch { vm.settings.setIndexNotif(false) }; notifDenied = true }
        }
        ToggleRow(
            stringResource(R.string.index_notif), stringResource(R.string.index_notif_sub),
            prefs.indexNotif && notifGranted
        ) { v ->
            if (!v) scope.launch { vm.settings.setIndexNotif(false) }
            else if (notifAllowed()) { notifGranted = true; scope.launch { vm.settings.setIndexNotif(true) } }
            else notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (notifDenied) {
            AlertDialog(
                onDismissRequest = { notifDenied = false },
                title = { Text(stringResource(R.string.notif_denied_title)) },
                text = { Text(stringResource(R.string.notif_denied_body)) },
                confirmButton = {
                    TextButton(onClick = {
                        notifDenied = false
                        try { notifCtx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, notifCtx.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        catch (e: Exception) { notifCtx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + notifCtx.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }) { Text(stringResource(R.string.notif_open_settings)) }
                },
                dismissButton = { TextButton(onClick = { notifDenied = false }) { Text(stringResource(R.string.ok_btn)) } }
            )
        }
        ClickRow(stringResource(R.string.rescan_now), stringResource(R.string.rescan_sub), null) { rescanConfirm = true }

        // ---- search scope ----
        SectionLabel(stringResource(R.string.section_scope))
        val ctxScope = LocalContext.current
        val scopeTitle = when (prefs.scope) {
            1 -> stringResource(R.string.scope_all_images)
            2 -> stringResource(R.string.scope_folders_title)
            else -> stringResource(R.string.scope_screenshots)
        }
        val scopeNames = if (prefs.scope == 2) prefs.scopeFolders.map { scanFolderLabel(it, ctxScope) }.sorted() else emptyList()
        val shownNames = if (scopeNames.size > 4) scopeNames.take(4) else scopeNames
        val moreCount = scopeNames.size - shownNames.size
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(18.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(scopeTitle, fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                    if (scopeNames.isNotEmpty()) {
                        Spacer(Modifier.height(3.dp))
                        Text(pluralStringResource(R.plurals.scope_folders_count, scopeNames.size, scopeNames.size), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                OutlinedButton(onClick = { scanFolderSheet = true }) { Text(stringResource(R.string.change)) }
            }
            if (scopeNames.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (n in shownNames) {
                        Text(n, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f).compositeOver(MaterialTheme.colorScheme.surfaceVariant), RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 7.dp))
                    }
                    if (moreCount > 0) {
                        Text(stringResource(R.string.scope_more, moreCount), fontSize = 14.sp, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f).compositeOver(MaterialTheme.colorScheme.surfaceVariant), RoundedCornerShape(50)).padding(horizontal = 14.dp, vertical = 7.dp))
                    }
                }
            }
        }

        // ---- folder lists on demand: "show all" / a short top-5 list, expanded under the card ----
        if (prefs.scope == 2 && prefs.scopeFolders.isNotEmpty()) {
            var folderListMode by remember { mutableStateOf(0) }   // 0 hidden, 1 all, 2 short
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                OutlinedButton(onClick = { folderListMode = if (folderListMode == 1) 0 else 1 }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.scope_show_all), maxLines = 1, softWrap = false)
                }
                OutlinedButton(onClick = { folderListMode = if (folderListMode == 2) 0 else 2 }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.scope_show_short), maxLines = 1, softWrap = false)
                }
            }
            if (folderListMode != 0) {
                val folderTotals by vm.scanFolderList.collectAsState()
                val folderStats by vm.scanFolderStats.collectAsState()
                LaunchedEffect(folderListMode) { vm.loadScanFolders() }
                val keys = prefs.scopeFolders.toList()
                val labels = keys.map { scanFolderLabel(it, ctxScope) }
                val counted = keys.mapIndexed { i, k ->
                    Triple(k, labels[i], folderTotals.firstOrNull { it.first == k }?.second ?: folderStats[k]?.let { it.first + it.second } ?: 0)
                }.sortedByDescending { it.third }
                val listRows = if (folderListMode == 2) counted.take(5) else counted
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(18.dp)).padding(horizontal = 18.dp, vertical = 8.dp)) {
                    for ((k, label, total) in listRows) {
                        val name = if (labels.count { it == label } > 1) {
                            val parts = k.trim('/').split('/')
                            if (parts.size >= 2) parts.takeLast(2).joinToString("/") else label
                        } else label
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                            Text(name, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                            Text(fmtNum(total), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // ---- appearance: a single card (title only) that opens its own screen ----
        ClickRow(stringResource(R.string.section_appearance), null, null) { onOpenAppearance() }

        // ---- updates ----
        val updState by com.wannoous.wlens.update.Updater.state.collectAsState()
        val hasNew = updState is com.wannoous.wlens.update.Updater.State.Available || updState is com.wannoous.wlens.update.Updater.State.Ready
        ClickRow(stringResource(R.string.upd_title), if (hasNew) stringResource(R.string.upd_new_badge) else null, null) { onOpenUpdates() }

        // ---- language ----
        SectionLabel(stringResource(R.string.section_language))
        val langLabel = when (prefs.uiLang) {
            "ar" -> stringResource(R.string.lang_arabic)
            "en" -> stringResource(R.string.lang_english)
            else -> stringResource(R.string.lang_system)
        }
        ClickRow(stringResource(R.string.language), langLabel, stringResource(R.string.change)) { langDialog = true }

        // ---- locks ----
        SectionLabel(stringResource(R.string.section_lock))
        ToggleRow(stringResource(R.string.lock_whole), stringResource(R.string.lock_whole_sub), prefs.appLock) { v -> onSetAppLock(v) }
        ToggleRow(stringResource(R.string.lock_some), stringResource(R.string.lock_some_sub), prefs.sectionLockOn) { v -> onSetSectionMaster(v) }
        if (prefs.sectionLockOn) {
            val lockableKeys = catKeys + appKeys + Sec.FAV
            val lockedKeys = lockableKeys.filter { it in prefs.lockedSections }
            if (lockedKeys.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    for (k in lockedKeys) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(18.dp))
                                .padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
                        ) {
                            Text(sectionName(k, collections), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                            IconButton(onClick = { onSetSectionLock(k, false) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Filled.Close, stringResource(R.string.unlock), tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
            ClickRow(stringResource(R.string.add), stringResource(R.string.lock_add_sub), null) { lockPicker = true }
        }

        // ---- manage ----
        SectionLabel(stringResource(R.string.section_manage))
        ClickRow(stringResource(R.string.dups_title) + (if (dupCount > 0) " (" + fmtNum(dupCount) + ")" else ""), stringResource(R.string.dups_row_sub), null) { onOpenDups() }
        ClickRow(stringResource(R.string.clean_old), stringResource(R.string.clean_old_sub), null) { cleanDialog = true }


        // ---- backup (bk_set mock) ----
        SectionLabel(stringResource(R.string.section_backup))
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.backup_card_title),
                    fontSize = 20.sp, fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                )
                Text(
                    stringResource(R.string.backup_card_sub),
                    fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = onBackupNow, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.backup_save_btn))
                }
                OutlinedButton(onClick = onRestorePick, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Filled.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.backup_restore_btn))
                }
                Text(
                    if (lastBackupName == null) stringResource(R.string.last_backup_none) else stringResource(R.string.last_backup_fmt, lastBackupName),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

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

        ClickRow(stringResource(R.string.developer), null, null) { onOpenDeveloper() }
        Spacer(Modifier.height(32.dp))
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

    if (rescanConfirm) {
        AlertDialog(
            onDismissRequest = { rescanConfirm = false },
            title = { Text(stringResource(R.string.rescan_confirm_title)) },
            text = { Text(stringResource(R.string.rescan_confirm_msg)) },
            confirmButton = {
                TextButton(onClick = { rescanConfirm = false; vm.rescanAll() }) { Text(stringResource(R.string.confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { rescanConfirm = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (scanFolderSheet) {
        ScanFolderSheet(vm) { scanFolderSheet = false }
    }

    if (lockPicker) {
        ModalBottomSheet(onDismissRequest = { lockPicker = false }, containerColor = MaterialTheme.colorScheme.surfaceVariant) {
            var q by remember { mutableStateOf("") }
            val lockableKeys = catKeys + appKeys + Sec.FAV
            val avail = lockableKeys.filter {
                it !in prefs.lockedSections &&
                    (q.isBlank() || sectionName(it, collections).contains(q.trim(), ignoreCase = true) || it.contains(q.trim(), ignoreCase = true))
            }
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
                Text(stringResource(R.string.lock_some), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it },
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.lock_pick_hint)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                if (avail.isEmpty()) {
                    Text(stringResource(if (q.isBlank()) R.string.lock_all_locked else R.string.no_results), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
                } else {
                    Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                        for (k in avail) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().clickable { onSetSectionLock(k, true) }.padding(horizontal = 4.dp, vertical = 14.dp)
                            ) {
                                Text(sectionName(k, collections), fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                                Icon(Icons.Filled.Add, stringResource(R.string.lock_some), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                }
            }
        }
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

private fun listSep() = if (java.util.Locale.getDefault().language == "ar") "، " else ", "

private fun scanFolderDisplay(path: String) = path.trimEnd('/').substringAfterLast('/').ifEmpty { path }

private fun scanFolderLabel(path: String, ctx: android.content.Context): String {
    val k = folderKey(path)
    val kl = k.lowercase()
    return if (kl == "camera" || kl == "download" || kl == "downloads") folderName0(kl, ctx) else folderName0(k, ctx)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScanFolderSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    val folders by vm.scanFolderList.collectAsState()
    val stats by vm.scanFolderStats.collectAsState()
    val prefs by vm.prefs.collectAsState()
    var picked by remember { mutableStateOf<Set<String>?>(null) }
    var q by remember { mutableStateOf("") }
    var reindexKey by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { vm.loadScanFolders() }
    // initialize once the device folders arrive: current choice, all folders for "all photos", Screenshots folder(s) for the default scope
    LaunchedEffect(folders) {
        if (picked == null && folders.isNotEmpty()) {
            picked = when (prefs.scope) {
                2 -> prefs.scopeFolders
                1 -> folders.map { it.first }.toSet()
                else -> vm.defaultScanFolders()
            }
        }
    }
    val cur = picked ?: emptySet()
    reindexKey?.let { rk ->
        val n = folders.firstOrNull { it.first == rk }?.second ?: 0
        AlertDialog(
            onDismissRequest = { reindexKey = null },
            title = { Text(stringResource(R.string.reindex_folder_title, scanFolderDisplay(rk))) },
            text = { Text(pluralStringResource(R.plurals.reindex_folder_msg, n, fmtNum(n))) },
            confirmButton = { TextButton(onClick = { vm.reindexFolder(rk); reindexKey = null }) { Text(stringResource(R.string.reindex_folder_confirm)) } },
            dismissButton = { TextButton(onClick = { reindexKey = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
    val defaults = vm.defaultScanFolders()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceVariant
    ) {
        // fixed height from the first frame: the folder list loads after the sheet opens, and a sheet whose content grows later keeps its old anchor (Done ended up below the screen in CI)
        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.88f).padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text(stringResource(R.string.scan_folders_title), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(4.dp))
            // while searching the keyboard shrinks the sheet: the fixed rows must not eat the results' space
            val searching = q.isNotBlank()
            if (!searching) {
                Text(stringResource(R.string.scan_folders_sub), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
            }
            OutlinedTextField(
                value = q,
                onValueChange = { q = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.scan_folders_search)) },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            val allKeys = folders.map { it.first }.toSet()
            val allTicked = allKeys.isNotEmpty() && cur.containsAll(allKeys)
            if (!searching) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                        .clickable { picked = if (allTicked) emptySet() else allKeys }
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.scan_folders_select_all), fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                        Text(stringResource(R.string.scan_folders_select_all_sub, fmtNum(allKeys.size)), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Checkbox(checked = allTicked, onCheckedChange = { picked = if (allTicked) emptySet() else allKeys })
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                        .clickable { picked = defaults }
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.scan_folders_all), fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)
                        Text(stringResource(R.string.scan_folders_reset), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Checkbox(checked = defaults.isNotEmpty() && cur == defaults, onCheckedChange = { picked = defaults })
                }
            }
            val shown = folders.filter { q.isBlank() || scanFolderDisplay(it.first).contains(q.trim(), ignoreCase = true) }
            if (shown.isEmpty()) {
                Text(stringResource(R.string.no_results), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
            } else {
                Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    for ((key, total) in shown) {
                        val st = stats[key]
                        val done = st != null && st.first > 0 && st.second == 0
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                                .clickable { picked = if (key in cur) cur - key else cur + key }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(scanFolderDisplay(key), fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                                if (done) Text(stringResource(R.string.indexed_done), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                            }
                            Text(fmtNum(total), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(8.dp))
                            if (key in cur && (st?.first ?: 0) > 0) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(32.dp).clip(CircleShape)
                                        .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), CircleShape)
                                        .clickable { reindexKey = key }
                                ) { Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.reindex_folder), tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) }
                                Spacer(Modifier.width(8.dp))
                            }
                            Checkbox(checked = key in cur, onCheckedChange = { picked = if (key in cur) cur - key else cur + key })
                        }
                    }
                }
            }
            Button(
                onClick = { vm.applyScanFolders(cur); onDismiss() },
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                shape = RoundedCornerShape(24.dp)
            ) { Text(stringResource(R.string.done)) }
        }
    }
}
