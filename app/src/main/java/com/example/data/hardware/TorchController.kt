package com.example.data.hardware

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class TorchHardwareState(
    val hasFlash: Boolean = false,
    val isTorchOn: Boolean = false,
    val supportsStrengthControl: Boolean = false,
    val maxStrengthLevel: Int = 1,
    val currentStrengthLevel: Int = 1,
    val statusNote: String? = null
)

class TorchController(context: Context) {
    private val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager
    private var flashCameraId: String? = null

    private val _state = MutableStateFlow(TorchHardwareState())
    val state: StateFlow<TorchHardwareState> = _state.asStateFlow()

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == flashCameraId) {
                _state.update { it.copy(isTorchOn = enabled) }
            }
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId == flashCameraId) {
                _state.update { it.copy(isTorchOn = false) }
            }
        }

        override fun onTorchStrengthLevelChanged(cameraId: String, newStrengthLevel: Int) {
            if (cameraId == flashCameraId) {
                _state.update { it.copy(currentStrengthLevel = newStrengthLevel) }
            }
        }
    }

    init {
        discoverFlashCamera()
        cameraManager?.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper()))
    }

    private fun discoverFlashCamera() {
        val manager = cameraManager ?: return
        try {
            var chosenId: String? = null
            var chosenChars: CameraCharacteristics? = null

            for (id in manager.cameraIdList) {
                val chars = manager.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                if (!hasFlash) continue
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                if (facing == CameraCharacteristics.LENS_FACING_BACK) {
                    chosenId = id
                    chosenChars = chars
                    break
                } else if (chosenId == null) {
                    chosenId = id
                    chosenChars = chars
                }
            }

            flashCameraId = chosenId
            if (chosenId != null && chosenChars != null) {
                val maxLevel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    chosenChars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
                } else {
                    1
                }
                val defaultLevel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    chosenChars.get(CameraCharacteristics.FLASH_INFO_STRENGTH_DEFAULT_LEVEL) ?: 1
                } else {
                    1
                }
                _state.value = TorchHardwareState(
                    hasFlash = true,
                    isTorchOn = false,
                    supportsStrengthControl = maxLevel > 1,
                    maxStrengthLevel = maxLevel.coerceAtLeast(1),
                    currentStrengthLevel = defaultLevel.coerceIn(1, maxLevel.coerceAtLeast(1))
                )
            } else {
                _state.value = TorchHardwareState(hasFlash = false)
            }
        } catch (e: Exception) {
            _state.value = TorchHardwareState(
                hasFlash = false,
                statusNote = e.localizedMessage
            )
        }
    }

    fun setTorch(enabled: Boolean, strengthLevel: Int = _state.value.currentStrengthLevel) {
        val manager = cameraManager ?: return
        val id = flashCameraId ?: return
        try {
            if (!enabled) {
                manager.setTorchMode(id, false)
            } else if (
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                _state.value.supportsStrengthControl
            ) {
                val clamped = strengthLevel.coerceIn(1, _state.value.maxStrengthLevel)
                manager.turnOnTorchWithStrengthLevel(id, clamped)
            } else {
                manager.setTorchMode(id, true)
            }
            _state.update { it.copy(isTorchOn = enabled, statusNote = null) }
        } catch (e: Exception) {
            _state.update { it.copy(statusNote = e.localizedMessage) }
        }
    }

    fun release() {
        try {
            setTorch(false)
            cameraManager?.unregisterTorchCallback(torchCallback)
        } catch (_: Exception) {
        }
    }
}
