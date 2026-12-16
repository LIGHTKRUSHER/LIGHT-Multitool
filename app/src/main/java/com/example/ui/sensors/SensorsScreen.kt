package com.example.ui.sensors

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SensorsOff
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.LocalInstrumentColors
import java.util.Locale
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun SensorsScreen(
    viewModel: SensorsViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        viewModel.startSensors()
        onDispose { viewModel.stopSensors() }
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = stringResource(R.string.sensors_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary
            )

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sensor_tab_selector")
            ) {
                val tabs = listOf(
                    SensorTab.LUX to stringResource(R.string.sensor_tab_lux),
                    SensorTab.LEVEL to stringResource(R.string.sensor_tab_level),
                    SensorTab.COMPASS to stringResource(R.string.sensor_tab_compass)
                )
                tabs.forEachIndexed { idx, (tab, title) ->
                    SegmentedButton(
                        selected = state.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                        modifier = Modifier.testTag("sensor_tab_${tab.name.lowercase()}")
                    ) {
                        Text(
                            text = title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            when (state.activeTab) {
                SensorTab.LUX -> LuxMeterPane(
                    state = state,
                    onReset = viewModel::resetLuxStats
                )

                SensorTab.LEVEL -> SpiritLevelPane(
                    state = state,
                    onZero = viewModel::zeroLevel,
                    onReset = viewModel::resetLevelOffset
                )

                SensorTab.COMPASS -> CompassPane(
                    state = state,
                    onToggleLock = viewModel::toggleBearingLock
                )
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun LuxMeterPane(
    state: SensorsUiState,
    onReset: () -> Unit
) {
    val instrument = LocalInstrumentColors.current

    if (!state.hasLightSensor) {
        SensorUnavailableCard(
            title = stringResource(R.string.sensor_tab_lux),
            message = stringResource(R.string.lux_unavailable)
        )
        return
    }

    val lux = state.currentLux ?: 0f
    val logProgress = (ln((lux + 1f).toDouble()) / ln(10001.0)).toFloat().coerceIn(0f, 1f)
    val environmentLabel = stringResource(
        when {
            lux < 10f -> R.string.lux_env_night
            lux < 50f -> R.string.lux_env_dim
            lux < 250f -> R.string.lux_env_living
            lux < 600f -> R.string.lux_env_office
            lux < 2000f -> R.string.lux_env_overcast
            lux < 12000f -> R.string.lux_env_shade
            else -> R.string.lux_env_sun
        }
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(210.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokeWidth = 14.dp.toPx()
                    val pad = strokeWidth / 2f + 8.dp.toPx()
                    val arcSize = Size(size.width - pad * 2, size.height - pad * 2)
                    val topLeft = Offset(pad, pad)

                    drawArc(
                        color = instrument.dialTrack,
                        startAngle = 135f,
                        sweepAngle = 270f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )

                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                instrument.opticCyan,
                                instrument.photonAmber,
                                instrument.photonAmberGlow
                            )
                        ),
                        startAngle = 135f,
                        sweepAngle = 270f * logProgress,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Filled.WbSunny,
                        contentDescription = null,
                        tint = instrument.photonAmber,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (lux >= 100f) lux.roundToInt().toString() else String.format(Locale.US, "%.1f", lux),
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.lux_unit_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Surface(
                color = instrument.photonAmber.copy(alpha = 0.14f),
                shape = MaterialTheme.shapes.small
            ) {
                Text(
                    text = environmentLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = instrument.photonAmber,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricStatBox(stringResource(R.string.lux_stat_min), state.minLux?.roundToInt()?.toString() ?: "—", Modifier.weight(1f))
                MetricStatBox(stringResource(R.string.lux_stat_avg), state.avgLux?.roundToInt()?.toString() ?: "—", Modifier.weight(1f))
                MetricStatBox(stringResource(R.string.lux_stat_max), state.maxLux?.roundToInt()?.toString() ?: "—", Modifier.weight(1f))
            }

            // Live Waveform Graph
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp)
                ) {
                    val pts = state.luxHistory
                    if (pts.size < 2) return@Canvas
                    val maxVal = (pts.maxOrNull() ?: 100f).coerceAtLeast(10f)
                    val stepX = size.width / (pts.size - 1).coerceAtLeast(1)

                    val linePath = Path()
                    val fillPath = Path()
                    pts.forEachIndexed { idx, value ->
                        val x = idx * stepX
                        val y = size.height - (value / maxVal).coerceIn(0f, 1f) * size.height
                        if (idx == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, size.height)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(size.width, size.height)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                instrument.opticCyan.copy(alpha = 0.35f),
                                Color.Transparent
                            )
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = instrument.opticCyan,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = state.lightSensorName.ifEmpty { stringResource(R.string.lux_sensor_default) },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                FilledTonalButton(
                    onClick = onReset,
                    modifier = Modifier.testTag("lux_reset_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.lux_reset))
                }
            }
        }
    }
}

@Composable
private fun SpiritLevelPane(
    state: SensorsUiState,
    onZero: () -> Unit,
    onReset: () -> Unit
) {
    val instrument = LocalInstrumentColors.current
    val haptic = LocalHapticFeedback.current

    if (!state.hasAccelerometer) {
        SensorUnavailableCard(
            title = stringResource(R.string.sensor_tab_level),
            message = stringResource(R.string.level_unavailable)
        )
        return
    }

    val pitch = state.calibratedPitchDeg
    val roll = state.calibratedRollDeg
    val locked = state.isLevelLocked

    var wasLocked by remember { mutableStateOf(false) }
    LaunchedEffect(locked) {
        if (locked && !wasLocked) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        wasLocked = locked
    }

    val accent = if (locked) instrument.emeraldLock else instrument.photonAmber

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (locked) instrument.emeraldLock.copy(alpha = 0.6f) else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Horizontal X Tube
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
            ) {
                val r = size.height / 2f
                drawRoundRect(
                    color = instrument.dialTrack,
                    cornerRadius = CornerRadius(r, r)
                )
                val centerX = size.width / 2f
                val bubbleX = (centerX + (roll / 45f).coerceIn(-1f, 1f) * (size.width / 2f - r))
                drawCircle(
                    color = accent,
                    radius = r * 0.72f,
                    center = Offset(bubbleX, size.height / 2f)
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.4f),
                    start = Offset(centerX - 14.dp.toPx(), 4.dp.toPx()),
                    end = Offset(centerX - 14.dp.toPx(), size.height - 4.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx()
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.4f),
                    start = Offset(centerX + 14.dp.toPx(), 4.dp.toPx()),
                    end = Offset(centerX + 14.dp.toPx(), size.height - 4.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx()
                )
            }

            // 2D Bullseye Level
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.74f)
                    .aspectRatio(1f),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.minDimension / 2f - 8.dp.toPx()

                    drawCircle(
                        color = instrument.dialTrack,
                        radius = radius,
                        center = center
                    )
                    listOf(0.30f, 0.62f, 0.96f).forEach { frac ->
                        drawCircle(
                            color = instrument.gridLine.copy(alpha = 0.9f),
                            radius = radius * frac,
                            center = center,
                            style = Stroke(width = 1.5.dp.toPx())
                        )
                    }
                    // Crosshairs
                    drawLine(
                        color = instrument.gridLine,
                        start = Offset(center.x - radius, center.y),
                        end = Offset(center.x + radius, center.y),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawLine(
                        color = instrument.gridLine,
                        start = Offset(center.x, center.y - radius),
                        end = Offset(center.x, center.y + radius),
                        strokeWidth = 1.dp.toPx()
                    )

                    val maxTilt = 35f
                    val dx = (roll / maxTilt).coerceIn(-1f, 1f) * (radius * 0.78f)
                    val dy = (-pitch / maxTilt).coerceIn(-1f, 1f) * (radius * 0.78f)
                    val bubbleCenter = Offset(center.x + dx, center.y + dy)

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accent,
                                accent.copy(alpha = 0.35f)
                            ),
                            center = bubbleCenter,
                            radius = 24.dp.toPx()
                        ),
                        radius = 22.dp.toPx(),
                        center = bubbleCenter
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.6f),
                        radius = 22.dp.toPx(),
                        center = bubbleCenter,
                        style = Stroke(width = 1.5.dp.toPx())
                    )
                }
            }

            if (locked) {
                Surface(
                    color = instrument.emeraldLock.copy(alpha = 0.16f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = stringResource(R.string.level_locked),
                        style = MaterialTheme.typography.labelLarge,
                        color = instrument.emeraldLock,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricStatBox(stringResource(R.string.level_pitch), String.format(Locale.US, "%+.1f°", pitch), Modifier.weight(1f))
                MetricStatBox(stringResource(R.string.level_roll), String.format(Locale.US, "%+.1f°", roll), Modifier.weight(1f))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onZero,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("level_zero_button")
                ) {
                    Icon(Icons.Filled.Straighten, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.level_zero))
                }
                OutlinedButton(
                    onClick = onReset,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("level_reset_button")
                ) {
                    Text(stringResource(R.string.level_reset))
                }
            }
        }
    }
}

