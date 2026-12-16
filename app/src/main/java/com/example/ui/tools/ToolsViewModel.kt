package com.example.ui.tools

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.hardware.ToneGeneratorEngine
import com.example.data.hardware.ToneWaveform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class ToolTab {
    RULER,
    TONE,
    CONVERTER
}

data class ToolsUiState(
    val activeTab: ToolTab = ToolTab.RULER,
    val rulerShowMetricPrimary: Boolean = true,
    val caliperStartFraction: Float = 0.15f,
    val caliperEndFraction: Float = 0.55f,
    val isTonePlaying: Boolean = false,
    val frequencyHz: Float = 440f,
    val toneGain: Float = 0.55f,
    val waveform: ToneWaveform = ToneWaveform.SINE,
    val converterCategory: UnitCategory = UnitCategory.ILLUMINANCE,
    val converterInput: String = "500",
    val fromUnitIndex: Int = 0,
    val toUnitIndex: Int = 1
) {
    val converterResult: String
        get() {
            val units = UnitConverter.unitsFor(converterCategory)
            val from = units.getOrElse(fromUnitIndex) { units.first() }
            val to = units.getOrElse(toUnitIndex) { units.last() }
            val parsed = converterInput.toDoubleOrNull() ?: return "—"
            return UnitConverter.formatResult(
                UnitConverter.convert(parsed, from, to, converterCategory)
            )
        }
}

class ToolsViewModel(application: Application) : AndroidViewModel(application) {
    private val toneEngine = ToneGeneratorEngine()

    private val _uiState = MutableStateFlow(ToolsUiState())
    val uiState: StateFlow<ToolsUiState> = _uiState.asStateFlow()

    fun selectTab(tab: ToolTab) {
        if (tab != ToolTab.TONE && _uiState.value.isTonePlaying) {
            stopTone()
        }
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun updateCalipers(startFrac: Float, endFrac: Float) {
        _uiState.update {
            it.copy(
                caliperStartFraction = startFrac.coerceIn(0.02f, 0.98f),
                caliperEndFraction = endFrac.coerceIn(0.02f, 0.98f)
            )
        }
    }

    fun toggleTone() {
        if (_uiState.value.isTonePlaying) {
            stopTone()
        } else {
            val s = _uiState.value
            toneEngine.updateParams(s.frequencyHz, s.toneGain, s.waveform)
            toneEngine.start(viewModelScope)
            _uiState.update { it.copy(isTonePlaying = true) }
        }
    }

    fun stopTone() {
        toneEngine.stop()
        _uiState.update { it.copy(isTonePlaying = false) }
    }

    fun setFrequency(hz: Float) {
        val clamped = hz.coerceIn(20f, 18000f)
        _uiState.update { it.copy(frequencyHz = clamped) }
        toneEngine.updateParams(clamped, _uiState.value.toneGain, _uiState.value.waveform)
    }

    fun setToneGain(gain: Float) {
        val clamped = gain.coerceIn(0.05f, 1f)
        _uiState.update { it.copy(toneGain = clamped) }
        toneEngine.updateParams(_uiState.value.frequencyHz, clamped, _uiState.value.waveform)
    }

    fun setWaveform(waveform: ToneWaveform) {
        _uiState.update { it.copy(waveform = waveform) }
        toneEngine.updateParams(_uiState.value.frequencyHz, _uiState.value.toneGain, waveform)
    }

    fun selectCategory(category: UnitCategory) {
        val units = UnitConverter.unitsFor(category)
        _uiState.update {
            it.copy(
                converterCategory = category,
                fromUnitIndex = 0,
                toUnitIndex = if (units.size > 1) 1 else 0
            )
        }
    }

    fun updateConverterInput(text: String) {
        if (text.length <= 16) {
            _uiState.update { it.copy(converterInput = text) }
        }
    }

    fun setFromUnit(index: Int) {
        _uiState.update { it.copy(fromUnitIndex = index) }
    }

    fun setToUnit(index: Int) {
        _uiState.update { it.copy(toUnitIndex = index) }
    }

    fun swapUnits() {
        _uiState.update {
            it.copy(
                fromUnitIndex = it.toUnitIndex,
                toUnitIndex = it.fromUnitIndex
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        toneEngine.stop()
    }
}
