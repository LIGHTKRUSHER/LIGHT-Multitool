package com.example.data.hardware

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.view.Display
import com.example.R
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.util.Locale

data class BatteryTelemetry(
    val levelPercent: Int,
    val statusLabel: String,
    val plugSource: String,
    val healthLabel: String,
    val voltageMv: Int,
    val temperatureCelsius: Float,
    val technology: String
)

data class MemoryTelemetry(
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val lowMemory: Boolean,
    val totalStorageBytes: Long,
    val availableStorageBytes: Long
) {
    val usedRamBytes: Long get() = (totalRamBytes - availableRamBytes).coerceAtLeast(0L)
    val usedStorageBytes: Long get() = (totalStorageBytes - availableStorageBytes).coerceAtLeast(0L)
}

data class DisplayTelemetry(
    val widthPx: Int,
    val heightPx: Int,
    val densityDpi: Int,
    val refreshRateHz: Float,
    val supportedRefreshRatesHz: List<Float>,
    val hdrSupported: Boolean
)

data class DeviceSpecTelemetry(
    val model: String,
    val manufacturer: String,
    val hardware: String,
    val board: String,
    val cpuCores: Int,
    val abis: String,
    val androidVersion: String,
    val sdkInt: Int,
    val securityPatch: String,
    val kernelVersion: String
)

data class HardwareSensorInfo(
    val name: String,
    val vendor: String,
    val typeName: String,
    val powerMa: Float,
    val maxRange: Float
)

class SystemTelemetryProvider(private val context: Context) {

    fun observeBattery(): Flow<BatteryTelemetry> = callbackFlow {
        fun parseIntent(intent: Intent?): BatteryTelemetry {
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
            val pct = if (level >= 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 0

            val status = context.getString(
                when (intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)) {
                    BatteryManager.BATTERY_STATUS_CHARGING -> R.string.bat_status_charging
                    BatteryManager.BATTERY_STATUS_DISCHARGING -> R.string.bat_status_discharging
                    BatteryManager.BATTERY_STATUS_FULL -> R.string.bat_status_full
                    BatteryManager.BATTERY_STATUS_NOT_CHARGING -> R.string.bat_status_not_charging
                    else -> R.string.bat_status_unknown
                }
            )

            val plug = context.getString(
                when (intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
                    BatteryManager.BATTERY_PLUGGED_AC -> R.string.bat_plug_ac
                    BatteryManager.BATTERY_PLUGGED_USB -> R.string.bat_plug_usb
                    BatteryManager.BATTERY_PLUGGED_WIRELESS -> R.string.bat_plug_wireless
                    BatteryManager.BATTERY_PLUGGED_DOCK -> R.string.bat_plug_dock
                    else -> R.string.bat_plug_battery
                }
            )

            val health = context.getString(
                when (intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)) {
                    BatteryManager.BATTERY_HEALTH_GOOD -> R.string.bat_health_good
                    BatteryManager.BATTERY_HEALTH_OVERHEAT -> R.string.bat_health_overheat
                    BatteryManager.BATTERY_HEALTH_DEAD -> R.string.bat_health_dead
                    BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> R.string.bat_health_over_voltage
                    BatteryManager.BATTERY_HEALTH_COLD -> R.string.bat_health_cold
                    else -> R.string.bat_health_nominal
                }
            )

            val voltage = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
            val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
            val tech = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY).orEmpty().ifBlank { "Li-ion" }