@Composable
private fun CompassPane(
    state: SensorsUiState,
    onToggleLock: () -> Unit
) {
    val instrument = LocalInstrumentColors.current

    if (!state.hasCompass) {
        SensorUnavailableCard(
            title = stringResource(R.string.sensor_tab_compass),
            message = stringResource(R.string.compass_unavailable)
        )
        return
    }

    val azimuth = state.azimuthDeg ?: 0f
    val cardinal = stringResource(
        when (((azimuth + 22.5f) / 45f).toInt() % 8) {
            0 -> R.string.cardinal_n
            1 -> R.string.cardinal_ne
            2 -> R.string.cardinal_e
            3 -> R.string.cardinal_se
            4 -> R.string.cardinal_s
            5 -> R.string.cardinal_sw
            6 -> R.string.cardinal_w
            else -> R.string.cardinal_nw
        }
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${azimuth.roundToInt()}° $cardinal",
                        style = MaterialTheme.typography.displayMedium,
                        color = instrument.opticCyan
                    )
                    Text(
                        text = state.magneticFieldMicroTesla?.let {
                            stringResource(R.string.compass_flux, it)
                        } ?: stringResource(R.string.compass_magnetic_heading),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FilledTonalButton(
                    onClick = onToggleLock,
                    modifier = Modifier.testTag("compass_lock_button")
                ) {
                    Icon(
                        imageVector = if (state.lockedBearingDeg != null) Icons.Filled.Lock else Icons.Filled.LockOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (state.lockedBearingDeg != null) stringResource(R.string.compass_clear_bearing)
                        else stringResource(R.string.compass_lock_bearing)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth(0.78f)
                    .aspectRatio(1f),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val radius = size.minDimension / 2f - 12.dp.toPx()

                    drawCircle(
                        color = instrument.dialTrack,
                        radius = radius,
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )

                    // Fixed top lubber triangle
                    val lubber = Path().apply {
                        moveTo(center.x, center.y - radius - 8.dp.toPx())
                        lineTo(center.x - 8.dp.toPx(), center.y - radius + 6.dp.toPx())
                        lineTo(center.x + 8.dp.toPx(), center.y - radius + 6.dp.toPx())
                        close()
                    }
                    drawPath(lubber, color = instrument.photonAmber)

                    // Rotating compass rose
                    rotate(degrees = -azimuth, pivot = center) {
                        for (deg in 0 until 360 step 5) {
                            val isMajor = deg % 30 == 0
                            val isNorth = deg == 0
                            val rad = Math.toRadians((deg - 90).toDouble())
                            val inner = radius * if (isMajor) 0.80f else 0.90f
                            val outer = radius * 0.98f
                            drawLine(
                                color = when {
                                    isNorth -> instrument.crimsonAlert
                                    isMajor -> Color.White.copy(alpha = 0.85f)
                                    else -> instrument.gridLine
                                },
                                start = Offset(
                                    center.x + (inner * cos(rad)).toFloat(),
                                    center.y + (inner * sin(rad)).toFloat()
                                ),
                                end = Offset(
                                    center.x + (outer * cos(rad)).toFloat(),
                                    center.y + (outer * sin(rad)).toFloat()
                                ),
                                strokeWidth = if (isNorth) 3.dp.toPx() else if (isMajor) 2.dp.toPx() else 1.dp.toPx()
                            )
                        }

                        // North needle pointer
                        val needle = Path().apply {
                            moveTo(center.x, center.y - radius * 0.65f)
                            lineTo(center.x - 10.dp.toPx(), center.y)
                            lineTo(center.x + 10.dp.toPx(), center.y)
                            close()
                        }
                        drawPath(needle, color = instrument.crimsonAlert)

                        val southNeedle = Path().apply {
                            moveTo(center.x, center.y + radius * 0.65f)
                            lineTo(center.x - 10.dp.toPx(), center.y)
                            lineTo(center.x + 10.dp.toPx(), center.y)
                            close()
                        }
                        drawPath(southNeedle, color = Color.White.copy(alpha = 0.45f))

                        // Locked target bearing marker
                        state.lockedBearingDeg?.let { lockedDeg ->
                            val rad = Math.toRadians((lockedDeg - 90).toDouble())
                            val markerPos = Offset(
                                center.x + (radius * 0.76f * cos(rad)).toFloat(),
                                center.y + (radius * 0.76f * sin(rad)).toFloat()
                            )
                            drawCircle(
                                color = instrument.opticCyan,
                                radius = 7.dp.toPx(),
                                center = markerPos
                            )
                        }
                    }

                    drawCircle(
                        color = instrument.opticCyan,
                        radius = 6.dp.toPx(),
                        center = center
                    )
                }
            }

            state.lockedBearingDeg?.let { locked ->
                Surface(
                    color = instrument.opticCyan.copy(alpha = 0.14f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = stringResource(R.string.compass_locked_target, locked.roundToInt()),
                        style = MaterialTheme.typography.labelLarge,
                        color = instrument.opticCyan,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricStatBox(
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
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
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun SensorUnavailableCard(
    title: String,
    message: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.SensorsOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp)
            )
            Text(text = title, style = MaterialTheme.typography.titleLarge)
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
