package com.example.ui.command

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Monitor
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.example.data.hardware.BatteryTelemetry
import com.example.data.hardware.DeviceSpecTelemetry
import com.example.data.hardware.DisplayTelemetry
import com.example.data.hardware.NetworkSnapshot
import com.example.data.privileged.PrivilegeTier
import com.example.ui.theme.LocalInstrumentColors
import java.util.Locale

@Composable
fun CommandCenterScreen(
    state: CommandCenterUiState,
    allTools: List<ToolCatalogItem>,
    battery: BatteryTelemetry,
    display: DisplayTelemetry,
    device: DeviceSpecTelemetry,
    network: NetworkSnapshot,
    isTorchActive: Boolean,
    onSearchChange: (String) -> Unit,
    onOpenTool: (ToolCatalogItem) -> Unit,
    onToggleTorch: () -> Unit,
    onOpenCleanLink: () -> Unit,
    onOpenOledTest: () -> Unit,
    onApplySnappy: () -> Unit,
    onDryRunSnappy: () -> Unit,
    onApplyBattery: () -> Unit,
    onDryRunBattery: () -> Unit,
    onSavePins: (List<String>) -> Unit,
    onPrivilegePillClick: () -> Unit,
    onRunDryRunCommand: (String) -> Unit,
    onDismissDryRun: () -> Unit,
    modifier: Modifier = Modifier
) {
    val instrument = LocalInstrumentColors.current
    var showPinEditor by remember { mutableStateOf(false) }

    val privColor = when (state.privilege.tier) {
        PrivilegeTier.ROOT_READY, PrivilegeTier.SHIZUKU_READY -> instrument.emeraldLock
        PrivilegeTier.SHIZUKU_PERMISSION_REQUIRED -> instrument.photonAmber
        PrivilegeTier.STANDARD -> MaterialTheme.colorScheme.secondary
    }
    val privLabel = when (state.privilege.tier) {
        PrivilegeTier.ROOT_READY -> stringResource(R.string.cmd_status_root)
        PrivilegeTier.SHIZUKU_READY -> stringResource(R.string.cmd_status_shizuku)
        PrivilegeTier.SHIZUKU_PERMISSION_REQUIRED -> stringResource(R.string.cmd_status_shizuku_perm)
        PrivilegeTier.STANDARD -> stringResource(R.string.cmd_status_standard)
    }

    val maskedModel = if (state.demoMaskEnabled) "Demo Device" else device.model
    val maskedHw = if (state.demoMaskEnabled) "Generic SoC" else device.hardware.uppercase(Locale.US)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 620.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header Subtitle
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.cmd_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "$maskedModel • $maskedHw • v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Search Bar
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("command_search_input"),
                placeholder = { Text(stringResource(R.string.cmd_search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.cmd_dry_run_close))
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.large
            )

            // Filtered Search Results when user types
            if (state.searchQuery.isNotBlank()) {
                val query = state.searchQuery.trim().lowercase(Locale.getDefault())
                val matches = allTools.filter { tool ->
                    val title = stringResource(tool.titleRes).lowercase(Locale.getDefault())
                    val sub = stringResource(tool.subtitleRes).lowercase(Locale.getDefault())
                    title.contains(query) || sub.contains(query)
                }
                Text(
                    text = stringResource(R.string.cmd_search_results),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (matches.isEmpty()) {
                    Text(
                        text = stringResource(R.string.cmd_no_search_results),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        matches.forEach { item ->
                            ToolShortcutRow(item = item, onClick = { onOpenTool(item) })
                        }
                    }
                }
            } else {
                // Live Device & Privilege Status Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "$maskedModel • $maskedHw",
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = String.format(
                                    Locale.US,
                                    "%d%% • %.1f°C • %dHz • %s",
                                    battery.levelPercent,
                                    battery.temperatureCelsius,
                                    display.refreshRateHz.toInt(),
                                    network.transportType
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            onClick = onPrivilegePillClick,
                            shape = MaterialTheme.shapes.large,
                            color = privColor.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, privColor),
                            modifier = Modifier.testTag("privilege_status_pill")
                        ) {
                            Text(
                                text = privLabel,
                                style = MaterialTheme.typography.labelMedium,
                                color = privColor,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                // 4 Quick Action Chips Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickChip(
                        icon = Icons.Filled.FlashlightOn,
                        label = stringResource(R.string.cmd_quick_torch),
                        active = isTorchActive,
                        onClick = onToggleTorch,
                        modifier = Modifier.weight(1f).testTag("quick_chip_torch")
                    )
                    QuickChip(
                        icon = Icons.Filled.Speed,
                        label = stringResource(R.string.cmd_quick_speed),
                        active = false,
                        onClick = onApplySnappy,
                        modifier = Modifier.weight(1f).testTag("quick_chip_speed")
                    )
                    QuickChip(
                        icon = Icons.Filled.Link,
                        label = stringResource(R.string.cmd_quick_cleanlink),
                        active = false,
                        onClick = onOpenCleanLink,
                        modifier = Modifier.weight(1f).testTag("quick_chip_cleanlink")
                    )
                    QuickChip(
                        icon = Icons.Filled.Monitor,
                        label = stringResource(R.string.cmd_quick_oled),
                        active = false,
                        onClick = onOpenOledTest,
                        modifier = Modifier.weight(1f).testTag("quick_chip_oled")
                    )
                }

                // Preset Cards Row (Snappy Setup + Battery Saver)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PresetCard(
                        title = stringResource(R.string.cmd_preset_snappy_title),
                        subtitle = stringResource(R.string.cmd_preset_snappy_desc),
                        onApply = onApplySnappy,
                        onDryRun = onDryRunSnappy,
                        modifier = Modifier.weight(1f)
                    )
                    PresetCard(
                        title = stringResource(R.string.cmd_preset_battery_title),
                        subtitle = stringResource(R.string.cmd_preset_battery_desc),
                        onApply = onApplyBattery,
                        onDryRun = null,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Pinned Favorites Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.cmd_pinned_favorites),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(
                        onClick = { showPinEditor = true },
                        modifier = Modifier.testTag("edit_pins_button")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.cmd_edit_pins))
                    }
                }

                // 2x2 Grid of Pinned Favorites
                val pinnedItems = state.pinnedToolIds.mapNotNull { id -> allTools.find { it.id == id } }
                    .ifEmpty { allTools.take(4) }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    pinnedItems.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { tool ->
                                PinnedToolCard(
                                    tool = tool,
                                    onClick = { onOpenTool(tool) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPinEditor) {
        EditPinsDialog(
            allTools = allTools,
            initialSelectedIds = state.pinnedToolIds,
            onDismiss = { showPinEditor = false },
            onSave = { selected ->
                onSavePins(selected)
                showPinEditor = false
            }
        )
    }

    val previewCmd = state.dryRunCommand
    if (previewCmd != null) {
        AlertDialog(
            onDismissRequest = onDismissDryRun,
            title = { Text(state.dryRunTitle ?: stringResource(R.string.cmd_dry_run_dialog_title)) },
            text = {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = previewCmd,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onRunDryRunCommand(previewCmd)
                    onDismissDryRun()
                }) {
                    Text(stringResource(R.string.cmd_dry_run_run_now))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissDryRun) {
                    Text(stringResource(R.string.cmd_dry_run_close))
                }
            }
        )
    }
}

