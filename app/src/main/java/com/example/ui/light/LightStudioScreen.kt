package com.example.ui.light

import android.app.Activity
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Sos
import androidx.compose.material.icons.filled.Tungsten
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.theme.LocalInstrumentColors
import kotlin.math.roundToInt

@Composable
fun LightStudioScreen(
    viewModel: LightViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val haptic = LocalHapticFeedback.current
    val instrument = LocalInstrumentColors.current

    val showScreenPulse = state.isMasterActive &&
        state.isSignalLit &&
        state.syncScreenWithSignal &&
        (state.mode != LightMode.TORCH || !state.hardware.hasFlash)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.widthIn(max = 600.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                OpticHeroHeader(
                    hasFlash = state.hardware.hasFlash,
                    isActive = state.isMasterActive,
                    isSignalLit = state.isSignalLit
                )

                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("light_mode_selector")
                ) {
                    val modes = listOf(
                        LightMode.TORCH to stringResource(R.string.light_mode_torch),
                        LightMode.STROBE to stringResource(R.string.light_mode_strobe),
                        LightMode.MORSE to stringResource(R.string.light_mode_morse)
                    )
                    modes.forEachIndexed { index, (mode, label) ->
                        SegmentedButton(
                            selected = state.mode == mode,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                viewModel.selectMode(mode)
                            },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size),
                            modifier = Modifier.testTag("light_mode_${mode.name.lowercase()}")
                        ) {
                            Text(
                                text = label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Primary Tactical Emitter Button
                EmitterPowerDial(
                    isMasterActive = state.isMasterActive,
                    isLit = state.isSignalLit,
                    mode = state.mode,
                    onToggle = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        viewModel.toggleMasterPower()
                    }
                )

                // Contextual Mode Panel
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        when (state.mode) {
                            LightMode.TORCH -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = stringResource(R.string.light_led_output_control),
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = if (state.hardware.supportsStrengthControl) {
                                                stringResource(
                                                    R.string.light_led_level,
                                                    state.torchStrength,
                                                    state.hardware.maxStrengthLevel
                                                )
                                            } else if (state.hardware.hasFlash) {
                                                stringResource(R.string.light_led_single_stage)
                                            } else {
                                                stringResource(R.string.light_led_screen_fallback)
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = if (state.isMasterActive) Icons.Filled.FlashlightOn else Icons.Filled.FlashlightOff,
                                        contentDescription = null,
                                        tint = if (state.isMasterActive) instrument.photonAmber else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                if (state.hardware.supportsStrengthControl) {
                                    Slider(
                                        value = state.torchStrength.toFloat(),
                                        onValueChange = { viewModel.setTorchStrength(it.roundToInt()) },
                                        valueRange = 1f..state.hardware.maxStrengthLevel.toFloat(),
                                        steps = (state.hardware.maxStrengthLevel - 2).coerceAtLeast(0),
                                        colors = SliderDefaults.colors(
                                            thumbColor = instrument.photonAmber,
                                            activeTrackColor = instrument.photonAmber
                                        ),
                                        modifier = Modifier.testTag("torch_strength_slider")
                                    )
                                }
                            }

                            LightMode.STROBE -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.light_strobe_freq),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = "${state.strobeHz.roundToInt()} Hz",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = instrument.photonAmber
                                    )
                                }
                                Slider(
                                    value = state.strobeHz,
                                    onValueChange = { viewModel.setStrobeHz(it) },
                                    valueRange = 1f..20f,
                                    colors = SliderDefaults.colors(
                                        thumbColor = instrument.photonAmber,
                                        activeTrackColor = instrument.photonAmber
                                    ),
                                    modifier = Modifier.testTag("strobe_hz_slider")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = stringResource(R.string.light_screen_sync),
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Switch(
                                        checked = state.syncScreenWithSignal,
                                        onCheckedChange = { viewModel.setSyncScreen(it) },
                                        modifier = Modifier.testTag("strobe_screen_sync_switch")
                                    )
                                }
                            }

                            LightMode.MORSE -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilledTonalButton(
                                        onClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            viewModel.triggerQuickSos()
                                        },
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = instrument.crimsonAlert.copy(alpha = 0.18f),
                                            contentColor = instrument.crimsonAlert
                                        ),
                                        modifier = Modifier.testTag("sos_quick_button")
                                    ) {
                                        Icon(Icons.Filled.Sos, contentDescription = null)
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.light_morse_sos))
                                    }

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.End
                                    ) {
                                        Text(
                                            text = stringResource(R.string.light_morse_loop),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Switch(
                                            checked = state.morseRepeat,
                                            onCheckedChange = { viewModel.setMorseRepeat(it) }
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = state.morseInput,
                                    onValueChange = { viewModel.updateMorseInput(it) },
                                    label = { Text(stringResource(R.string.light_morse_hint)) },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("morse_message_input")
                                )

                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = stringResource(R.string.light_morse_sequence),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = state.morsePreview.ifEmpty { "—" },
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (state.isSignalLit) instrument.photonAmber else instrument.opticCyan
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Launch Full-Screen Softbox Card
                Card(
                    onClick = { viewModel.setSoftboxOpen(true) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_softbox_button"),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    border = BorderStroke(1.dp, instrument.opticCyan.copy(alpha = 0.35f)),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = instrument.opticCyan.copy(alpha = 0.16f),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.WbSunny,
                                        contentDescription = null,
                                        tint = instrument.opticCyan
                                    )
                                }
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.light_screen_softbox),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = stringResource(R.string.light_softbox_desc),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Filled.LightMode,
                            contentDescription = stringResource(R.string.cd_open_softbox),
                            tint = instrument.opticCyan
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
            }
        }

        // Visual Strobe / Morse Screen Sync Flash Overlay
        if (showScreenPulse) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (state.mode == LightMode.MORSE && state.morseInput.equals("SOS", ignoreCase = true)) {
                            instrument.crimsonAlert.copy(alpha = 0.72f)
                        } else {
                            Color.White.copy(alpha = 0.85f)
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { viewModel.stopSignalEngine() }
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.85f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 32.dp)
                ) {
                    Text(
                        text = stringResource(R.string.light_tap_stop_signal),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }
        }

        // Full-Screen Softbox Mode
        if (state.isSoftboxOpen) {
            ScreenSoftboxOverlay(
                state = state,
                onPresetSelected = viewModel::selectSoftboxPreset,
                onHueChanged = viewModel::setSoftboxHue,
                onBrightnessChanged = viewModel::setSoftboxBrightness,
                onDismiss = { viewModel.setSoftboxOpen(false) }
            )
        }
    }
}

