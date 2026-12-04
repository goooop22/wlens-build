package com.wannoous.wlens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.lifecycleScope
import com.wannoous.wlens.data.AppDb
import com.wannoous.wlens.data.Backup
import com.wannoous.wlens.data.Shot
import com.wannoous.wlens.ui.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private sealed class Overlay {
    object None : Overlay()
    data class Detail(val id: Long, val ids: List<Long> = emptyList(), val from: Overlay? = null) : Overlay()
    data class ShotList(val title: String, val key: String) : Overlay()
    object Appearance : Overlay()
    object Updates : Overlay()
    object Backup : Overlay()
    object BackupHome : Overlay()
    object CleanHome : Overlay()
    object LockHome : Overlay()
    object ReadHome : Overlay()
    object Search : Overlay()
    data class GroupEdit(val key: String) : Overlay()
    object Reorder : Overlay()
    object Dups : Overlay()
    object Developer : Overlay()
}

class MainActivity : AppCompatActivity() {
    private val overlayState = mutableStateOf<Overlay>(Overlay.None)
    private val backupUiState = mutableStateOf<BackupUi?>(null)
    private var backupJob: Job? = null
    private val lastBackupState = mutableStateOf<String?>(null)


    private var pendingDeleteIds: List<Long> = emptyList()
    private var pendingDeleteUris: List<Uri> = emptyList()
    private var allFilesAskReturn = false
    private val showAllFilesAsk = mutableStateOf(false)
    private lateinit var vm: MainViewModel

    // debug builds only: wlens://search?q=... opens the search tab with a preset query
    var pendingSearchQuery: String? = null
    var pendingSearchFolder: String? = null
    // debug builds only: wlens://go?to=groups|settings|reorder|dups|section|detail&key=..&name=..
    var pendingNav: android.net.Uri? = null