@Composable
private fun QuickChip(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val container = if (active) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val borderColor = if (active) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    Surface(
        onClick = onClick,
        modifier = modifier.height(74.dp),
        shape = MaterialTheme.shapes.medium,
        color = container,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PresetCard(
    title: String,
    subtitle: String,
    onApply: () -> Unit,
    onDryRun: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = onApply,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(stringResource(R.string.cmd_action_apply), maxLines = 1)
                }
                if (onDryRun != null) {
                    OutlinedButton(onClick = onDryRun) {
                        Text(stringResource(R.string.cmd_action_dry_run), maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun PinnedToolCard(
    tool: ToolCatalogItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier.testTag("pinned_${tool.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = toolIcon(tool.id),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = stringResource(tool.titleRes),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stringResource(tool.subtitleRes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ToolShortcutRow(
    item: ToolCatalogItem,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = toolIcon(item.id),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(item.titleRes), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(item.subtitleRes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EditPinsDialog(
    allTools: List<ToolCatalogItem>,
    initialSelectedIds: List<String>,
    onDismiss: () -> Unit,
    onSave: (List<String>) -> Unit
) {
    val selected = remember { mutableStateListOf<String>().apply { addAll(initialSelectedIds) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.cmd_edit_pins_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                allTools.forEach { tool ->
                    val checked = tool.id in selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (checked) {
                                    if (selected.size > 1) selected.remove(tool.id)
                                } else if (selected.size < 4) {
                                    selected.add(tool.id)
                                }
                            }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(tool.titleRes),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(selected.toList()) }) {
                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.cmd_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cmd_dry_run_close))
            }
        }
    )
}

private fun toolIcon(id: String): ImageVector = when (id) {
    "light_studio" -> Icons.Filled.FlashlightOn
    "sensors_db" -> Icons.Filled.Explore
    "field_tools" -> Icons.Filled.Build
    "media_scrubber" -> Icons.Filled.CleaningServices
    "cleanlink_qr" -> Icons.Filled.Link
    "crypto_totp" -> Icons.Filled.Lock
    "system_telemetry" -> Icons.Filled.Memory
    "oled_net_lab" -> Icons.Filled.Bolt
    "shizuku_root" -> Icons.Filled.Terminal
    else -> Icons.Filled.Security
}
