package com.example.ui.system

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.LocalInstrumentColors
import com.example.ui.update.UpdateUiState
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SystemScreen(
    viewModel: SystemViewModel,
    updateState: UpdateUiState,
    onCheckUpdate: () -> Unit,
    onDownloadUpdate: (String) -> Unit,
    onRequestNotifPermission: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val instrument = LocalInstrumentColors.current
    val copiedMsg = stringResource(R.string.system_report_copied)

    DisposableEffect(Unit) {
        viewModel.startMonitoring()
        onDispose { viewModel.stopMonitoring() }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.system_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary
                )
                Button(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        clipboard?.setPrimaryClip(
                            ClipData.newPlainText("LIGHT Multitool Report", viewModel.buildPlainTextReport())
                        )
                        onShowMessage(copiedMsg)
                    },
                    modifier = Modifier.testTag("copy_report_button")
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.system_export))
                }
            }

            // App Version & Updates Card
            TelemetrySectionCard(
                title = stringResource(R.string.update_card_title),
                icon = Icons.Filled.SystemUpdate,
                accentColor = instrument.photonAmber
            ) {
                SpecRow(stringResource(R.string.update_installed_version), "v${updateState.installedVersion}")
                SpecRow(
                    stringResource(R.string.update_fcm_channel),
                    if (updateState.fcmConnected) stringResource(R.string.update_fcm_active)
                    else stringResource(R.string.update_fcm_pending)
                )
                updateState.statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = instrument.opticCyan
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onCheckUpdate,
                        enabled = !updateState.isChecking,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("check_update_button")
                    ) {
                        Text(
                            if (updateState.isChecking) stringResource(R.string.update_checking)
                            else stringResource(R.string.update_check_button)
                        )
                    }
                    if (!updateState.hasNotificationPermission) {
                        OutlinedButton(
                            onClick = onRequestNotifPermission,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.update_enable_notif))
                        }
                    } else if (updateState.availableUpdate != null) {
                        OutlinedButton(
                            onClick = {
                                val target = updateState.availableUpdate.apkDownloadUrl
                                    ?: updateState.availableUpdate.releaseUrl
                                onDownloadUpdate(target)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(R.string.update_action_download))
                        }
                    }
                }
            }

            // Battery & Thermal Card
            TelemetrySectionCard(
                title = stringResource(R.string.system_power_thermal),
                icon = Icons.Filled.BatteryChargingFull,
                accentColor = if (state.battery.temperatureCelsius > 42f) instrument.crimsonAlert else instrument.emeraldLock
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Text(
                        text = "${state.battery.levelPercent}%",
                        style = MaterialTheme.typography.displayMedium,
                        color = instrument.emeraldLock
                    )
                    Text(
                        text = "${state.battery.statusLabel} • ${state.battery.plugSource}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                LinearProgressIndicator(
                    progress = { (state.battery.levelPercent / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                    color = instrument.emeraldLock,
                    trackColor = instrument.dialTrack,
                    strokeCap = StrokeCap.Round
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TelemetryMiniChip(stringResource(R.string.system_chip_temp), String.format(Locale.US, "%.1f °C", state.battery.temperatureCelsius), Modifier.weight(1f))
                    TelemetryMiniChip(stringResource(R.string.system_chip_volt), "${state.battery.voltageMv} mV", Modifier.weight(1f))
                    TelemetryMiniChip(stringResource(R.string.system_chip_health), state.battery.healthLabel, Modifier.weight(1f))
                }
            }

            // Memory & Storage Card
            TelemetrySectionCard(
                title = stringResource(R.string.system_memory_storage),
                icon = Icons.Filled.Memory,
                accentColor = instrument.opticCyan
            ) {
                val ramFraction = if (state.memory.totalRamBytes > 0) {
                    (state.memory.usedRamBytes.toFloat() / state.memory.totalRamBytes.toFloat()).coerceIn(0f, 1f)
                } else 0f
                val storageFraction = if (state.memory.totalStorageBytes > 0) {
                    (state.memory.usedStorageBytes.toFloat() / state.memory.totalStorageBytes.toFloat()).coerceIn(0f, 1f)
                } else 0f

                UsageBarRow(
                    label = stringResource(R.string.system_ram),
                    detail = "${formatBytes(state.memory.usedRamBytes)} / ${formatBytes(state.memory.totalRamBytes)}",
                    fraction = ramFraction,
                    barColor = instrument.opticCyan
                )
                UsageBarRow(
                    label = stringResource(R.string.system_storage),
                    detail = "${formatBytes(state.memory.usedStorageBytes)} / ${formatBytes(state.memory.totalStorageBytes)}",
                    fraction = storageFraction,
                    barColor = instrument.photonAmber
                )
            }

            // Display & Optics Card
            TelemetrySectionCard(
                title = stringResource(R.string.system_display),
                icon = Icons.Filled.Monitor,
                accentColor = instrument.photonAmber
            ) {
                SpecRow(stringResource(R.string.system_resolution), "${state.display.widthPx} × ${state.display.heightPx} px")
                SpecRow(stringResource(R.string.system_density), "${state.display.densityDpi} dpi")
                SpecRow(stringResource(R.string.system_active_refresh), "${state.display.refreshRateHz.roundToInt()} Hz")
                SpecRow(
                    stringResource(R.string.system_supported_modes),
                    state.display.supportedRefreshRatesHz.joinToString(" / ") { "${it.roundToInt()} Hz" }
                )
                SpecRow(
                    stringResource(R.string.system_hdr_output),
                    if (state.display.hdrSupported) stringResource(R.string.system_hdr_supported)
                    else stringResource(R.string.system_hdr_sdr)
                )
            }

            // SoC & Build Card
            TelemetrySectionCard(
                title = stringResource(R.string.system_architecture),
                icon = Icons.Filled.Smartphone,
                accentColor = MaterialTheme.colorScheme.primary
            ) {
                SpecRow(stringResource(R.string.system_device), state.device.model)
                SpecRow(stringResource(R.string.system_board), "${state.device.board} / ${state.device.hardware}")
                SpecRow(stringResource(R.string.system_cpu), stringResource(R.string.system_cpu_cores, state.device.cpuCores, state.device.abis))
                SpecRow(stringResource(R.string.system_android_release), "${state.device.androidVersion} (API ${state.device.sdkInt})")
                SpecRow(stringResource(R.string.system_security_patch), state.device.securityPatch)
                SpecRow(stringResource(R.string.system_kernel), state.device.kernelVersion)
            }

            // Sensor Inventory Card
            TelemetrySectionCard(
                title = stringResource(R.string.system_sensor_bus, state.sensors.size),
                icon = Icons.Filled.Sensors,
                accentColor = instrument.opticCyan
            ) {
                val visibleSensors = if (state.showAllSensors) state.sensors else state.sensors.take(6)
                if (visibleSensors.isEmpty()) {
                    Text(
                        text = stringResource(R.string.system_no_sensors),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    visibleSensors.forEachIndexed { idx, sensor ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sensor.typeName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${sensor.name} • ${sensor.vendor}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = String.format(Locale.US, "%.2f mA", sensor.powerMa),
                                style = MaterialTheme.typography.labelMedium,
                                color = instrument.opticCyan
                            )
                        }
                    }

                    if (state.sensors.size > 6) {
                        TextButton(
                            onClick = viewModel::toggleShowAllSensors,
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text(
                                if (state.showAllSensors) stringResource(R.string.system_show_less)
                                else stringResource(R.string.system_show_all, state.sensors.size)
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun TelemetrySectionCard(
    title: String,
    icon: ImageVector,
    accentColor: androidx.compose.ui.graphics.Color,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            content()
        }
    }
}

@Composable
private fun TelemetryMiniChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun UsageBarRow(
    label: String,
    detail: String,
    fraction: Float,
    barColor: androidx.compose.ui.graphics.Color
) {
    val instrument = LocalInstrumentColors.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(detail, style = MaterialTheme.typography.labelMedium, color = barColor)
        }
        LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp),
            color = barColor,
            trackColor = instrument.dialTrack,
            strokeCap = StrokeCap.Round
        )
    }
}

@Composable
private fun SpecRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
