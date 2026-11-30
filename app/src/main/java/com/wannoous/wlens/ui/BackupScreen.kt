package com.wannoous.wlens.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannoous.wlens.R
import com.wannoous.wlens.data.Backup
import java.util.Locale

/** State of the backup flow screen (matches the approved bk_* mocks). */
sealed class BackupUi {
    data class Saving(val done: Int, val total: Int) : BackupUi()
    data class Restoring(val done: Int, val total: Int) : BackupUi()
    data class Saved(val res: Backup.SaveResult) : BackupUi()
    data class Restored(val res: Backup.RestoreResult) : BackupUi()
}

@Composable
private fun fmtSize(bytes: Long): String {
    val mb = bytes / (1024f * 1024f)
    return if (mb >= 1f) {
        String.format(Locale.US, "%.0f", mb) + " " + stringResource(R.string.unit_mb)
    } else {
        String.format(Locale.US, "%.0f", bytes / 1024f) + " " + stringResource(R.string.unit_kb)
    }
}

@Composable
private fun NamePill(name: String) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(50),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            name,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp)
        )
    }
}

@Composable
private fun DoneIcon() {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(76.dp)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.25f), CircleShape)
    ) {
        Icon(
            Icons.Filled.Check,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(40.dp)
        )
    }
}

@Composable
fun BackupScreen(
    ui: BackupUi?,
    onCancel: () -> Unit,
    onShare: (Backup.SaveResult) -> Unit,
    onClose: () -> Unit,
    onOpenSearch: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        BigTitle(stringResource(R.string.backup_card_title))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(28.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 30.dp)
                ) {
                    when (ui) {
                        is BackupUi.Saving, is BackupUi.Restoring -> {
                            val saving = ui is BackupUi.Saving
                            val done = if (ui is BackupUi.Saving) ui.done else (ui as BackupUi.Restoring).done
                            val total = if (ui is BackupUi.Saving) ui.total else (ui as BackupUi.Restoring).total
                            Text(
                                stringResource(if (saving) R.string.backup_saving else R.string.backup_restoring),
                                fontSize = 20.sp, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (total > 0) {
                                Text(
                                    stringResource(R.string.backup_progress, fmtNum(done), fmtNum(total)),
                                    fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (total > 0) {
                                LinearProgressIndicator(
                                    progress = { done.toFloat() / total },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    (done * 100 / total).toString() + "%",
                                    fontSize = 34.sp, fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            Text(
                                stringResource(R.string.backup_keep_open),
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        is BackupUi.Saved -> {
                            DoneIcon()
                            Text(
                                stringResource(R.string.backup_done_title),
                                fontSize = 22.sp, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                stringResource(R.string.backup_done_stats, fmtNum(ui.res.shots), fmtSize(ui.res.bytes)),
                                fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            NamePill(ui.res.name)
                            Button(onClick = { onShare(ui.res) }, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.share_file))
                            }
                            OutlinedButton(onClick = onClose, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.done))
                            }
                        }
                        is BackupUi.Restored -> {
                            DoneIcon()
                            Text(
                                stringResource(R.string.restore_done_title),
                                fontSize = 22.sp, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                stringResource(R.string.restore_done_sub, fmtNum(ui.res.restored)),
                                fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            NamePill(ui.res.name)
                            Text(
                                stringResource(R.string.restore_skipped_note),
                                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(onClick = onOpenSearch, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(R.string.open_search))
                            }
                        }
                        null -> {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
            if (ui is BackupUi.Saving || ui is BackupUi.Restoring) {
                Spacer(Modifier.height(18.dp))
                OutlinedButton(onClick = onCancel, shape = RoundedCornerShape(50), modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    }
}
