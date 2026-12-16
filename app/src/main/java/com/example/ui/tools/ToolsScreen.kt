package com.example.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.hardware.ToneWaveform
import com.example.ui.theme.LocalInstrumentColors
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun ToolsScreen(
    viewModel: ToolsViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        onDispose { viewModel.stopTone() }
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
                text = stringResource(R.string.tools_title),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.secondary
            )

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tool_tab_selector")
            ) {
                val tabs = listOf(
                    ToolTab.RULER to stringResource(R.string.tool_tab_ruler),
                    ToolTab.TONE to stringResource(R.string.tool_tab_tone),
                    ToolTab.CONVERTER to stringResource(R.string.tool_tab_convert)
                )
                tabs.forEachIndexed { idx, (tab, title) ->
                    SegmentedButton(
                        selected = state.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = tabs.size),
                        modifier = Modifier.testTag("tool_tab_${tab.name.lowercase()}")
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
                ToolTab.RULER -> ScreenRulerPane(
                    startFraction = state.caliperStartFraction,
                    endFraction = state.caliperEndFraction,
                    onUpdateCalipers = viewModel::updateCalipers
                )

                ToolTab.TONE -> ToneGeneratorPane(
                    state = state,
                    onTogglePlay = viewModel::toggleTone,
                    onFrequencyChange = viewModel::setFrequency,
                    onGainChange = viewModel::setToneGain,
                    onWaveformSelect = viewModel::setWaveform
                )

                ToolTab.CONVERTER -> UnitConverterPane(
                    state = state,
                    onSelectCategory = viewModel::selectCategory,
                    onInputChange = viewModel::updateConverterInput,
                    onFromChange = viewModel::setFromUnit,
                    onToChange = viewModel::setToUnit,
                    onSwap = viewModel::swapUnits
                )
            }

            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun ScreenRulerPane(
    startFraction: Float,
    endFraction: Float,
    onUpdateCalipers: (Float, Float) -> Unit
) {
    val context = LocalContext.current
    val ydpi = remember { context.resources.displayMetrics.ydpi.coerceAtLeast(160f) }
    val pxPerMm = ydpi / 25.4f
    val pxPerInch = ydpi
    val instrument = LocalInstrumentColors.current
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(
        fontSize = 11.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(430.dp)
            ) {
                val heightPx = with(LocalDensity.current) { maxHeight.toPx() }
                val deltaPx = abs(endFraction - startFraction) * heightPx
                val measuredMm = deltaPx / pxPerMm
                val measuredInch = deltaPx / pxPerInch

                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = String.format(Locale.US, "%.1f mm", measuredMm),
                                style = MaterialTheme.typography.headlineLarge,
                                color = instrument.photonAmber
                            )
                            Text(
                                text = String.format(Locale.US, "%.2f in  •  %.1f cm", measuredInch, measuredMm / 10f),
                                style = MaterialTheme.typography.labelMedium,
                                color = instrument.opticCyan
                            )
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = "${ydpi.roundToInt()} DPI",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small)
                            .pointerInput(startFraction, endFraction) {
                                var draggingStart = true
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        val frac = (offset.y / size.height.toFloat()).coerceIn(0.02f, 0.98f)
                                        draggingStart = abs(frac - startFraction) <= abs(frac - endFraction)
                                    },
                                    onDrag = { change, dragAmount ->
                                        change.consume()
                                        val deltaFrac = dragAmount.y / size.height.toFloat()
                                        if (draggingStart) {
                                            onUpdateCalipers(startFraction + deltaFrac, endFraction)
                                        } else {
                                            onUpdateCalipers(startFraction, endFraction + deltaFrac)
                                        }
                                    }
                                )
                            }
                            .testTag("screen_ruler_canvas")
                    ) {
                        RulerCanvas(
                            pxPerMm = pxPerMm,
                            pxPerInch = pxPerInch,
                            startFraction = startFraction,
                            endFraction = endFraction,
                            textMeasurer = textMeasurer,
                            labelStyle = labelStyle,
                            amber = instrument.photonAmber,
                            cyan = instrument.opticCyan,
                            gridColor = MaterialTheme.colorScheme.outline
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.ruler_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RulerCanvas(
    pxPerMm: Float,
    pxPerInch: Float,
    startFraction: Float,
    endFraction: Float,
    textMeasurer: TextMeasurer,
    labelStyle: TextStyle,
    amber: Color,
    cyan: Color,
    gridColor: Color
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val h = size.height
        val w = size.width

        // Left edge: Metric mm/cm ticks
        val maxMm = (h / pxPerMm).toInt()
        for (mm in 0..maxMm) {
            val y = mm * pxPerMm
            val isCm = mm % 10 == 0
            val isHalfCm = mm % 5 == 0
            val tickLen = when {
                isCm -> 32.dp.toPx()
                isHalfCm -> 20.dp.toPx()
                else -> 11.dp.toPx()
            }
            drawLine(
                color = if (isCm) amber else gridColor,
                start = Offset(0f, y),
                end = Offset(tickLen, y),
                strokeWidth = if (isCm) 2.dp.toPx() else 1.dp.toPx()
            )
            if (isCm && mm > 0 && y < h - 16.dp.toPx()) {
                drawText(
                    textMeasurer = textMeasurer,
                    text = "${mm / 10}cm",
                    topLeft = Offset(tickLen + 6.dp.toPx(), y - 8.dp.toPx()),
                    style = labelStyle
                )
            }
        }

        // Right edge: Imperial 1/8 inch ticks
        val eighthStep = pxPerInch / 8f
        val maxEighths = (h / eighthStep).toInt()
        for (i in 0..maxEighths) {
            val y = i * eighthStep
            val isInch = i % 8 == 0
            val isHalf = i % 4 == 0
            val tickLen = when {
                isInch -> 32.dp.toPx()
                isHalf -> 22.dp.toPx()
                else -> 12.dp.toPx()
            }
            drawLine(
                color = if (isInch) cyan else gridColor,
                start = Offset(w, y),
                end = Offset(w - tickLen, y),
                strokeWidth = if (isInch) 2.dp.toPx() else 1.dp.toPx()
            )
            if (isInch && i > 0 && y < h - 16.dp.toPx()) {
                drawText(
                    textMeasurer = textMeasurer,
                    text = "${i / 8}in",
                    topLeft = Offset(w - tickLen - 34.dp.toPx(), y - 8.dp.toPx()),
                    style = labelStyle
                )
            }
        }

        // Shaded caliper zone
        val y1 = startFraction * h
        val y2 = endFraction * h
        val topY = minOf(y1, y2)
        val botY = maxOf(y1, y2)
        drawRect(
            color = amber.copy(alpha = 0.14f),
            topLeft = Offset(0f, topY),
            size = androidx.compose.ui.geometry.Size(w, (botY - topY).coerceAtLeast(1f))
        )

        listOf(y1, y2).forEach { cy ->
            drawLine(
                color = amber,
                start = Offset(0f, cy),
                end = Offset(w, cy),
                strokeWidth = 2.dp.toPx()
            )
            drawCircle(
                color = amber,
                radius = 7.dp.toPx(),
                center = Offset(w / 2f, cy)
            )
        }
    }
}

@Composable
private fun ToneGeneratorPane(
    state: ToolsUiState,
    onTogglePlay: () -> Unit,
    onFrequencyChange: (Float) -> Unit,
    onGainChange: (Float) -> Unit,
    onWaveformSelect: (ToneWaveform) -> Unit
) {
    val instrument = LocalInstrumentColors.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${state.frequencyHz.roundToInt()} Hz",
                        style = MaterialTheme.typography.displayMedium,
                        color = if (state.isTonePlaying) instrument.photonAmber else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.tone_waveform_label, stringResource(state.waveform.labelRes)),
                        style = MaterialTheme.typography.labelMedium,
                        color = instrument.opticCyan
                    )
                }

                Button(
                    onClick = onTogglePlay,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.isTonePlaying) instrument.crimsonAlert else instrument.photonAmber,
                        contentColor = if (state.isTonePlaying) Color.White else MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("tone_play_button")
                ) {
                    Icon(
                        imageVector = if (state.isTonePlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (state.isTonePlaying) stringResource(R.string.tone_stop)
                        else stringResource(R.string.tone_play)
                    )
                }
            }

            // Oscilloscope waveform preview
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp, vertical = 14.dp)
                ) {
                    val path = Path()
                    val cycles = (2f + (state.frequencyHz / 2500f)).coerceIn(2f, 10f)
                    val amp = (size.height / 2f) * state.toneGain
                    val midY = size.height / 2f
                    val steps = 120
                    for (i in 0..steps) {
                        val t = i / steps.toFloat()
                        val x = t * size.width
                        val phase = t * cycles * 2.0 * PI
                        val yNorm = when (state.waveform) {
                            ToneWaveform.SINE -> sin(phase)
                            ToneWaveform.SQUARE -> if (sin(phase) >= 0) 0.75 else -0.75
                            ToneWaveform.TRIANGLE -> {
                                val p = (t * cycles) % 1f
                                (1.0 - 4.0 * abs(p - 0.5))
                            }
                        }
                        val y = midY - (yNorm * amp).toFloat()
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = if (state.isTonePlaying) instrument.photonAmber else instrument.opticCyan,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToneWaveform.entries.forEach { wave ->
                    FilterChip(
                        selected = state.waveform == wave,
                        onClick = { onWaveformSelect(wave) },
                        label = { Text(stringResource(wave.labelRes)) },
                        leadingIcon = {
                            Icon(Icons.Filled.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.tone_frequency), style = MaterialTheme.typography.labelMedium)
                    Text("20 Hz – 18 kHz", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Slider(
                    value = state.frequencyHz,
                    onValueChange = onFrequencyChange,
                    valueRange = 20f..18000f,
                    colors = SliderDefaults.colors(
                        thumbColor = instrument.photonAmber,
                        activeTrackColor = instrument.photonAmber
                    ),
                    modifier = Modifier.testTag("tone_frequency_slider")
                )
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(listOf(100f, 165f, 440f, 1000f, 4000f, 12000f)) { presetHz ->
                    FilterChip(
                        selected = abs(state.frequencyHz - presetHz) < 5f,
                        onClick = { onFrequencyChange(presetHz) },
                        label = { Text("${presetHz.roundToInt()} Hz") }
                    )
                }
            }

            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(stringResource(R.string.tone_gain), style = MaterialTheme.typography.labelMedium)
                    Text("${(state.toneGain * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                }
                Slider(
                    value = state.toneGain,
                    onValueChange = onGainChange,
                    valueRange = 0.05f..1f
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnitConverterPane(
    state: ToolsUiState,
    onSelectCategory: (UnitCategory) -> Unit,
    onInputChange: (String) -> Unit,
    onFromChange: (Int) -> Unit,
    onToChange: (Int) -> Unit,
    onSwap: () -> Unit
) {
    val units = UnitConverter.unitsFor(state.converterCategory)
    val fromUnit = units.getOrElse(state.fromUnitIndex) { units.first() }
    val toUnit = units.getOrElse(state.toUnitIndex) { units.last() }
    val instrument = LocalInstrumentColors.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(UnitCategory.entries) { category ->
                    FilterChip(
                        selected = state.converterCategory == category,
                        onClick = { onSelectCategory(category) },
                        label = { Text(stringResource(category.labelRes)) }
                    )
                }
            }

            OutlinedTextField(
                value = state.converterInput,
                onValueChange = onInputChange,
                label = { Text(stringResource(R.string.converter_value_label, stringResource(fromUnit.nameRes))) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("converter_value_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                UnitDropdown(
                    label = stringResource(R.string.converter_from),
                    units = units,
                    selectedIndex = state.fromUnitIndex,
                    onSelect = onFromChange,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onSwap,
                    modifier = Modifier.testTag("converter_swap_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.SwapVert,
                        contentDescription = stringResource(R.string.converter_swap_cd),
                        tint = instrument.opticCyan
                    )
                }
                UnitDropdown(
                    label = stringResource(R.string.converter_to),
                    units = units,
                    selectedIndex = state.toUnitIndex,
                    onSelect = onToChange,
                    modifier = Modifier.weight(1f)
                )
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(
                            R.string.converter_result_label,
                            stringResource(toUnit.nameRes).uppercase()
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${state.converterResult} ${toUnit.symbol}",
                        style = MaterialTheme.typography.headlineLarge,
                        color = instrument.photonAmber,
                        modifier = Modifier.testTag("converter_result_text")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnitDropdown(
    label: String,
    units: List<UnitDef>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = units.getOrElse(selectedIndex) { units.first() }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = !expanded },
        modifier = modifier
    ) {
        OutlinedTextField(
            value = "${selected.symbol} (${stringResource(selected.nameRes)})",
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            singleLine = true,
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth()
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            units.forEachIndexed { idx, unit ->
                DropdownMenuItem(
                    text = { Text("${unit.symbol} — ${stringResource(unit.nameRes)}") },
                    onClick = {
                        onSelect(idx)
                        expanded = false
                    }
                )
            }
        }
    }
}
