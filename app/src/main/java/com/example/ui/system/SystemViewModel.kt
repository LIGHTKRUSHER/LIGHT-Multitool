package com.example.ui.system

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.hardware.BatteryTelemetry
import com.example.data.hardware.DeviceSpecTelemetry
import com.example.data.hardware.DisplayTelemetry
import com.example.data.hardware.HardwareSensorInfo
import com.example.data.hardware.MemoryTelemetry
import com.example.data.hardware.SystemTelemetryProvider
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

data class SystemUiState(
    val battery: BatteryTelemetry = BatteryTelemetry(0, "—", "—", "—", 0, 0f, "—"),
    val memory: MemoryTelemetry = MemoryTelemetry(0L, 0L, false, 0L, 0L),
    val display: DisplayTelemetry = DisplayTelemetry(0, 0, 0, 60f, listOf(60f), false),
    val device: DeviceSpecTelemetry = DeviceSpecTelemetry("—", "—", "—", "—", 1, "—", "—", 0, "—", "—"),
    val sensors: List<HardwareSensorInfo> = emptyList(),
    val showAllSensors: Boolean = false
)

class SystemViewModel(application: Application) : AndroidViewModel(application) {
    private val provider = SystemTelemetryProvider(application)
    private var monitorJob: Job? = null

    private val _uiState = MutableStateFlow(
        SystemUiState(
            memory = provider.snapshotMemory(),
            display = provider.snapshotDisplay(),
            device = provider.snapshotDeviceSpecs(),
            sensors = provider.snapshotSensors()
        )
    )
    val uiState: StateFlow<SystemUiState> = _uiState.asStateFlow()

    fun startMonitoring() {
        if (monitorJob?.isActive == true) return
        monitorJob = viewModelScope.launch {
            launch {
                provider.observeBattery().collect { bat ->
                    _uiState.update { it.copy(battery = bat) }
                }
            }
            launch {
                while (isActive) {
                    _uiState.update {
                        it.copy(
                            memory = provider.snapshotMemory(),
                            display = provider.snapshotDisplay()
                        )
                    }
                    delay(2000L)
                }
            }
        }
    }

    fun stopMonitoring() {
        monitorJob?.cancel()
        monitorJob = null
    }

    fun toggleShowAllSensors() {
        _uiState.update { it.copy(showAllSensors = !it.showAllSensors) }
    }

    fun buildPlainTextReport(): String {
        val s = _uiState.value
        val app = getApplication<Application>()
        return buildString {
            appendLine(app.getString(R.string.report_header))
            appendLine(app.getString(R.string.report_device, s.device.model, s.device.hardware, s.device.board))
            appendLine(app.getString(R.string.report_os, s.device.androidVersion, s.device.sdkInt, s.device.securityPatch))
            appendLine(app.getString(R.string.report_cpu, s.device.cpuCores, s.device.abis))
            appendLine(app.getString(R.string.report_kernel, s.device.kernelVersion))
            appendLine(
                app.getString(
                    R.string.report_display,
                    s.display.widthPx,
                    s.display.heightPx,
                    s.display.densityDpi,
                    s.display.refreshRateHz.toInt(),
                    if (s.display.hdrSupported) app.getString(R.string.system_hdr_supported)
                    else app.getString(R.string.system_hdr_sdr)
                )
            )
            appendLine(
                app.getString(
                    R.string.report_battery,
                    s.battery.levelPercent,
                    s.battery.statusLabel,
                    s.battery.plugSource,
                    s.battery.voltageMv,
                    s.battery.temperatureCelsius,
                    s.battery.healthLabel
                )
            )
            appendLine(
                app.getString(
                    R.string.report_ram,
                    formatBytes(s.memory.usedRamBytes),
                    formatBytes(s.memory.totalRamBytes)
                )
            )
            appendLine(
                app.getString(
                    R.string.report_storage,
                    formatBytes(s.memory.usedStorageBytes),
                    formatBytes(s.memory.totalStorageBytes)
                )
            )
            appendLine(app.getString(R.string.report_sensors, s.sensors.size))
            s.sensors.forEach { sensor ->
                appendLine(" - ${sensor.typeName}: ${sensor.name} (${sensor.vendor})")
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopMonitoring()
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MB"
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 1.0) {
        String.format(Locale.US, "%.2f GB", gb)
    } else {
        val mb = bytes / (1024.0 * 1024.0)
        String.format(Locale.US, "%.0f MB", mb)
    }
}