            return BatteryTelemetry(
                levelPercent = pct,
                statusLabel = status,
                plugSource = plug,
                healthLabel = health,
                voltageMv = voltage,
                temperatureCelsius = tempTenths / 10f,
                technology = tech
            )
        }

        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = context.registerReceiver(null, filter)
        trySend(parseIntent(sticky))

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                trySend(parseIntent(intent))
            }
        }
        context.registerReceiver(receiver, filter)
        awaitClose {
            try {
                context.unregisterReceiver(receiver)
            } catch (_: Exception) {
            }
        }
    }

    fun snapshotMemory(): MemoryTelemetry {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)

        val stat = StatFs(Environment.getDataDirectory().path)
        val totalStorage = stat.blockCountLong * stat.blockSizeLong
        val availStorage = stat.availableBlocksLong * stat.blockSizeLong

        return MemoryTelemetry(
            totalRamBytes = memInfo.totalMem,
            availableRamBytes = memInfo.availMem,
            lowMemory = memInfo.lowMemory,
            totalStorageBytes = totalStorage,
            availableStorageBytes = availStorage
        )
    }

    @Suppress("DEPRECATION")
    fun snapshotDisplay(): DisplayTelemetry {
        val metrics = context.resources.displayMetrics
        val dm = context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        val display: Display? = dm?.getDisplay(Display.DEFAULT_DISPLAY)

        val refreshRate = display?.refreshRate ?: 60f
        val modes = display?.supportedModes?.map { it.refreshRate }?.distinct()?.sorted()
            ?: listOf(refreshRate)

        val hdrTypes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            display?.mode?.supportedHdrTypes?.toList().orEmpty()
        } else {
            display?.hdrCapabilities?.supportedHdrTypes?.toList().orEmpty()
        }

        return DisplayTelemetry(
            widthPx = metrics.widthPixels,
            heightPx = metrics.heightPixels,
            densityDpi = metrics.densityDpi,
            refreshRateHz = refreshRate,
            supportedRefreshRatesHz = modes,
            hdrSupported = hdrTypes.isNotEmpty()
        )
    }

    fun snapshotDeviceSpecs(): DeviceSpecTelemetry {
        return DeviceSpecTelemetry(
            model = "${Build.MANUFACTURER.uppercase(Locale.US)} ${Build.MODEL}",
            manufacturer = Build.MANUFACTURER,
            hardware = Build.HARDWARE,
            board = Build.BOARD,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            abis = Build.SUPPORTED_ABIS.joinToString(", "),
            androidVersion = "Android ${Build.VERSION.RELEASE}",
            sdkInt = Build.VERSION.SDK_INT,
            securityPatch = Build.VERSION.SECURITY_PATCH,
            kernelVersion = System.getProperty("os.version").orEmpty().ifBlank { "Linux" }
        )
    }

    fun snapshotSensors(): List<HardwareSensorInfo> {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return emptyList()
        return sm.getSensorList(Sensor.TYPE_ALL).map { sensor ->
            HardwareSensorInfo(
                name = sensor.name,
                vendor = sensor.vendor,
                typeName = sensorTypeLabel(sensor.type),
                powerMa = sensor.power,
                maxRange = sensor.maximumRange
            )
        }
    }

    private fun sensorTypeLabel(type: Int): String = when (type) {
        Sensor.TYPE_ACCELEROMETER -> context.getString(R.string.sensor_accel)
        Sensor.TYPE_MAGNETIC_FIELD -> context.getString(R.string.sensor_mag)
        Sensor.TYPE_GYROSCOPE -> context.getString(R.string.sensor_gyro)
        Sensor.TYPE_LIGHT -> context.getString(R.string.sensor_light)
        Sensor.TYPE_PRESSURE -> context.getString(R.string.sensor_pressure)
        Sensor.TYPE_PROXIMITY -> context.getString(R.string.sensor_proximity)
        Sensor.TYPE_GRAVITY -> context.getString(R.string.sensor_gravity)
        Sensor.TYPE_LINEAR_ACCELERATION -> context.getString(R.string.sensor_linear_accel)
        Sensor.TYPE_ROTATION_VECTOR -> context.getString(R.string.sensor_rotation)
        Sensor.TYPE_AMBIENT_TEMPERATURE -> context.getString(R.string.sensor_temp)
        Sensor.TYPE_RELATIVE_HUMIDITY -> context.getString(R.string.sensor_humidity)
        Sensor.TYPE_STEP_COUNTER -> context.getString(R.string.sensor_step_counter)
        Sensor.TYPE_STEP_DETECTOR -> context.getString(R.string.sensor_step_detector)
        else -> context.getString(R.string.sensor_generic, type)
    }
}
