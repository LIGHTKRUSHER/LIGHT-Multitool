package com.example.ui.light

import android.app.Application
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.hardware.MorseEncoder
import com.example.data.hardware.TorchController
import com.example.data.hardware.TorchHardwareState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class LightMode {
    TORCH,
    STROBE,
    MORSE
}

enum class SoftboxPreset(@StringRes val labelRes: Int, val color: Color) {
    DAYLIGHT_6500K(R.string.softbox_preset_daylight, Color(0xFFFFFFFF)),
    WARM_2700K(R.string.softbox_preset_warm, Color(0xFFFFD180)),
    AMBER_3500K(R.string.softbox_preset_amber, Color(0xFFFFB300)),
    NIGHT_RED(R.string.softbox_preset_red, Color(0xFFFF1744)),
    OPTIC_CYAN(R.string.softbox_preset_cyan, Color(0xFF00E5FF)),
    CUSTOM_HUE(R.string.softbox_preset_custom, Color(0xFFFFFFFF))
}

data class LightUiState(
    val hardware: TorchHardwareState = TorchHardwareState(),
    val mode: LightMode = LightMode.TORCH,
    val isMasterActive: Boolean = false,
    val isSignalLit: Boolean = false,
    val torchStrength: Int = 1,
    val strobeHz: Float = 6f,
    val syncScreenWithSignal: Boolean = true,
    val morseInput: String = "SOS",
    val morsePreview: String = "... --- ...",
    val morseRepeat: Boolean = true,
    val activeMorseCharIndex: Int = -1,
    val isSoftboxOpen: Boolean = false,
    val softboxPreset: SoftboxPreset = SoftboxPreset.DAYLIGHT_6500K,
    val softboxHue: Float = 42f,
    val softboxBrightness: Float = 1.0f
) {
    fun resolvedSoftboxColor(): Color {
        val base = if (softboxPreset == SoftboxPreset.CUSTOM_HUE) {
            Color.hsv(softboxHue, 0.85f, 1f)
        } else {
            softboxPreset.color
        }
        return Color(
            red = base.red * softboxBrightness,
            green = base.green * softboxBrightness,
            blue = base.blue * softboxBrightness,
            alpha = 1f
        )
    }
}

class LightViewModel(application: Application) : AndroidViewModel(application) {
    private val torchController = TorchController(application)
    private var signalJob: Job? = null