    private val deleteLauncher: ActivityResultLauncher<IntentSenderRequest> =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
            if (res.resultCode == RESULT_OK) vm.removeRows(pendingDeleteIds)
        }

    private val restoreLauncher: ActivityResultLauncher<Array<String>> =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) restoreBackup(uri)
        }

    private fun backupNow() {
        if (backupJob?.isActive == true) return
        backupUiState.value = BackupUi.Saving(0, 0)
        overlayState.value = Overlay.Backup
        backupJob = lifecycleScope.launch {
            try {
                val engineVer = getSharedPreferences("wlens_ocr", MODE_PRIVATE).getString("engineVer", "") ?: ""
                val res = Backup.run(this@MainActivity, AppDb.get(this@MainActivity), vm.prefs.value, engineVer) { d, t ->
                    backupUiState.value = BackupUi.Saving(d, t)
                }
                getSharedPreferences("wlens_ocr", MODE_PRIVATE).edit().putString("lastBackupName", res.name).apply()
                lastBackupState.value = res.name
                backupUiState.value = BackupUi.Saved(res)
            } catch (e: CancellationException) {
                overlayState.value = Overlay.None
                backupUiState.value = null
                throw e
            } catch (e: Exception) {
                overlayState.value = Overlay.None
                backupUiState.value = null
                Toast.makeText(this@MainActivity, R.string.backup_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun restoreBackup(uri: Uri) {
        if (backupJob?.isActive == true) return
        backupUiState.value = BackupUi.Restoring(0, 0)
        overlayState.value = Overlay.Backup
        backupJob = lifecycleScope.launch {
            try {
                val res = Backup.restore(this@MainActivity, AppDb.get(this@MainActivity), vm.settings, uri) { d, t ->
                    backupUiState.value = BackupUi.Restoring(d, t)
                }
                backupUiState.value = BackupUi.Restored(res)
            } catch (e: CancellationException) {
                overlayState.value = Overlay.None
                backupUiState.value = null
                throw e
            } catch (e: Exception) {
                overlayState.value = Overlay.None
                backupUiState.value = null
                Toast.makeText(this@MainActivity, R.string.restore_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun shareBackupFile(res: Backup.SaveResult) {
        try {
            val i = Intent(Intent.ACTION_SEND).apply {
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_STREAM, res.uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(i, null))
        } catch (e: Exception) { }
    }

    /** Detail delete: immediate, with Undo. With all-files access the file is only deleted when the snackbar expires. Without it the system dialog is the confirmation, so no undo. */
    private fun deleteFromDetail(shot: Shot) {
        vm.deleteCommit = { deleteForever(listOf(it)) }
        if (android.os.Environment.isExternalStorageManager()) vm.softDelete(shot) else deleteForever(listOf(shot))
    }

    private fun deleteForever(shots: List<Shot>) {
        if (shots.isEmpty()) return
        if (android.os.Environment.isExternalStorageManager()) {
            // all-files access granted from the system page: delete directly, no per-request system dialog
            val done = shots.filter {
                try { contentResolver.delete(Uri.parse(it.uri), null, null) > 0 }
                catch (e: Exception) { false }
            }.map { it.id }
            if (done.isNotEmpty()) vm.removeRows(done)
            val failed = shots.map { it.id }.filter { it !in done }
            if (failed.isNotEmpty()) vm.untrash(failed)
            if (done.size < shots.size) Toast.makeText(this, R.string.delete_some_failed, Toast.LENGTH_LONG).show()
            return
        }
        pendingDeleteIds = shots.map { it.id }
        pendingDeleteUris = shots.map { Uri.parse(it.uri) }
        // ungranted delete: always ask for all-files access first (so he never lands on the system dialog by surprise);
        // "continue without it" (or declining on the permission page) falls back to the system dialog for THIS delete only, no loop
        showAllFilesAsk.value = true
    }

    private fun allFilesAsked() = getSharedPreferences("wlens_ocr", MODE_PRIVATE).getBoolean("allFilesAsked", false)
    private fun markAllFilesAsked() { getSharedPreferences("wlens_ocr", MODE_PRIVATE).edit().putBoolean("allFilesAsked", true).apply() }

    /** First time a photo is opened without the all-files grant: offer it once, never again. */
    private fun maybeAskAllFilesOnOpen() {
        if (android.os.Environment.isExternalStorageManager() || allFilesAsked()) return
        markAllFilesAsked()
        showAllFilesAsk.value = true
    }

    private fun deleteViaSystemRequest() {
        val uris = pendingDeleteUris
        if (uris.isEmpty()) return
        try {
            val pi = MediaStore.createDeleteRequest(contentResolver, uris)
            deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
        } catch (e: Exception) { }
    }

    private fun openAllFilesPage() {
        allFilesAskReturn = true
        try {
            startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            try { startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } catch (e2: Exception) { }
        }
    }

    private val replaySplash = mutableIntStateOf(0)
    private var stoppedAt = 0L

    override fun onStop() {
        super.onStop()
        stoppedAt = android.os.SystemClock.elapsedRealtime()
    }

    override fun onStart() {
        super.onStart()
        // back after being away for a while (resume of the same screen): play the lens animation again
        if (stoppedAt > 0 && android.os.SystemClock.elapsedRealtime() - stoppedAt > 30_000) {
            android.util.Log.i("WLensSplash", "resume after ${(android.os.SystemClock.elapsedRealtime() - stoppedAt) / 1000}s: replay")
            replaySplash.intValue++
        }
        stoppedAt = 0L
    }

    override fun onResume() {
        super.onResume()
        // back from the all-files page: granted -> finish the pending delete directly; declined -> the normal per-delete system dialog
        if (allFilesAskReturn && pendingDeleteIds.isNotEmpty()) {
            allFilesAskReturn = false
            if (android.os.Environment.isExternalStorageManager()) {
                val ids = pendingDeleteIds.toSet()
                val shots = (vm.shots.value + vm.trash.value).filter { it.id in ids }
                pendingDeleteIds = emptyList(); pendingDeleteUris = emptyList()
                if (shots.isNotEmpty()) deleteForever(shots)
            } else {
                deleteViaSystemRequest()
            }
        }
    }

    private fun shareShots(list: List<Shot>) {
        if (list.isEmpty()) return
        if (list.size == 1) { shareShot(list[0]); return }
        try {
            val i = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "image/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(list.map { Uri.parse(it.uri) }))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(i, getString(R.string.share)))
        } catch (e: Exception) { }
    }

    private fun shareShot(shot: Shot) {
        try {
            val i = Intent(Intent.ACTION_SEND).apply {
                type = "image/*"
                putExtra(Intent.EXTRA_STREAM, Uri.parse(shot.uri))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(i, getString(R.string.share)))
        } catch (e: Exception) { }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lastBackupState.value = getSharedPreferences("wlens_ocr", MODE_PRIVATE).getString("lastBackupName", null)
        // play the splash once per process start (also after the system restored a killed app), not on rotation
        // and on every fresh launch of the activity while the process is still alive from the background (it used to be skipped then)
        val playSplash = savedInstanceState == null || !splashPlayed
        splashPlayed = true
        android.util.Log.i("WLensSplash", "onCreate play=$playSplash saved=${savedInstanceState != null}")
        if (BuildConfig.DEBUG) {
            val d = intent?.data
            if (d != null && d.scheme == "wlens" && d.host == "search") {
                pendingSearchQuery = d.getQueryParameter("q")
                pendingSearchFolder = d.getQueryParameter("folder")
            }
            if (d != null && d.scheme == "wlens" && d.host == "go") pendingNav = d
        }
        enableEdgeToEdge()
        vm = androidx.lifecycle.ViewModelProvider(this)[MainViewModel::class.java]

        setContent {
            val prefs by vm.prefs.collectAsState()
            val context = LocalContext.current

            // apply language choice
            LaunchedEffect(prefs.uiLang) {
                AppCompatDelegate.setApplicationLocales(
                    if (prefs.uiLang.isEmpty()) LocaleListCompat.getEmptyLocaleList()
                    else LocaleListCompat.forLanguageTags(prefs.uiLang)
                )
            }

            WLensTheme(prefs) {
                var locked by remember { mutableStateOf(false) }
                var lockInit by remember { mutableStateOf(false) }
                LaunchedEffect(prefs.appLock) {
                    if (!lockInit) { locked = prefs.appLock; lockInit = true }
                    if (!prefs.appLock) locked = false
                }
                relock = { if (vm.prefs.value.appLock) locked = true }

                var splash by remember { mutableStateOf(playSplash) }
                val replay = replaySplash.value
                LaunchedEffect(replay) { if (replay > 0) splash = true }
                Box(Modifier.fillMaxSize()) {
                    if (locked) {
                        LockGate(onUnlocked = { locked = false })
                    } else {
                        MainContent()
                    }
                    if (splash) com.wannoous.wlens.ui.SplashOverlay(onDone = { splash = false })
                    if (showAllFilesAsk.value) {
                        AlertDialog(
                            onDismissRequest = { showAllFilesAsk.value = false; pendingDeleteIds = emptyList(); pendingDeleteUris = emptyList() },
                            title = { Text(stringResource(R.string.allfiles_ask_title)) },
                            text = { Text(stringResource(R.string.allfiles_ask_msg)) },
                            confirmButton = {
                                TextButton(onClick = { showAllFilesAsk.value = false; openAllFilesPage() }) { Text(stringResource(R.string.allfiles_ask_open)) }
                            },
                            dismissButton = {
                                TextButton(onClick = { showAllFilesAsk.value = false; deleteViaSystemRequest() }) { Text(stringResource(R.string.allfiles_ask_skip)) }
                            }
                        )
                    }
                }
            }
        }

        // re-lock when the app goes to background
        lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onStart(owner: androidx.lifecycle.LifecycleOwner) {
                // every time the app comes to the front: one incremental scan (new shots only)
                (application as? WLensApp)?.requestScan()
            }
            override fun onStop(owner: androidx.lifecycle.LifecycleOwner) {
                relock?.invoke()
                vm.relockAll()
            }
        })
    }

    private var relock: (() -> Unit)? = null

    companion object {
        @Volatile private var splashPlayed = false
    }

    private val anyAuth = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    private fun canAuth(a: Int): Boolean = BiometricManager.from(this).canAuthenticate(a) == BiometricManager.BIOMETRIC_SUCCESS

    private fun authenticate(credentialOnly: Boolean, onOk: () -> Unit) {
        val executor = androidx.core.content.ContextCompat.getMainExecutor(this)
        val cb = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onOk() }
        }
        val b = BiometricPrompt.PromptInfo.Builder()
            .setTitle(getString(R.string.unlock))
            .setSubtitle(getString(R.string.unlock_sub))
        if (credentialOnly) b.setAllowedAuthenticators(BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        else b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK).setNegativeButtonText(getString(R.string.cancel))
        BiometricPrompt(this, executor, cb).authenticate(b.build())
    }

    private fun needCredentialToast() = Toast.makeText(this, getString(R.string.lock_need_credential), Toast.LENGTH_LONG).show()

    private fun setAppLockPref(v: Boolean) {
        if (v && !canAuth(anyAuth)) { needCredentialToast(); return }
        lifecycleScope.launch { vm.settings.setAppLock(v) }
    }

    private fun setSectionMaster(v: Boolean) {
        if (v) {
            if (!canAuth(anyAuth)) { needCredentialToast(); return }
            lifecycleScope.launch { vm.settings.setSectionLockOn(true) }
        } else if (vm.lockedNow.value.isEmpty()) {
            lifecycleScope.launch { vm.settings.setSectionLockOn(false) }
        } else authenticate(true) { lifecycleScope.launch { vm.settings.setSectionLockOn(false) } }
    }

    private fun setSectionLock(key: String, on: Boolean) {
        if (on) {
            if (!canAuth(anyAuth)) { needCredentialToast(); return }
            vm.setSectionLocked(key, true)
        } else if (key in vm.unlocked.value || key !in vm.lockedNow.value) {
            vm.setSectionLocked(key, false)
        } else authenticate(true) { vm.setSectionLocked(key, false) }
    }

    @Composable
    private fun LockGate(onUnlocked: () -> Unit) {
        val context = LocalContext.current
        val activity = context as AppCompatActivity
        var failed by remember { mutableStateOf(false) }
        var unavailable by remember { mutableStateOf(false) }

        fun prompt() {
            val executor = androidx.core.content.ContextCompat.getMainExecutor(activity)
            val callback = object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onUnlocked()
                }
                override fun onAuthenticationError(code: Int, err: CharSequence) {
                    failed = true
                }
            }
            val prompt = BiometricPrompt(activity, executor, callback)
            val info = BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.unlock))
                .setSubtitle(getString(R.string.unlock_sub))
                .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
                .build()
            prompt.authenticate(info)
        }

        LaunchedEffect(Unit) {
            val bm = BiometricManager.from(activity)
            val can = bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
            if (can == BiometricManager.BIOMETRIC_SUCCESS) prompt() else unavailable = true
        }

        Box(
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.unlock), fontSize = 22.sp, color = MaterialTheme.colorScheme.onBackground)
                Spacer(Modifier.height(8.dp))
                if (unavailable) {
                    Text(
                        stringResource(R.string.lock_unavailable),
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 32.dp)
                    )
                } else {
                    Text(stringResource(R.string.unlock_sub), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (failed) {
                        Spacer(Modifier.height(16.dp))
                        Button(onClick = { failed = false; prompt() }) { Text(stringResource(R.string.unlock)) }
                    }
                }
            }
        }
    }

    @Composable
    private fun MainContent() {
        val context = LocalContext.current
        var tab by remember { mutableStateOf(Tab.HOME) }
        var overlay by overlayState
        var removedCtx by remember { mutableStateOf<Triple<Long, List<Long>, Overlay?>?>(null) }
        val visible by vm.visibleShots.collectAsState()
        val lockedNow by vm.lockedNow.collectAsState()
        val prefsS by vm.prefs.collectAsState()
        val collectionsNow by vm.collections.collectAsState()
        var sheetKey by remember { mutableStateOf<String?>(null) }
        var sheetThen by remember { mutableStateOf<(() -> Unit)?>(null) }
        val requestUnlock: (String, () -> Unit) -> Unit = { key, then ->
            if (key !in vm.lockedNow.value) then() else { sheetKey = key; sheetThen = then }
        }
        val openSection: (String) -> Unit = { k -> requestUnlock(k) { overlay = Overlay.ShotList("", "col:" + k) } }

        // a relocked section closes anything that shows its content
        LaunchedEffect(lockedNow, overlay) {
            val ov = overlay
            if (ov is Overlay.ShotList && ov.key.startsWith("col:") && ov.key.removePrefix("col:") in lockedNow) overlay = Overlay.None
            if (ov is Overlay.Detail) {
                val sh = vm.shots.value.firstOrNull { it.id == ov.id }
                if (sh != null && Sec.hidden(sh, lockedNow)) overlay = Overlay.None
            }
        }

        // system back: close overlay first, then return to home tab; exit only from home
        BackHandler(enabled = overlay !is Overlay.None) {
            val cur = overlay
            if (cur is Overlay.Backup) backupJob?.cancel()
            // a shot opened from a section, group, search: back returns there, not home
            overlay = (cur as? Overlay.Detail)?.from ?: Overlay.None
        }
        BackHandler(enabled = overlay is Overlay.None && tab != Tab.HOME) { tab = Tab.HOME }

        LaunchedEffect(Unit) {
            if (com.wannoous.wlens.update.Updater.due(context)) com.wannoous.wlens.update.Updater.check(context, false)
        }

        LaunchedEffect(Unit) {
            pendingNav?.let { d ->
                pendingNav = null
                when (d.getQueryParameter("to")) {
                    "groups" -> { overlay = Overlay.None; tab = Tab.GROUPS }
                    "settings" -> { overlay = Overlay.None; tab = Tab.SETTINGS }
                    "read" -> { tab = Tab.SETTINGS; overlay = Overlay.ReadHome }
                    "lock" -> { tab = Tab.SETTINGS; overlay = Overlay.LockHome }
                    "clean" -> { tab = Tab.SETTINGS; overlay = Overlay.CleanHome }
                    "backup" -> { tab = Tab.SETTINGS; overlay = Overlay.BackupHome }
                    "reorder" -> { tab = Tab.GROUPS; overlay = Overlay.Reorder }
                    "dups" -> { tab = Tab.GROUPS; overlay = Overlay.Dups }
                    "developer" -> { tab = Tab.SETTINGS; overlay = Overlay.Developer }
                    "updates" -> {
                        if (BuildConfig.DEBUG) d.getQueryParameter("url")?.let { com.wannoous.wlens.update.Updater.urlOverride = it }
                        tab = Tab.SETTINGS; overlay = Overlay.Updates
                    }
                    "section" -> { tab = Tab.GROUPS; openSection(d.getQueryParameter("key") ?: "chats") }
                    "detail" -> {
                        val nm = d.getQueryParameter("name") ?: ""
                        // wait for the index to contain the shot
                        repeat(20) {
                            val sh = vm.shots.value.firstOrNull { it.name.contains(nm) }
                            if (sh != null) { overlay = Overlay.Detail(sh.id); return@LaunchedEffect }
                            kotlinx.coroutines.delay(500)
                        }
                    }
                }
            }
            pendingSearchQuery?.let { q ->
                pendingSearchQuery = null
                overlay = Overlay.Search
                pendingSearchFolder?.let { vm.setSearchFolder(it) }
                pendingSearchFolder = null
                vm.query.value = q
            }
        }

        // permission
        val perm = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
        var granted by remember {
            mutableStateOf(ActivityCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED)
        }
        val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
            granted = ok
            if (ok) vm.scanNow()
        }

        var cleanConfirm by remember { mutableStateOf<List<Shot>?>(null) }

        if (!granted) {
            Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
                    Text(
                        stringResource(R.string.permission_needed),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(16.dp))
                    Button(onClick = { permLauncher.launch(perm) }) { Text(stringResource(R.string.grant_permission)) }
                }
            }
            return
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            bottomBar = { if (overlay is Overlay.None) WBottomBar(tab) { tab = it } },
            contentWindowInsets = WindowInsets.safeDrawing
        ) { padding ->
            Box(modifier = Modifier.padding(padding)) {
                when (val o = overlay) {
                    is Overlay.None -> when (tab) {
                        Tab.HOME -> HomeScreen(
                            vm,
                            onOpenShot = { id, ids -> overlay = Overlay.Detail(id, ids, overlay.takeIf { it !is Overlay.None }) },
                            onGoSearch = { overlay = Overlay.Search },
                            onTrash = { deleteForever(it) },
                            onShare = { shareShots(it) },
                            onRequestUnlock = requestUnlock
                        )
                        Tab.GROUPS -> GroupsScreen(
                            vm,
                            onOpenSection = openSection,
                            onOpenSpecial = { overlay = if (it == "dups") Overlay.Dups else Overlay.ShotList("", it) },
                            onReorder = { overlay = Overlay.Reorder },
                            onEditGroup = { overlay = Overlay.GroupEdit(it) }
                        )
                        Tab.SETTINGS -> SettingsScreen(
                            vm,
                            onOpenBackup = { overlay = Overlay.BackupHome },
                            onOpenAppearance = { overlay = Overlay.Appearance },
                            onOpenUpdates = { overlay = Overlay.Updates },
                            onOpenDeveloper = { overlay = Overlay.Developer },
                            onOpenClean = { overlay = Overlay.CleanHome },
                            onOpenLock = { overlay = Overlay.LockHome },
                            onOpenRead = { overlay = Overlay.ReadHome },
                            onOpenDups = { overlay = Overlay.Dups },
                            onSetAppLock = { setAppLockPref(it) },
                            onSetSectionMaster = { setSectionMaster(it) },
                            onSetSectionLock = { k, v -> setSectionLock(k, v) },
                            onCleanOld = { age ->
                                val old = vm.oldShots(age)
                                if (old.isEmpty()) {
                                    Toast.makeText(context, "—", Toast.LENGTH_SHORT).show()
                                } else cleanConfirm = old
                            }
                        )
                    }
                    is Overlay.Detail -> {
                        LaunchedEffect(Unit) { maybeAskAllFilesOnOpen() }
                        DetailScreen(
                            vm, o.id, o.ids,
                            onBack = { overlay = o.from ?: Overlay.None },
                            onShare = { shareShot(it) },
                            sourceSection = (o.from as? Overlay.ShotList)?.key?.takeIf { it.startsWith("col:") }?.removePrefix("col:"),
                            onRemoveFromSection = {
                                val key = (o.from as? Overlay.ShotList)?.key?.removePrefix("col:") ?: return@DetailScreen
                                vm.removeFromSection(it.id, key)
                                removedCtx = Triple(it.id, o.ids, o.from)
                                // same hand-over as delete: next shot of the list, or back to the section when it was the only one
                                val ids = o.ids
                                val at = ids.indexOf(it.id)
                                val rest = ids.filter { id -> id != it.id }
                                val nextId = if (at < 0 || rest.isEmpty()) null else rest[minOf(at, rest.size - 1)]
                                overlay = if (nextId != null) Overlay.Detail(nextId, rest, o.from) else (o.from ?: Overlay.None)
                            },
                            onTrash = {
                                deleteFromDetail(it)
                                // open the next shot of the same list (the one after it, or the previous when it was last);
                                // no neighbours known (opened alone) or it was the only one: back to where it was opened from
                                val ids = o.ids
                                val at = ids.indexOf(it.id)
                                val rest = ids.filter { id -> id != it.id }
                                val nextId = if (at < 0 || rest.isEmpty()) null else rest[minOf(at, rest.size - 1)]
                                overlay = if (nextId != null) Overlay.Detail(nextId, rest, o.from) else (o.from ?: Overlay.None)
                            }
                        )
                    }
                    is Overlay.ShotList -> {
                        val isCol = o.key.startsWith("col:")
                        val colKey = o.key.removePrefix("col:")
                        val list = if (isCol) {
                            if (colKey == Sec.FAV) visible.filter { it.starred } else visible.filter { it.category == colKey }
                        } else vm.phoneShots()
                        val title = if (isCol) sectionName(colKey, collectionsNow) else stringResource(R.string.suggest_phones, fmtNum(vm.phoneCount.value))
                        ShotListScreen(
                            title, list,
                            onOpenShot = { id, ids -> overlay = Overlay.Detail(id, ids, overlay.takeIf { it !is Overlay.None }) },
                            onBack = { overlay = Overlay.None },
                            cols = prefsS.layouts["list"] ?: 3,
                            onCycleLayout = { vm.cycleLayout("list", prefsS.layouts["list"] ?: 3) },
                            onShare = { shareShots(it) },
                            onTrash = { deleteForever(it) },
                            lockable = isCol,
                            lockOn = isCol && colKey in prefsS.lockedSections && prefsS.sectionLockOn,
                            ruleCol = if (isCol) collectionsNow.firstOrNull { it.key == colKey && it.custom } else null,
                            onEditRule = { overlay = Overlay.GroupEdit(colKey) },
                            onToggleLock = {
                                val p = vm.prefs.value
                                val on = colKey in p.lockedSections && p.sectionLockOn
                                setSectionLock(colKey, !on)
                            }
                        )
                    }
                    is Overlay.Reorder -> ReorderScreen(vm, onDone = { overlay = Overlay.None })
                    is Overlay.ReadHome -> ReadHomeScreen(vm, onBack = { overlay = Overlay.None })
                    is Overlay.LockHome -> LockHomeScreen(
                        vm,
                        onSetAppLock = { setAppLockPref(it) },
                        onSetSectionMaster = { setSectionMaster(it) },
                        onSetSectionLock = { k, v -> setSectionLock(k, v) },
                        onBack = { overlay = Overlay.None }
                    )
                    is Overlay.CleanHome -> CleanHomeScreen(
                        dupCount = vm.duplicateCount.collectAsState().value,
                        onOpenDups = { overlay = Overlay.Dups },
                        onCleanOld = { age ->
                            val old = vm.oldShots(age)
                            if (old.isEmpty()) {
                                Toast.makeText(context, "—", Toast.LENGTH_SHORT).show()
                            } else cleanConfirm = old
                        },
                        onBack = { overlay = Overlay.None }
                    )
                    is Overlay.BackupHome -> BackupHomeScreen(
                        lastBackupName = lastBackupState.value,
                        onBackupNow = { backupNow() },
                        onRestorePick = { restoreLauncher.launch(arrayOf("*/*")) },
                        onBack = { overlay = Overlay.None }
                    )
                    is Overlay.Appearance -> AppearanceScreen(vm, onBack = { overlay = Overlay.None })
                    is Overlay.Updates -> UpdateScreen(onBack = { overlay = Overlay.None })
                    is Overlay.Developer -> DeveloperScreen(onBack = { overlay = Overlay.None })
                    is Overlay.GroupEdit -> GroupEditScreen(vm, o.key, onBack = { overlay = Overlay.None })
                    is Overlay.Dups -> DuplicatesScreen(vm, onBack = { overlay = Overlay.None }, onTrash = { deleteForever(it) },
                        onOpenShot = { id, ids -> overlay = Overlay.Detail(id, ids, overlay.takeIf { it !is Overlay.None }) })
                    is Overlay.Search -> SearchScreen(
                        vm,
                        onOpenShot = { id, ids -> overlay = Overlay.Detail(id, ids, overlay.takeIf { it !is Overlay.None }) },
                        onShare = { shareShots(it) },
                        onTrash = { deleteForever(it) },
                        onBack = { overlay = Overlay.None }
                    )
                    is Overlay.Backup -> BackupScreen(
                        ui = backupUiState.value,
                        onCancel = { backupJob?.cancel() },
                        onShare = { shareBackupFile(it) },
                        onClose = { overlay = Overlay.None },
                        onOpenSearch = { overlay = Overlay.Search }
                    )
                }
                // Undo after remove-from-section cancels everything: the shot is back in its section AND the detail screen goes back to it
                val undoneId by vm.removalUndone.collectAsState()
                LaunchedEffect(undoneId) {
                    val id = undoneId ?: return@LaunchedEffect
                    val ctx = removedCtx
                    val cur = overlay
                    if (ctx != null && ctx.first == id && (cur == ctx.third || (cur is Overlay.Detail && cur.from == ctx.third))) {
                        overlay = Overlay.Detail(id, ctx.second, ctx.third)
                    }
                    removedCtx = null
                    vm.removalUndone.value = null
                }
                SectionUndoHost(vm, Modifier.align(Alignment.TopCenter).statusBarsPadding())
            }
        }

        val sk = sheetKey
        if (sk != null) {
            LockSheet(
                name = sectionName(sk, collectionsNow),
                fingerprintAvailable = canAuth(BiometricManager.Authenticators.BIOMETRIC_WEAK),
                onFingerprint = { authenticate(false) { vm.unlockSection(sk); sheetKey = null; sheetThen?.invoke(); sheetThen = null } },
                onPin = { authenticate(true) { vm.unlockSection(sk); sheetKey = null; sheetThen?.invoke(); sheetThen = null } },
                onCancel = { sheetKey = null; sheetThen = null }
            )
        }

        val cc = cleanConfirm
        if (cc != null) {
            AlertDialog(
                onDismissRequest = { cleanConfirm = null },
                title = { Text(stringResource(R.string.confirm_delete_title)) },
                text = { Text(stringResource(R.string.confirm_delete_body, fmtNum(cc.size))) },
                confirmButton = {
                    TextButton(onClick = { deleteForever(cc); cleanConfirm = null }) { Text(stringResource(R.string.delete)) }
                },
                dismissButton = { TextButton(onClick = { cleanConfirm = null }) { Text(stringResource(R.string.cancel)) } }
            )
        }
    }
}
