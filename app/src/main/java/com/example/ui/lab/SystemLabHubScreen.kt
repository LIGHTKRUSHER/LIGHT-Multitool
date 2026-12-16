package com.example.ui.lab

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.NetworkPing
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.privileged.PowerAction
import com.example.data.privileged.PrivilegeState
import com.example.ui.command.LabSubTab
import com.example.ui.system.SystemScreen
import com.example.ui.system.SystemViewModel
import com.example.ui.theme.LocalInstrumentColors
import com.example.ui.update.UpdateUiState

@Composable
fun SystemLabHubScreen(
    selectedSubTab: LabSubTab,
    onSelectSubTab: (LabSubTab) -> Unit,
    systemViewModel: SystemViewModel,
    labViewModel: SystemLabViewModel,
    updateState: UpdateUiState,
    privilegeState: PrivilegeState,
    demoMaskEnabled: Boolean,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: (String) -> Unit,
    onRequestNotifPermission: () -> Unit,
    onRefreshPrivilege: () -> Unit,
    onRequestShizuku: () -> Unit,
    onPowerAction: (PowerAction) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val labState by labViewModel.uiState.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        labViewModel.startLiveLab()
        onDispose { labViewModel.stopLiveLab() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ScrollableTabRow(
            selectedTabIndex = selectedSubTab.ordinal,
            edgePadding = 12.dp,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Tab(
                selected = selectedSubTab == LabSubTab.TELEMETRY,
                onClick = { onSelectSubTab(LabSubTab.TELEMETRY) },
                text = { Text(stringResource(R.string.subtab_telemetry)) }
            )
            Tab(
                selected = selectedSubTab == LabSubTab.HARDWARE_NET,
                onClick = { onSelectSubTab(LabSubTab.HARDWARE_NET) },
                text = { Text(stringResource(R.string.subtab_hardware_net)) }
            )
            Tab(
                selected = selectedSubTab == LabSubTab.SHIZUKU_ROOT,
                onClick = { onSelectSubTab(LabSubTab.SHIZUKU_ROOT) },
                text = { Text(stringResource(R.string.subtab_shizuku_root)) }
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedSubTab) {
                LabSubTab.TELEMETRY -> {
                    SystemScreen(
                        viewModel = systemViewModel,
                        updateState = updateState,
                        onCheckUpdate = onCheckUpdate,
                        onDownloadUpdate = onDownloadUpdate,
                        onRequestNotifPermission = onRequestNotifPermission,
                        onShowMessage = onShowMessage
                    )
                }
                LabSubTab.HARDWARE_NET -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    ) {
                        HardwareAndNetLabSection(
                            labState = labState,
                            labViewModel = labViewModel,
                            demoMaskEnabled = demoMaskEnabled
                        )
                    }
                }
                LabSubTab.SHIZUKU_ROOT -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    ) {
                        ShizukuRootWorkbenchSection(
                            privilege = privilegeState,
                            labState = labState,
                            labViewModel = labViewModel,
                            onRefreshPrivilege = onRefreshPrivilege,
                            onRequestShizuku = onRequestShizuku,
                            onPowerAction = onPowerAction,
                            onShowMessage = onShowMessage
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HardwareAndNetLabSection(
    labState: SystemLabUiState,
    labViewModel: SystemLabViewModel,
    demoMaskEnabled: Boolean
) {
    val instrument = LocalInstrumentColors.current
    var showOledTest by remember { mutableStateOf(false) }
    var oledIndex by remember { mutableIntStateOf(0) }
    val oledColors = listOf(
        Color(0xFF000000) to "Pure Black (0%)",
        Color(0xFF141414) to "Dark Gray (8% Uniformity)",
        Color(0xFFFFFFFF) to "Pure White (100%)",
        Color(0xFFFF0000) to "Red Subpixel",
        Color(0xFF00FF00) to "Green Subpixel",
        Color(0xFF0000FF) to "Blue Subpixel"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. OLED Uniformity & Display Tester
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
                        Icon(Icons.Filled.Monitor, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.lab_oled_title), style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = stringResource(R.string.lab_oled_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            oledIndex = 0
                            showOledTest = true
                        },
                        modifier = Modifier.fillMaxWidth().testTag("start_oled_test_button")
                    ) {
                        Text(stringResource(R.string.lab_oled_start))
                    }
                }
            }

            // 2. CPU Core Frequencies Live
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Memory, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Text(stringResource(R.string.lab_cpu_title), style = MaterialTheme.typography.titleMedium)
                    }
                    if (labState.cpuClusters.isEmpty()) {
                        Text(
                            text = stringResource(R.string.lab_cpu_restricted),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        labState.cpuClusters.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { core ->
                                    val mhz = core.currentKhz?.let { "${it / 1000} MHz" } ?: "—"
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = MaterialTheme.shapes.small,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp)) {
                                            Text(
                                                "CPU ${core.cpuIndex} • $mhz",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                core.governor,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // 3. Wi-Fi & Ping Diagnostics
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
                        Icon(Icons.Filled.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Text(stringResource(R.string.lab_net_title), style = MaterialTheme.typography.titleMedium)
                    }
                    val net = labState.network
                    val maskedIp = if (demoMaskEnabled) "10.0.x.x (Masked)" else net.localIp
                    Text(
                        text = "${net.transportType} • IP: $maskedIp" +
                            (net.linkSpeedMbps?.let { " • ${it} Mbps" } ?: "") +
                            (net.frequencyMhz?.let { " • ${it} MHz" } ?: "") +
                            (net.rssiDbm?.let { " • ${it} dBm" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = labState.pingHostInput,
                            onValueChange = labViewModel::updatePingHost,
                            modifier = Modifier.weight(1f),
                            label = { Text(stringResource(R.string.lab_ping_host)) },
                            singleLine = true
                        )
                        Button(
                            onClick = labViewModel::runPing,
                            enabled = !labState.pingInProgress,
                            modifier = Modifier.testTag("run_ping_button")
                        ) {
                            Icon(Icons.Filled.NetworkPing, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.lab_ping_run))
                        }
                    }
                    labState.lastPingResult?.let { ping ->
                        Text(
                            text = if (ping.reachable) {
                                stringResource(R.string.lab_ping_ok, ping.host, ping.rttMs ?: 0L)
                            } else {
                                stringResource(R.string.lab_ping_fail, ping.host)
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (ping.reachable) instrument.emeraldLock else instrument.crimsonAlert
                        )
                    }
                }
            }

            // 4. App Sensitive Permission Auditor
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
                            Icon(Icons.Filled.Security, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Text(stringResource(R.string.lab_audit_title), style = MaterialTheme.typography.titleMedium)
                        }
                        OutlinedButton(
                            onClick = labViewModel::runPermissionAudit,
                            enabled = !labState.auditingApps,
                            modifier = Modifier.testTag("run_perm_audit_button")
                        ) {
                            Text(stringResource(R.string.lab_audit_scan))
                        }
                    }
                    labState.permissionAudit.take(12).forEach { item ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.appName, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    item.sensitivePermissions.joinToString(", "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = instrument.photonAmber
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showOledTest) {
        val (bgColor, label) = oledColors[oledIndex]
        val fgColor = if (bgColor == Color(0xFFFFFFFF) || bgColor == Color(0xFF00FF00)) Color.Black else Color.White
        Dialog(
            onDismissRequest = { showOledTest = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .clickable {
                        if (oledIndex + 1 < oledColors.size) {
                            oledIndex += 1
                        } else {
                            showOledTest = false
                        }
                    }
                    .padding(24.dp),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    color = fgColor.copy(alpha = 0.16f),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(
                        text = "$label — ${stringResource(R.string.lab_oled_tap_next)}",
                        color = fgColor,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}