    private val _uiState = MutableStateFlow(LightUiState())
    val uiState: StateFlow<LightUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            torchController.state.collect { hw ->
                _uiState.update { current ->
                    val nextStrength = if (current.torchStrength == 1 && hw.currentStrengthLevel > 1) {
                        hw.currentStrengthLevel
                    } else {
                        current.torchStrength.coerceIn(1, hw.maxStrengthLevel.coerceAtLeast(1))
                    }
                    current.copy(
                        hardware = hw,
                        torchStrength = nextStrength,
                        isSignalLit = if (current.mode == LightMode.TORCH && current.isMasterActive) {
                            if (hw.hasFlash) hw.isTorchOn else true
                        } else {
                            current.isSignalLit
                        }
                    )
                }
            }
        }
    }

    fun selectMode(mode: LightMode) {
        if (_uiState.value.mode == mode) return
        stopSignalEngine()
        _uiState.update { it.copy(mode = mode, isMasterActive = false, isSignalLit = false, activeMorseCharIndex = -1) }
    }

    fun toggleMasterPower() {
        if (_uiState.value.isMasterActive) {
            stopSignalEngine()
        } else {
            startSignalEngine()
        }
    }

    fun setTorchStrength(level: Int) {
        val max = _uiState.value.hardware.maxStrengthLevel.coerceAtLeast(1)
        val clamped = level.coerceIn(1, max)
        _uiState.update { it.copy(torchStrength = clamped) }
        if (_uiState.value.isMasterActive && _uiState.value.mode == LightMode.TORCH) {
            torchController.setTorch(true, clamped)
        }
    }

    fun setStrobeHz(hz: Float) {
        _uiState.update { it.copy(strobeHz = hz.coerceIn(1f, 20f)) }
    }

    fun setSyncScreen(enabled: Boolean) {
        _uiState.update { it.copy(syncScreenWithSignal = enabled) }
    }

    fun updateMorseInput(text: String) {
        val filtered = text.take(40)
        _uiState.update {
            it.copy(
                morseInput = filtered,
                morsePreview = MorseEncoder.toDisplayString(filtered)
            )
        }
    }

    fun triggerQuickSos() {
        stopSignalEngine()
        _uiState.update {
            it.copy(
                mode = LightMode.MORSE,
                morseInput = "SOS",
                morsePreview = MorseEncoder.toDisplayString("SOS"),
                morseRepeat = true
            )
        }
        startSignalEngine()
    }

    fun setMorseRepeat(repeat: Boolean) {
        _uiState.update { it.copy(morseRepeat = repeat) }
    }

    fun setSoftboxOpen(open: Boolean) {
        _uiState.update { it.copy(isSoftboxOpen = open) }
    }

    fun selectSoftboxPreset(preset: SoftboxPreset) {
        _uiState.update { it.copy(softboxPreset = preset) }
    }

    fun setSoftboxHue(hue: Float) {
        _uiState.update { it.copy(softboxPreset = SoftboxPreset.CUSTOM_HUE, softboxHue = hue.coerceIn(0f, 360f)) }
    }

    fun setSoftboxBrightness(brightness: Float) {
        _uiState.update { it.copy(softboxBrightness = brightness.coerceIn(0.15f, 1f)) }
    }

    private fun startSignalEngine() {
        signalJob?.cancel()
        val state = _uiState.value
        _uiState.update { it.copy(isMasterActive = true) }

        when (state.mode) {
            LightMode.TORCH -> {
                torchController.setTorch(true, state.torchStrength)
                _uiState.update { it.copy(isSignalLit = true) }
            }

            LightMode.STROBE -> {
                signalJob = viewModelScope.launch {
                    var lit = false
                    while (isActive) {
                        lit = !lit
                        val hz = _uiState.value.strobeHz.coerceIn(1f, 20f)
                        val halfPeriodMs = (500f / hz).toLong().coerceAtLeast(25L)
                        torchController.setTorch(lit, _uiState.value.torchStrength)
                        _uiState.update { it.copy(isSignalLit = lit) }
                        delay(halfPeriodMs)
                    }
                }
            }

            LightMode.MORSE -> {
                val steps = MorseEncoder.buildPulseSequence(state.morseInput)
                if (steps.isEmpty()) {
                    _uiState.update { it.copy(isMasterActive = false, isSignalLit = false) }
                    return
                }
                signalJob = viewModelScope.launch {
                    do {
                        for (step in steps) {
                            if (!isActive) break
                            torchController.setTorch(step.lit, _uiState.value.torchStrength)
                            _uiState.update {
                                it.copy(
                                    isSignalLit = step.lit,
                                    activeMorseCharIndex = step.charIndex
                                )
                            }
                            delay(step.durationMs)
                        }
                        if (_uiState.value.morseRepeat && isActive) {
                            torchController.setTorch(false)
                            _uiState.update { it.copy(isSignalLit = false, activeMorseCharIndex = -1) }
                            delay(900L)
                        }
                    } while (_uiState.value.morseRepeat && isActive)
                    stopSignalEngine()
                }
            }
        }
    }

    fun stopSignalEngine() {
        signalJob?.cancel()
        signalJob = null
        torchController.setTorch(false)
        _uiState.update {
            it.copy(
                isMasterActive = false,
                isSignalLit = false,
                activeMorseCharIndex = -1
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        signalJob?.cancel()
        torchController.release()
    }
}
