package com.example.ui.sensors

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.hardware.SensorDataSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SensorTab {
    LUX,
    LEVEL,
    COMPASS
}

data class SensorsUiState(
    val activeTab: SensorTab = SensorTab.LUX,
    val hasLightSensor: Boolean = false,
    val currentLux: Float? = null,
    val minLux: Float? = null,
    val maxLux: Float? = null,
    val avgLux: Float? = null,
    val luxMaxRange: Float = 10000f,
    val luxHistory: List<Float> = emptyList(),
    val lightSensorName: String = "",
    val hasAccelerometer: Boolean = false,
    val rawPitchDeg: Float = 0f,
    val rawRollDeg: Float = 0f,
    val pitchOffsetDeg: Float = 0f,
    val rollOffsetDeg: Float = 0f,
    val hasCompass: Boolean = false,
    val azimuthDeg: Float? = null,
    val magneticFieldMicroTesla: Float? = null,
    val lockedBearingDeg: Float? = null,
    val compassSensorName: String = ""
) {
    val calibratedPitchDeg: Float get() = rawPitchDeg - pitchOffsetDeg
    val calibratedRollDeg: Float get() = rawRollDeg - rollOffsetDeg
    val isLevelLocked: Boolean
        get() = kotlin.math.abs(calibratedPitchDeg) <= 0.6f && kotlin.math.abs(calibratedRollDeg) <= 0.6f
}

class SensorsViewModel(application: Application) : AndroidViewModel(application) {
    private val dataSource = SensorDataSource(application)
    private var collectorJob: Job? = null
    private var luxSum = 0.0
    private var luxCount = 0

    private val _uiState = MutableStateFlow(
        SensorsUiState(
            hasLightSensor = dataSource.hasLightSensor(),
            hasAccelerometer = dataSource.hasAccelerometer(),
            hasCompass = dataSource.hasCompassSensors()
        )
    )
    val uiState: StateFlow<SensorsUiState> = _uiState.asStateFlow()

    fun selectTab(tab: SensorTab) {
        if (_uiState.value.activeTab == tab) return
        _uiState.update { it.copy(activeTab = tab) }
        restartSensorCollection()
    }

    fun startSensors() {
        if (collectorJob?.isActive == true) return
        restartSensorCollection()
    }

    fun stopSensors() {
        collectorJob?.cancel()
        collectorJob = null
    }

    private fun restartSensorCollection() {
        collectorJob?.cancel()
        val tab = _uiState.value.activeTab
        collectorJob = viewModelScope.launch {
            when (tab) {
                SensorTab.LUX -> {
                    dataSource.observeLux().collect { reading ->
                        if (reading == null) {
                            _uiState.update { it.copy(hasLightSensor = false, currentLux = null) }
                        } else {
                            luxSum += reading.lux
                            luxCount += 1
                            _uiState.update { state ->
                                val nextHistory = (state.luxHistory + reading.lux).takeLast(48)
                                state.copy(
                                    hasLightSensor = true,
                                    currentLux = reading.lux,
                                    minLux = minOf(state.minLux ?: reading.lux, reading.lux),
                                    maxLux = maxOf(state.maxLux ?: reading.lux, reading.lux),
                                    avgLux = (luxSum / luxCount).toFloat(),
                                    luxMaxRange = reading.maxRange.coerceAtLeast(100f),
                                    luxHistory = nextHistory,
                                    lightSensorName = reading.sensorName
                                )
                            }
                        }
                    }
                }

                SensorTab.LEVEL -> {
                    dataSource.observeTilt().collect { reading ->
                        if (reading == null) {
                            _uiState.update { it.copy(hasAccelerometer = false) }
                        } else {
                            _uiState.update {
                                it.copy(
                                    hasAccelerometer = true,
                                    rawPitchDeg = reading.pitchDeg,
                                    rawRollDeg = reading.rollDeg
                                )
                            }
                        }
                    }
                }

                SensorTab.COMPASS -> {
                    dataSource.observeCompass().collect { reading ->
                        if (reading == null) {
                            _uiState.update { it.copy(hasCompass = false, azimuthDeg = null) }
                        } else {
                            _uiState.update {
                                it.copy(
                                    hasCompass = true,
                                    azimuthDeg = reading.azimuthDeg,
                                    magneticFieldMicroTesla = reading.magneticFieldMicroTesla,
                                    compassSensorName = reading.sensorName
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    fun resetLuxStats() {
        luxSum = 0.0
        luxCount = 0
        _uiState.update {
            val cur = it.currentLux
            it.copy(
                minLux = cur,
                maxLux = cur,
                avgLux = cur,
                luxHistory = if (cur != null) listOf(cur) else emptyList()
            )
        }
    }

    fun zeroLevel() {
        _uiState.update {
            it.copy(
                pitchOffsetDeg = it.rawPitchDeg,
                rollOffsetDeg = it.rawRollDeg
            )
        }
    }

    fun resetLevelOffset() {
        _uiState.update { it.copy(pitchOffsetDeg = 0f, rollOffsetDeg = 0f) }
    }

    fun toggleBearingLock() {
        _uiState.update { state ->
            if (state.lockedBearingDeg != null) {
                state.copy(lockedBearingDeg = null)
            } else {
                state.copy(lockedBearingDeg = state.azimuthDeg)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopSensors()
    }
}
