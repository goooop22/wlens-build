package com.wannoous.wlens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannoous.wlens.BuildConfig
import com.wannoous.wlens.R
import com.wannoous.wlens.update.Updater

/** Updates screen: current version + check button, the new-version card (notes, size, download and install), and the automatic-check choice. */
@Composable
fun UpdateScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { Updater.load(ctx) }
    val st by Updater.state.collectAsState()
    val freq by Updater.frequency.collectAsState()
    val last by Updater.lastCheck.collectAsState()
    var freqDialog by remember { mutableStateOf(false) }
    val card = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(24.dp)).padding(20.dp)

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.done), tint = MaterialTheme.colorScheme.onBackground)
            }
            Text(stringResource(R.string.upd_title), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        }

        Column(modifier = card) {
            Text(stringResource(R.string.upd_current), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            Text(BuildConfig.VERSION_NAME, fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(10.dp))
            val whenText = if (last <= 0L) stringResource(R.string.upd_never)
                else java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(last))
            Text(stringResource(R.string.upd_last_check, whenText), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (st is Updater.State.UpToDate) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.upd_uptodate), fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
            }
            if (st is Updater.State.Error && (st as Updater.State.Error).info == null) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(if ((st as Updater.State.Error).reason == "source") R.string.upd_source_unavailable else R.string.upd_check_failed), fontSize = 14.sp, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = { Updater.check(ctx, true) },
                enabled = st !is Updater.State.Checking && st !is Updater.State.Downloading,
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) { Text(stringResource(if (st is Updater.State.Checking) R.string.upd_checking else R.string.upd_check), fontSize = 16.sp) }
        }

        val info: Updater.Info? = when (val s = st) {
            is Updater.State.Available -> s.info
            is Updater.State.Downloading -> s.info
            is Updater.State.Ready -> s.info
            is Updater.State.Error -> s.info
            else -> null
        }
        if (info != null) {
            Column(modifier = card) {
                Text(stringResource(R.string.upd_available, info.versionName), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.height(10.dp))
                for (n in info.notes) {
                    Text("• " + n, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(vertical = 2.dp))
                }
                if (info.size > 0) {
                    Spacer(Modifier.height(10.dp))
                    Text(stringResource(R.string.upd_size, String.format(java.util.Locale.US, "%.1f", info.size / 1048576.0)), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(14.dp))
                when (val s = st) {
                    is Updater.State.Downloading -> {
                        val pct = if (s.total > 0) ((s.done * 100) / s.total).toInt().coerceIn(0, 100) else 0
                        Text(stringResource(R.string.upd_downloading, pct), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(progress = { if (s.total > 0) (s.done.toFloat() / s.total).coerceIn(0f, 1f) else 0f }, modifier = Modifier.fillMaxWidth())
                    }
                    is Updater.State.Ready -> {
                        if (!ctx.packageManager.canRequestPackageInstalls()) {
                            Text(stringResource(R.string.upd_perm_hint), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(10.dp))
                        }
                        Button(onClick = { Updater.install(ctx) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                            Text(stringResource(R.string.upd_install), fontSize = 16.sp)
                        }
                    }
                    else -> {
                        if (s is Updater.State.Error) {
                            Text(stringResource(R.string.upd_download_failed), fontSize = 14.sp, color = MaterialTheme.colorScheme.error)
                            Spacer(Modifier.height(10.dp))
                        }
                        Button(onClick = { Updater.download(ctx) }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                            Text(stringResource(R.string.upd_download), fontSize = 16.sp)
                        }
                    }
                }
            }
        }

        val freqLabel = stringResource(when (freq) { "weekly" -> R.string.upd_weekly; "manual" -> R.string.upd_manual; else -> R.string.upd_monthly })
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(24.dp))
                .clickable { freqDialog = true }.padding(horizontal = 20.dp, vertical = 18.dp)
        ) {
            Text(stringResource(R.string.upd_auto), fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            Text(freqLabel, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
        }
    }

    if (freqDialog) {
        AlertDialog(
            onDismissRequest = { freqDialog = false },
            confirmButton = {},
            title = { Text(stringResource(R.string.upd_auto)) },
            text = {
                Column {
                    for ((key, res) in listOf("weekly" to R.string.upd_weekly, "monthly" to R.string.upd_monthly, "manual" to R.string.upd_manual)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().clickable { Updater.setFrequency(ctx, key); freqDialog = false }.padding(vertical = 4.dp)
                        ) {
                            RadioButton(selected = freq == key, onClick = { Updater.setFrequency(ctx, key); freqDialog = false })
                            Text(stringResource(res), fontSize = 16.sp)
                        }
                    }
                }
            }
        )
    }
}
