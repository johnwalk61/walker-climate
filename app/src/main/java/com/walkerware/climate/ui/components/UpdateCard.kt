package com.walkerware.climate.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.walkerware.climate.R
import com.walkerware.climate.utils.AppUpdate
import com.walkerware.climate.utils.HapticUtil
import com.walkerware.climate.utils.UpdateChecker
import kotlinx.coroutines.launch

private sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data class UpToDate(val version: String) : UpdateStatus
    data class Failed(val message: String) : UpdateStatus
}

/** Settings entry for the GitHub updater: silent check when the settings
 *  screen opens, manual re-check on tap, download dialog when newer. */
@Composable
fun UpdateCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf<UpdateStatus>(UpdateStatus.Idle) }
    var available by remember { mutableStateOf<AppUpdate?>(null) }
    var downloadPct by remember { mutableStateOf<Int?>(null) }
    var installBlocked by remember { mutableStateOf(false) }

    fun runCheck(manual: Boolean) {
        if (downloadPct != null) return
        scope.launch {
            status = UpdateStatus.Checking
            when (val outcome = UpdateChecker.checkVerbose(context)) {
                is UpdateChecker.UpdateCheckOutcome.Found -> {
                    available = outcome.update
                    installBlocked = false
                    status = UpdateStatus.Idle
                }
                is UpdateChecker.UpdateCheckOutcome.UpToDate ->
                    status = UpdateStatus.UpToDate(outcome.latestTag)
                is UpdateChecker.UpdateCheckOutcome.Failed ->
                    status = if (manual) UpdateStatus.Failed(outcome.message) else UpdateStatus.Idle
            }
        }
    }

    // Silent auto-check once when settings opens.
    LaunchedEffect(Unit) { runCheck(manual = false) }

    val subtitle = when (val s = status) {
        is UpdateStatus.Checking -> stringResource(R.string.update_checking)
        is UpdateStatus.UpToDate -> stringResource(R.string.update_up_to_date, s.version)
        is UpdateStatus.Failed -> s.message
        is UpdateStatus.Idle -> stringResource(R.string.update_check_idle)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .clickable {
                HapticUtil.performUIHaptic(view)
                if (available == null) runCheck(manual = true)
            },
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceBright,
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.update_check_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                painter = painterResource(R.drawable.rounded_arrow_forward_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
    }

    val update = available
    if (update != null) {
        AlertDialog(
            onDismissRequest = {
                if (downloadPct == null) available = null
            },
            title = { Text(stringResource(R.string.update_available_title)) },
            text = {
                Column {
                    if (update.notes.isNotBlank()) {
                        Text(
                            text = update.notes,
                            modifier = Modifier
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState()),
                        )
                    }
                    val pct = downloadPct
                    if (pct != null) {
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { pct / 100f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.update_downloading, pct))
                    } else if (installBlocked) {
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.update_install_permission),
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = downloadPct == null,
                    onClick = {
                        HapticUtil.performUIHaptic(view)
                        scope.launch {
                            downloadPct = 0
                            installBlocked = false
                            try {
                                val file = UpdateChecker.download(context, update) { pct ->
                                    downloadPct = pct
                                }
                                downloadPct = null
                                if (UpdateChecker.openInstaller(context, file)) {
                                    available = null
                                } else {
                                    installBlocked = true
                                }
                            } catch (e: Exception) {
                                downloadPct = null
                                available = null
                                status = UpdateStatus.Failed(
                                    e.message ?: e.javaClass.simpleName,
                                )
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.update_now))
                }
            },
            dismissButton = {
                if (downloadPct == null) {
                    TextButton(onClick = { available = null }) {
                        Text(stringResource(R.string.update_later))
                    }
                }
            },
        )
    }
}
