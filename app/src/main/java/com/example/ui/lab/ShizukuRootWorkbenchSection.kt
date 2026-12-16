package com.example.ui.lab

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeveloperMode
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.privileged.PowerAction
import com.example.data.privileged.PrivilegeState
import com.example.data.privileged.PrivilegeTier
import com.example.ui.theme.LocalInstrumentColors

@Composable
fun ShizukuRootWorkbenchSection(
    privilege: PrivilegeState,
    labState: SystemLabUiState,
    labViewModel: SystemLabViewModel,
    onRefreshPrivilege: () -> Unit,
    onRequestShizuku: () -> Unit,
    onPowerAction: (PowerAction) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val instrument = LocalInstrumentColors.current
    var pendingPowerAction by remember { mutableStateOf<PowerAction?>(null) }
    val copiedMsg = stringResource(R.string.wb_log_copied)

    val statusColor = when (privilege.tier) {
        PrivilegeTier.ROOT_READY, PrivilegeTier.SHIZUKU_READY -> instrument.emeraldLock
        PrivilegeTier.SHIZUKU_PERMISSION_REQUIRED -> instrument.photonAmber
        PrivilegeTier.STANDARD -> MaterialTheme.colorScheme.secondary
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Privilege Detection & Elevation Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, statusColor.copy(alpha = 0.65f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.AdminPanelSettings, contentDescription = null, tint = statusColor)
                            Text(stringResource(R.string.wb_status_title), style = MaterialTheme.typography.titleMedium)
                        }
                        OutlinedButton(
                            onClick = onRefreshPrivilege,
                            modifier = Modifier.testTag("refresh_privilege_button")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.wb_recheck))
                        }
                    }

                    Text(
                        text = when (privilege.tier) {
                            PrivilegeTier.ROOT_READY -> stringResource(R.string.wb_tier_root)
                            PrivilegeTier.SHIZUKU_READY -> stringResource(R.string.wb_tier_shizuku)
                            PrivilegeTier.SHIZUKU_PERMISSION_REQUIRED -> stringResource(R.string.wb_tier_shizuku_perm)
                            PrivilegeTier.STANDARD -> stringResource(R.string.wb_tier_standard)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = statusColor
                    )

                    Text(
                        text = stringResource(
                            R.string.wb_detail_flags,
                            if (privilege.shizukuInstalled) "Yes" else "No",
                            if (privilege.shizukuRunning) "Active" else "Stopped",
                            if (privilege.rootAvailable) "uid=0" else "None"
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (privilege.shizukuRunning && !privilege.shizukuPermissionGranted) {
                            Button(
                                onClick = onRequestShizuku,
                                modifier = Modifier.weight(1f).testTag("grant_shizuku_button")
                            ) {
                                Text(stringResource(R.string.wb_grant_shizuku))
                            }
                        } else if (!privilege.shizukuInstalled) {
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/"))
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.wb_get_shizuku))
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                context.startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.DeveloperMode, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.wb_dev_options))
                        }
                    }

                    if (labState.workbenchStatus.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = labState.workbenchStatus,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            }

            // 2. Animation Scale & Cache Quick Tuning (Shizuku / Root)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Speed, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.wb_anim_title), style = MaterialTheme.typography.titleMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(0f to "0x", 0.5f to "0.5x", 0.75f to "0.75x", 1f to "1.0x").forEach { (scale, label) ->
                            OutlinedButton(
                                onClick = { labViewModel.setAnimationScale(scale) },
                                enabled = privilege.canRunShellActions && !labState.busyShell,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(label, maxLines = 1)
                            }
                        }
                    }
                    Button(
                        onClick = labViewModel::trimCaches,
                        enabled = privilege.canRunShellActions && !labState.busyShell,
                        modifier = Modifier.fillMaxWidth().testTag("trim_cache_button")
                    ) {
                        Icon(Icons.Filled.CleaningServices, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.wb_trim_cache))
                    }
                }
            }

            // 3. Logcat & Dumpsys Diagnostics (Shizuku / Root)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Terminal, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Text(stringResource(R.string.wb_diag_title), style = MaterialTheme.typography.titleMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = labViewModel::fetchLogcat,
                            enabled = privilege.canRunShellActions && !labState.busyShell,
                            modifier = Modifier.weight(1f).testTag("fetch_logcat_button")
                        ) {
                            Text(stringResource(R.string.wb_logcat))
                        }
                        OutlinedButton(
                            onClick = { labViewModel.fetchDumpsys("battery") },
                            enabled = privilege.canRunShellActions && !labState.busyShell,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("dumpsys")
                        }
                        OutlinedButton(
                            onClick = { labViewModel.fetchDumpsys("thermalservice") },
                            enabled = privilege.canRunShellActions && !labState.busyShell,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("thermal")
                        }
                    }

                    val consoleText = labState.logcatOutput.ifBlank { labState.dumpsysOutput }
                    if (consoleText.isNotBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = consoleText.take(2500),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("Workbench Output", consoleText))
                                        onShowMessage(copiedMsg)
                                    }) {
                                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(stringResource(R.string.privacy_copy))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. App Manager / Safe Debloat (Shizuku / Root)
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Apps, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(stringResource(R.string.wb_pkg_title), style = MaterialTheme.typography.titleMedium)
                        }
                        OutlinedButton(
                            onClick = labViewModel::loadPackages,
                            modifier = Modifier.testTag("load_packages_button")
                        ) {
                            Text(stringResource(R.string.wb_pkg_load))
                        }
                    }
                    if (labState.packages.isNotEmpty()) {
                        OutlinedTextField(
                            value = labState.packageQuery,
                            onValueChange = labViewModel::updatePackageQuery,
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.wb_pkg_filter)) },
                            singleLine = true
                        )
                        val q = labState.packageQuery.trim().lowercase()
                        labState.packages
                            .filter { q.isEmpty() || it.appName.lowercase().contains(q) || it.packageName.lowercase().contains(q) }
                            .take(15)
                            .forEach { pkg ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(pkg.appName, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            pkg.packageName,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = { labViewModel.togglePackageEnabled(pkg) },
                                        enabled = privilege.canRunShellActions && !labState.busyShell
                                    ) {
                                        Text(
                                            if (pkg.isEnabled) stringResource(R.string.wb_pkg_disable)
                                            else stringResource(R.string.wb_pkg_enable)
                                        )
                                    }
                                }
                            }
                    }
                }
            }

            // 5. Root CPU Governor & Power Menu
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.PowerSettingsNew, contentDescription = null, tint = instrument.crimsonAlert)
                        Text(stringResource(R.string.wb_root_power_title), style = MaterialTheme.typography.titleMedium)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("schedutil", "performance", "powersave").forEach { gov ->
                            OutlinedButton(
                                onClick = { labViewModel.setCpuGovernor(gov) },
                                enabled = privilege.rootAvailable && !labState.busyShell,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(gov, maxLines = 1)
                            }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = { pendingPowerAction = PowerAction.REBOOT },
                            enabled = privilege.canRunShellActions,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.wb_power_reboot), maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { pendingPowerAction = PowerAction.RECOVERY },
                            enabled = privilege.canRunShellActions,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Recovery", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { pendingPowerAction = PowerAction.BOOTLOADER },
                            enabled = privilege.canRunShellActions,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Bootloader", maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    val actionToConfirm = pendingPowerAction
    if (actionToConfirm != null) {
        AlertDialog(
            onDismissRequest = { pendingPowerAction = null },
            title = { Text(stringResource(R.string.wb_power_confirm_title)) },
            text = { Text(stringResource(R.string.wb_power_confirm_body, actionToConfirm.name)) },
            confirmButton = {
                Button(
                    onClick = {
                        onPowerAction(actionToConfirm)
                        pendingPowerAction = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = instrument.crimsonAlert)
                ) {
                    Text(stringResource(R.string.wb_power_proceed))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPowerAction = null }) {
                    Text(stringResource(R.string.cmd_dry_run_close))
                }
            }
        )
    }
}
