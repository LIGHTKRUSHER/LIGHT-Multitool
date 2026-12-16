package com.example.data.hardware

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlin.math.atan2
import kotlin.math.sqrt

data class LuxReading(
    val lux: Float,
    val maxRange: Float,
    val sensorName: String
)

data class TiltReading(
    val pitchDeg: Float,
    val rollDeg: Float,
    val sensorName: String
)

data class CompassReading(
    val azimuthDeg: Float,
    val magneticFieldMicroTesla: Float?,
    val accuracy: Int,
    val sensorName: String
)

class SensorDataSource(context: Context) {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

    fun hasLightSensor(): Boolean = sensorManager?.getDefaultSensor(Sensor.TYPE_LIGHT) != null
    fun hasAccelerometer(): Boolean = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null
    fun hasCompassSensors(): Boolean {
        val mgr = sensorManager ?: return false
        return mgr.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null ||
            (mgr.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) != null &&
                mgr.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null)
    }

    fun observeLux(): Flow<LuxReading?> = callbackFlow {
        val mgr = sensorManager
        val sensor = mgr?.getDefaultSensor(Sensor.TYPE_LIGHT)
        if (mgr == null || sensor == null) {
            trySend(null)
            awaitClose {}
            return@callbackFlow
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_LIGHT) {
                    trySend(
                        LuxReading(
                            lux = event.values[0].coerceAtLeast(0f),
                            maxRange = sensor.maximumRange,
                            sensorName = sensor.name
                        )
                    )
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        mgr.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_UI)
        awaitClose { mgr.unregisterListener(listener) }
    }

    fun observeTilt(): Flow<TiltReading?> = callbackFlow {
        val mgr = sensorManager
        val sensor = mgr?.getDefaultSensor(Sensor.TYPE_GRAVITY)
            ?: mgr?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (mgr == null || sensor == null) {
            trySend(null)
            awaitClose {}
            return@callbackFlow
        }

        var smoothX = 0f
        var smoothY = 0f
        var smoothZ = 9.81f
        var initialized = false

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val alpha = 0.18f
                if (!initialized) {
                    smoothX = event.values[0]
                    smoothY = event.values[1]
                    smoothZ = event.values[2]
                    initialized = true
                } else {
                    smoothX += alpha * (event.values[0] - smoothX)
                    smoothY += alpha * (event.values[1] - smoothY)
                    smoothZ += alpha * (event.values[2] - smoothZ)
                }

                val roll = Math.toDegrees(
                    atan2(-smoothX.toDouble(), sqrt((smoothY * smoothY + smoothZ * smoothZ).toDouble()))
                ).toFloat()
                val pitch = Math.toDegrees(
                    atan2(smoothY.toDouble(), sqrt((smoothX * smoothX + smoothZ * smoothZ).toDouble()))
                ).toFloat()

                trySend(
                    TiltReading(
                        pitchDeg = pitch,
                        rollDeg = roll,
                        sensorName = sensor.name
                    )
                )
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        mgr.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        awaitClose { mgr.unregisterListener(listener) }
    }

    fun observeCompass(): Flow<CompassReading?> = callbackFlow {
        val mgr = sensorManager
        if (mgr == null) {
            trySend(null)
            awaitClose {}
            return@callbackFlow
        }

        val rotVector = mgr.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accel = mgr.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val mag = mgr.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)

        if (rotVector == null && (accel == null || mag == null)) {
            trySend(null)
            awaitClose {}
            return@callbackFlow
        }

        val rotationMatrix = FloatArray(9)
        val orientation = FloatArray(3)
        val accelData = FloatArray(3)
        val magData = FloatArray(3)
        var hasAccel = false
        var hasMag = false
        var latestMagField: Float? = null
        var latestAccuracy = SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM
        var smoothSin = 0.0
        var smoothCos = 1.0
        var initialized = false

        fun emitAzimuth(rawDeg: Float, sourceName: String) {
            val rad = Math.toRadians(rawDeg.toDouble())
            if (!initialized) {
                smoothSin = kotlin.math.sin(rad)
                smoothCos = kotlin.math.cos(rad)
                initialized = true
            } else {
                val alpha = 0.22
                smoothSin += alpha * (kotlin.math.sin(rad) - smoothSin)
                smoothCos += alpha * (kotlin.math.cos(rad) - smoothCos)
            }
            val smoothed = ((Math.toDegrees(atan2(smoothSin, smoothCos)) + 360.0) % 360.0).toFloat()
            trySend(
                CompassReading(
                    azimuthDeg = smoothed,
                    magneticFieldMicroTesla = latestMagField,
                    accuracy = latestAccuracy,
                    sensorName = sourceName
                )
            )
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                        SensorManager.getOrientation(rotationMatrix, orientation)
                        val deg = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()
                        emitAzimuth(deg, event.sensor.name)
                    }

                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        System.arraycopy(event.values, 0, magData, 0, 3)
                        hasMag = true
                        latestMagField = sqrt(
                            magData[0] * magData[0] +
                                magData[1] * magData[1] +
                                magData[2] * magData[2]
                        )
                        if (rotVector == null && hasAccel) {
                            if (SensorManager.getRotationMatrix(rotationMatrix, null, accelData, magData)) {
                                SensorManager.getOrientation(rotationMatrix, orientation)
                                val deg = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()
                                emitAzimuth(deg, "Accelerometer + Magnetometer")
                            }
                        }
                    }

                    Sensor.TYPE_ACCELEROMETER -> {
                        System.arraycopy(event.values, 0, accelData, 0, 3)
                        hasAccel = true
                        if (rotVector == null && hasMag) {
                            if (SensorManager.getRotationMatrix(rotationMatrix, null, accelData, magData)) {
                                SensorManager.getOrientation(rotationMatrix, orientation)
                                val deg = ((Math.toDegrees(orientation[0].toDouble()) + 360.0) % 360.0).toFloat()
                                emitAzimuth(deg, "Accelerometer + Magnetometer")
                            }
                        }
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                if (sensor?.type == Sensor.TYPE_MAGNETIC_FIELD || sensor?.type == Sensor.TYPE_ROTATION_VECTOR) {
                    latestAccuracy = accuracy
                }
            }
        }

        if (rotVector != null) {
            mgr.registerListener(listener, rotVector, SensorManager.SENSOR_DELAY_UI)
        } else {
            accel?.let { mgr.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }
        }
        mag?.let { mgr.registerListener(listener, it, SensorManager.SENSOR_DELAY_UI) }

        awaitClose { mgr.unregisterListener(listener) }
    }
}
