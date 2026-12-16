package com.example.ui.daily

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.command.DailySubTab
import com.example.ui.light.LightStudioScreen
import com.example.ui.light.LightViewModel
import com.example.ui.sensors.SensorsScreen
import com.example.ui.sensors.SensorsViewModel
import com.example.ui.theme.LocalInstrumentColors
import com.example.ui.tools.ToolsScreen
import com.example.ui.tools.ToolsViewModel
import java.util.Locale

@Composable
fun DailyFieldHubScreen(
    selectedSubTab: DailySubTab,
    onSelectSubTab: (DailySubTab) -> Unit,
    lightViewModel: LightViewModel,
    sensorsViewModel: SensorsViewModel,
    toolsViewModel: ToolsViewModel,
    dailyFieldViewModel: DailyFieldViewModel,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val dailyState by dailyFieldViewModel.uiState.collectAsStateWithLifecycle()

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
                selected = selectedSubTab == DailySubTab.LIGHT,
                onClick = { onSelectSubTab(DailySubTab.LIGHT) },
                text = { Text(stringResource(R.string.subtab_light)) }
            )
            Tab(
                selected = selectedSubTab == DailySubTab.SENSORS_DB,
                onClick = { onSelectSubTab(DailySubTab.SENSORS_DB) },
                text = { Text(stringResource(R.string.subtab_sensors_db)) }
            )
            Tab(
                selected = selectedSubTab == DailySubTab.FIELD_TOOLS,
                onClick = { onSelectSubTab(DailySubTab.FIELD_TOOLS) },
                text = { Text(stringResource(R.string.subtab_field_tools)) }
            )
            Tab(
                selected = selectedSubTab == DailySubTab.PRIVACY_CRYPTO,
                onClick = { onSelectSubTab(DailySubTab.PRIVACY_CRYPTO) },
                text = { Text(stringResource(R.string.subtab_privacy_crypto)) }
            )
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when (selectedSubTab) {
                DailySubTab.LIGHT -> {
                    LightStudioScreen(viewModel = lightViewModel)
                }
                DailySubTab.SENSORS_DB -> {
                    SensorsAndSoundSection(
                        sensorsViewModel = sensorsViewModel,
                        dailyState = dailyState,
                        dailyFieldViewModel = dailyFieldViewModel
                    )
                }
                DailySubTab.FIELD_TOOLS -> {
                    ToolsScreen(viewModel = toolsViewModel)
                }
                DailySubTab.PRIVACY_CRYPTO -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                    ) {
                        PrivacyCryptoSection(
                            state = dailyState,
                            viewModel = dailyFieldViewModel,
                            onShowMessage = onShowMessage
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SensorsAndSoundSection(
    sensorsViewModel: SensorsViewModel,
    dailyState: DailyFieldUiState,
    dailyFieldViewModel: DailyFieldViewModel
) {
    var modeIndex by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    val instrument = LocalInstrumentColors.current
    var micDenied by remember { mutableStateOf(false) }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        micDenied = !granted
        if (granted) {
            dailyFieldViewModel.startSoundMeter()
        }
    }

    DisposableEffect(Unit) {
        onDispose { dailyFieldViewModel.stopSoundMeter() }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            SegmentedButton(
                selected = modeIndex == 0,
                onClick = { modeIndex = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
            ) {
                Text(stringResource(R.string.sensors_mode_motion))
            }
            SegmentedButton(
                selected = modeIndex == 1,
                onClick = { modeIndex = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
            ) {
                Text(stringResource(R.string.sensors_mode_sound_timer))
            }
        }

        if (modeIndex == 0) {
            SensorsScreen(viewModel = sensorsViewModel, modifier = Modifier.weight(1f))
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 600.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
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
                                    Icon(Icons.Filled.GraphicEq, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Text(stringResource(R.string.sound_meter_title), style = MaterialTheme.typography.titleMedium)
                                }
                                Button(
                                    onClick = {
                                        if (dailyState.isSoundMeterActive) {
                                            dailyFieldViewModel.stopSoundMeter()
                                        } else {
                                            val granted = ContextCompat.checkSelfPermission(
                                                context,
                                                Manifest.permission.RECORD_AUDIO
                                            ) == PackageManager.PERMISSION_GRANTED
                                            if (granted) {
                                                dailyFieldViewModel.startSoundMeter()
                                            } else {
                                                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                            }
                                        }
                                    },
                                    modifier = Modifier.testTag("sound_meter_toggle")
                                ) {
                                    Text(
                                        if (dailyState.isSoundMeterActive) stringResource(R.string.sound_meter_stop)
                                        else stringResource(R.string.sound_meter_start)
                                    )
                                }
                            }

                            if (micDenied) {
                                Text(
                                    text = stringResource(R.string.sound_meter_denied),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = instrument.crimsonAlert
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = String.format(Locale.US, "%.1f dB", dailyState.currentDb),
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = instrument.emeraldLock
                                    )
                                    Text(
                                        text = stringResource(R.string.sound_meter_peak, dailyState.peakDb),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { ((dailyState.currentDb - 20f) / 95f).coerceIn(0f, 1f) },
                                    modifier = Modifier.fillMaxWidth(),
                                    strokeCap = StrokeCap.Round
                                )
                            }
                        }
                    }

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
                                Icon(Icons.Filled.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                Text(stringResource(R.string.stopwatch_title), style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = formatElapsedMs(dailyState.stopwatchElapsedMs),
                                style = MaterialTheme.typography.headlineMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = dailyFieldViewModel::toggleStopwatch,
                                    modifier = Modifier.weight(1f).testTag("stopwatch_start_pause")
                                ) {
                                    Text(
                                        if (dailyState.stopwatchRunning) stringResource(R.string.stopwatch_pause)
                                        else stringResource(R.string.stopwatch_start)
                                    )
                                }
                                OutlinedButton(
                                    onClick = dailyFieldViewModel::lapStopwatch,
                                    enabled = dailyState.stopwatchElapsedMs > 0L
                                ) {
                                    Text(stringResource(R.string.stopwatch_lap))
                                }
                                OutlinedButton(
                                    onClick = dailyFieldViewModel::resetStopwatch,
                                    enabled = dailyState.stopwatchElapsedMs > 0L
                                ) {
                                    Text(stringResource(R.string.stopwatch_reset))
                                }
                            }
                            if (dailyState.lapsMs.isNotEmpty()) {
                                dailyState.lapsMs.take(6).forEachIndexed { idx, lap ->
                                    Text(
                                        text = "#${dailyState.lapsMs.size - idx} — ${formatElapsedMs(lap)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatElapsedMs(ms: Long): String {
    val totalSec = ms / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    val tenths = (ms % 1000L) / 10L
    return String.format(Locale.US, "%02d:%02d.%02d", mins, secs, tenths)
}
