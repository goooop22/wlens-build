package com.wannoous.wlens.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wannoous.wlens.R

/** Cleanup section screen: duplicates + old-shots cleanup, moved out of settings. */
@Composable
fun CleanHomeScreen(dupCount: Int, onOpenDups: () -> Unit, onCleanOld: (Long) -> Unit, onBack: () -> Unit) {
    var cleanDialog by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.done), tint = MaterialTheme.colorScheme.onBackground)
            }
            Text(stringResource(R.string.clean_title), fontSize = 22.sp, color = MaterialTheme.colorScheme.onBackground)
        }
        ClickRow(stringResource(R.string.dups_title) + (if (dupCount > 0) " (" + fmtNum(dupCount) + ")" else ""), stringResource(R.string.dups_row_sub), null) { onOpenDups() }
        ClickRow(stringResource(R.string.clean_old), stringResource(R.string.clean_old_sub), null) { cleanDialog = true }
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