@Composable
private fun OpticHeroHeader(
    hasFlash: Boolean,
    isActive: Boolean,
    isSignalLit: Boolean
) {
    val instrument = LocalInstrumentColors.current
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(132.dp),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(
            1.dp,
            if (isSignalLit) instrument.photonAmber.copy(alpha = 0.7f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = R.drawable.img_optic_hero_1797436613945),
                contentDescription = "Optical precision lens header",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xEA0B0D12),
                                Color(0xB80B0D12),
                                Color(0x440B0D12)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tungsten,
                        contentDescription = null,
                        tint = instrument.photonAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.light_studio_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = instrument.photonAmber
                    )
                }
                Column {
                    Text(
                        text = if (isActive) stringResource(R.string.light_emitter_active)
                        else stringResource(R.string.light_emitter_ready),
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color(0xFFF1F4FA)
                    )
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        color = if (hasFlash) instrument.emeraldLock.copy(alpha = 0.18f)
                        else instrument.opticCyan.copy(alpha = 0.18f),
                        shape = MaterialTheme.shapes.extraSmall
                    ) {
                        Text(
                            text = if (hasFlash) stringResource(R.string.light_torch_ready)
                            else stringResource(R.string.light_torch_unavailable),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasFlash) instrument.emeraldLock else instrument.opticCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmitterPowerDial(
    isMasterActive: Boolean,
    isLit: Boolean,
    mode: LightMode,
    onToggle: () -> Unit
) {
    val instrument = LocalInstrumentColors.current
    val glowFraction by animateFloatAsState(
        targetValue = if (isLit) 1f else if (isMasterActive) 0.45f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "glow_fraction"
    )
    val accentColor by animateColorAsState(
        targetValue = when {
            mode == LightMode.MORSE && isMasterActive -> instrument.crimsonAlert
            isLit -> instrument.photonAmber
            isMasterActive -> instrument.opticCyan
            else -> MaterialTheme.colorScheme.outline
        },
        label = "emitter_accent"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(204.dp)
                .clip(CircleShape)
                .clickable(onClick = onToggle)
                .testTag("master_torch_button"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxRadius = size.minDimension / 2f

                if (glowFraction > 0.01f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = 0.42f * glowFraction),
                                accentColor.copy(alpha = 0.12f * glowFraction),
                                Color.Transparent
                            ),
                            center = center,
                            radius = maxRadius
                        ),
                        radius = maxRadius,
                        center = center
                    )
                }

                drawCircle(
                    color = accentColor.copy(alpha = if (isMasterActive) 0.55f else 0.25f),
                    radius = maxRadius * 0.84f,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )

                drawCircle(
                    color = accentColor.copy(alpha = if (isLit) 0.9f else 0.35f),
                    radius = maxRadius * 0.70f,
                    center = center,
                    style = Stroke(width = 3.dp.toPx())
                )
            }

            Surface(
                shape = CircleShape,
                color = if (isLit) accentColor else MaterialTheme.colorScheme.surfaceVariant,
                tonalElevation = 6.dp,
                border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.85f)),
                modifier = Modifier.size(126.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = when {
                            mode == LightMode.MORSE -> Icons.Filled.Sos
                            mode == LightMode.STROBE -> Icons.Filled.Bolt
                            isLit -> Icons.Filled.FlashlightOn
                            else -> Icons.Filled.FlashlightOff
                        },
                        contentDescription = if (isMasterActive) stringResource(R.string.cd_turn_light_off)
                        else stringResource(R.string.cd_turn_light_on),
                        tint = if (isLit) MaterialTheme.colorScheme.onPrimary else accentColor,
                        modifier = Modifier.size(36.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (isMasterActive) stringResource(R.string.light_torch_on) else stringResource(R.string.light_torch_off),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (isLit) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun ScreenSoftboxOverlay(
    state: LightUiState,
    onPresetSelected: (SoftboxPreset) -> Unit,
    onHueChanged: (Float) -> Unit,
    onBrightnessChanged: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    val context = LocalContext.current
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        val originalBrightness = window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window?.let { w ->
            w.attributes = w.attributes.apply { screenBrightness = 1.0f }
        }
        onDispose {
            window?.let { w ->
                w.attributes = w.attributes.apply { screenBrightness = originalBrightness }
            }
        }
    }

    var showHud by remember { mutableStateOf(true) }
    val panelColor = state.resolvedSoftboxColor()
    val fgColor = if (panelColor.luminance() > 0.45f) Color(0xFF10131A) else Color(0xFFF5F7FA)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(panelColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { showHud = !showHud }
            .testTag("softbox_fullscreen_panel")
    ) {
        AnimatedVisibility(
            visible = showHud,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 48.dp, end = 16.dp)
        ) {
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .background(fgColor.copy(alpha = 0.14f), CircleShape)
                    .testTag("softbox_close_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_close_softbox),
                    tint = fgColor
                )
            }
        }

        AnimatedVisibility(
            visible = showHud,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        ) {
            Surface(
                color = Color(0xDD121620),
                contentColor = Color(0xFFF1F4FA),
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, Color(0xFF2F3952)),
                modifier = Modifier.widthIn(max = 540.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.light_screen_softbox),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.light_softbox_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF96A2BC)
                        )
                    }

                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 2.dp)
                    ) {
                        items(SoftboxPreset.entries) { preset ->
                            FilterChip(
                                selected = state.softboxPreset == preset,
                                onClick = { onPresetSelected(preset) },
                                label = { Text(stringResource(preset.labelRes)) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (preset == SoftboxPreset.CUSTOM_HUE) Color.hsv(state.softboxHue, 0.85f, 1f)
                                                else preset.color
                                            )
                                            .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                                    )
                                }
                            )
                        }
                    }

                    if (state.softboxPreset == SoftboxPreset.CUSTOM_HUE) {
                        Column {
                            Text(
                                text = stringResource(R.string.light_softbox_hue, state.softboxHue.roundToInt()),
                                style = MaterialTheme.typography.labelMedium
                            )
                            Slider(
                                value = state.softboxHue,
                                onValueChange = onHueChanged,
                                valueRange = 0f..360f
                            )
                        }
                    }

                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.light_softbox_intensity),
                                style = MaterialTheme.typography.labelMedium
                            )
                            Text(
                                text = "${(state.softboxBrightness * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        Slider(
                            value = state.softboxBrightness,
                            onValueChange = onBrightnessChanged,
                            valueRange = 0.15f..1f
                        )
                    }
                }
            }
        }
    }
}
