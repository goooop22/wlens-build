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
import com.wannoous.wlens.data.Shot
import com.wannoous.wlens.ui.*
import kotlinx.coroutines.launch

private sealed class Overlay {
    object None : Overlay()
    data class Detail(val id: Long) : Overlay()
    data class ShotList(val title: String, val key: String) : Overlay()
    object Trash : Overlay()
}

class MainActivity : AppCompatActivity() {

    private var pendingTrashIds: List<Long> = emptyList()
    private var pendingTrashValue: Boolean = true
    private var pendingDeleteIds: List<Long> = emptyList()
    private lateinit var vm: MainViewModel

    // debug builds only: wlens://search?q=... opens the search tab with a preset query
    var pendingSearchQuery: String? = null

    private val trashLauncher: ActivityResultLauncher<IntentSenderRequest> =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
            if (res.resultCode == RESULT_OK) {
                vm.markTrashed(pendingTrashIds, pendingTrashValue)
                if (pendingTrashValue) Toast.makeText(this, getString(R.string.moved_to_trash), Toast.LENGTH_SHORT).show()
            }
        }

    private val deleteLauncher: ActivityResultLauncher<IntentSenderRequest> =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
            if (res.resultCode == RESULT_OK) vm.removeRows(pendingDeleteIds)
        }

    private fun trashShots(shots: List<Shot>, trashed: Boolean) {
        if (shots.isEmpty()) return
        pendingTrashIds = shots.map { it.id }
        pendingTrashValue = trashed
        val uris = shots.map { Uri.parse(it.uri) }
        val pi = MediaStore.createTrashRequest(contentResolver, uris, trashed)
        trashLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
    }

    private fun deleteForever(shots: List<Shot>) {
        if (shots.isEmpty()) return
        pendingDeleteIds = shots.map { it.id }
        val uris = shots.map { Uri.parse(it.uri) }
        val pi = MediaStore.createDeleteRequest(contentResolver, uris)
        deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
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
        if (BuildConfig.DEBUG) {
            val d = intent?.data
            if (d != null && d.scheme == "wlens" && d.host == "search") {
                pendingSearchQuery = d.getQueryParameter("q")
            }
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

                var splash by remember { mutableStateOf(savedInstanceState == null) }
                Box(Modifier.fillMaxSize()) {
                    if (locked) {
                        LockGate(onUnlocked = { locked = false })
                    } else {
                        MainContent()
                    }
                    if (splash) com.wannoous.wlens.ui.SplashOverlay(onDone = { splash = false })
                }
            }
        }

        // re-lock when the app goes to background
        lifecycle.addObserver(object : androidx.lifecycle.DefaultLifecycleObserver {
            override fun onStop(owner: androidx.lifecycle.LifecycleOwner) {
                relock?.invoke()
            }
        })
    }

    private var relock: (() -> Unit)? = null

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
        var overlay by remember { mutableStateOf<Overlay>(Overlay.None) }

        // system back: close overlay first, then return to home tab; exit only from home
        BackHandler(enabled = overlay !is Overlay.None) { overlay = Overlay.None }
        BackHandler(enabled = overlay is Overlay.None && tab != Tab.HOME) { tab = Tab.HOME }

        LaunchedEffect(Unit) {
            pendingSearchQuery?.let { q ->
                pendingSearchQuery = null
                tab = Tab.SEARCH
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
                            onOpenShot = { overlay = Overlay.Detail(it) },
                            onGoSearch = { tab = Tab.SEARCH },
                            onTrash = { trashShots(it, true) }
                        )
                        Tab.SEARCH -> SearchScreen(vm, onOpenShot = { overlay = Overlay.Detail(it) })
                        Tab.GROUPS -> GroupsScreen(
                            vm,
                            onOpenCollection = { overlay = Overlay.ShotList("", "col:" + it) },
                            onOpenSpecial = { overlay = Overlay.ShotList("", it) }
                        )
                        Tab.SETTINGS -> SettingsScreen(
                            vm,
                            onOpenTrash = { overlay = Overlay.Trash },
                            onCleanOld = { age ->
                                val old = vm.oldShots(age)
                                if (old.isEmpty()) {
                                    Toast.makeText(context, "—", Toast.LENGTH_SHORT).show()
                                } else cleanConfirm = old
                            }
                        )
                    }
                    is Overlay.Detail -> DetailScreen(
                        vm, o.id,
                        onBack = { overlay = Overlay.None },
                        onShare = { shareShot(it) },
                        onTrash = { trashShots(listOf(it), true); overlay = Overlay.None }
                    )
                    is Overlay.ShotList -> {
                        val (title, list) = when {
                            o.key.startsWith("col:") -> {
                                val k = o.key.removePrefix("col:")
                                val name = vm.collections.value.firstOrNull { it.key == k }?.let {
                                    if (it.custom) it.nameAr else k
                                } ?: ""
                                name to vm.shotsInCollection(k)
                            }
                            o.key == "dups" -> "" to vm.duplicateShots()
                            else -> "" to vm.phoneShots()
                        }
                        val dupT = stringResource(R.string.suggest_duplicates, fmtNum(vm.duplicateCount.value))
                        val phoneT = stringResource(R.string.suggest_phones, fmtNum(vm.phoneCount.value))
                        ShotListScreen(
                            if (o.key.startsWith("col:")) title else if (o.key == "dups") dupT else phoneT,
                            list,
                            onOpenShot = { overlay = Overlay.Detail(it) },
                            onBack = { overlay = Overlay.None }
                        )
                    }
                    is Overlay.Trash -> TrashScreen(
                        vm,
                        onBack = { overlay = Overlay.None },
                        onRestore = { trashShots(it, false) },
                        onDeleteForever = { deleteForever(it) }
                    )
                }
            }
        }

        val cc = cleanConfirm
        if (cc != null) {
            AlertDialog(
                onDismissRequest = { cleanConfirm = null },
                title = { Text(stringResource(R.string.confirm_delete_title)) },
                text = { Text(stringResource(R.string.confirm_delete_body, fmtNum(cc.size))) },
                confirmButton = {
                    TextButton(onClick = { trashShots(cc, true); cleanConfirm = null }) { Text(stringResource(R.string.delete)) }
                },
                dismissButton = { TextButton(onClick = { cleanConfirm = null }) { Text(stringResource(R.string.cancel)) } }
            )
        }
    }
}
