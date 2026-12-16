package com.example.ui.daily

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.hardware.SoundMeterEngine
import com.example.data.tools.ExifInspectionResult
import com.example.data.tools.PrivacyToolsEngine
import com.example.data.tools.ScrubbedPhotoResult
import com.example.data.tools.TotpCodeResult
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class DailyFieldUiState(
    // Sound meter
    val isSoundMeterActive: Boolean = false,
    val currentDb: Float = 0f,
    val peakDb: Float = 0f,
    // Interval & Stopwatch
    val stopwatchRunning: Boolean = false,
    val stopwatchElapsedMs: Long = 0L,
    val lapsMs: List<Long> = emptyList(),
    // Media EXIF Scrubber
    val pickedImageUri: Uri? = null,
    val exifInspection: ExifInspectionResult? = null,
    val scrubbingInProgress: Boolean = false,
    val scrubbedResult: ScrubbedPhotoResult? = null,
    // CleanLink & QR
    val urlInput: String = "",
    val cleanedUrl: String = "",
    val qrBitmap: Bitmap? = null,
    // AES-256-GCM Vault
    val cryptoInput: String = "",
    val cryptoPassword: String = "",
    val cryptoOutput: String = "",
    val cryptoError: Boolean = false,
    // Offline TOTP
    val totpInput: String = "",
    val totpResult: TotpCodeResult? = null
)

class DailyFieldViewModel(application: Application) : AndroidViewModel(application) {

    private val soundMeter = SoundMeterEngine()
    private var soundJob: Job? = null
    private var stopwatchJob: Job? = null
    private var totpTickerJob: Job? = null

    private val _uiState = MutableStateFlow(DailyFieldUiState())
    val uiState: StateFlow<DailyFieldUiState> = _uiState.asStateFlow()

    init {
        totpTickerJob = viewModelScope.launch {
            while (isActive) {
                val secret = _uiState.value.totpInput
                if (secret.isNotBlank()) {
                    _uiState.update { it.copy(totpResult = PrivacyToolsEngine.computeTotp(secret)) }
                }
                delay(1000L)
            }
        }
    }

    fun startSoundMeter() {
        if (soundJob?.isActive == true) return
        _uiState.update { it.copy(isSoundMeterActive = true, peakDb = 0f) }
        soundJob = viewModelScope.launch {
            soundMeter.observeDecibels().collect { db ->
                _uiState.update { cur ->
                    cur.copy(
                        currentDb = db,
                        peakDb = maxOf(cur.peakDb, db)
                    )
                }
            }
        }
    }

    fun stopSoundMeter() {
        soundJob?.cancel()
        soundJob = null
        _uiState.update { it.copy(isSoundMeterActive = false) }
    }

    fun toggleStopwatch() {
        if (_uiState.value.stopwatchRunning) {
            stopwatchJob?.cancel()
            stopwatchJob = null
            _uiState.update { it.copy(stopwatchRunning = false) }
        } else {
            val baseElapsed = _uiState.value.stopwatchElapsedMs
            val startMark = System.currentTimeMillis()
            _uiState.update { it.copy(stopwatchRunning = true) }
            stopwatchJob = viewModelScope.launch {
                while (isActive) {
                    val now = System.currentTimeMillis()
                    _uiState.update { it.copy(stopwatchElapsedMs = baseElapsed + (now - startMark)) }
                    delay(50L)
                }
            }
        }
    }

    fun lapStopwatch() {
        val elapsed = _uiState.value.stopwatchElapsedMs
        if (elapsed > 0L) {
            _uiState.update { it.copy(lapsMs = listOf(elapsed) + it.lapsMs.take(9)) }
        }
    }

    fun resetStopwatch() {
        stopwatchJob?.cancel()
        stopwatchJob = null
        _uiState.update { it.copy(stopwatchRunning = false, stopwatchElapsedMs = 0L, lapsMs = emptyList()) }
    }

    fun onPhotoPicked(uri: Uri) {
        _uiState.update { it.copy(pickedImageUri = uri, scrubbedResult = null, exifInspection = null) }
        viewModelScope.launch {
            val inspection = PrivacyToolsEngine.inspectExif(getApplication(), uri)
            _uiState.update { it.copy(exifInspection = inspection) }
        }
    }

    fun scrubSelectedPhoto() {
        val uri = _uiState.value.pickedImageUri ?: return
        val count = _uiState.value.exifInspection?.tags?.size ?: 0
        viewModelScope.launch {
            _uiState.update { it.copy(scrubbingInProgress = true) }
            val result = PrivacyToolsEngine.scrubPhotoToGallery(getApplication(), uri, count)
            _uiState.update { it.copy(scrubbingInProgress = false, scrubbedResult = result) }
        }
    }

    fun updateUrlInput(input: String) {
        val cleaned = PrivacyToolsEngine.cleanUrl(input)
        val qr = if (cleaned.isNotBlank()) PrivacyToolsEngine.generateQrBitmap(cleaned) else null
        _uiState.update { it.copy(urlInput = input, cleanedUrl = cleaned, qrBitmap = qr) }
    }

    fun updateCryptoInput(text: String) {
        _uiState.update { it.copy(cryptoInput = text, cryptoError = false) }
    }

    fun updateCryptoPassword(pass: String) {
        _uiState.update { it.copy(cryptoPassword = pass, cryptoError = false) }
    }

    fun encryptCrypto() {
        val s = _uiState.value
        val encrypted = PrivacyToolsEngine.encryptAesGcm(s.cryptoInput, s.cryptoPassword)
        if (encrypted != null) {
            _uiState.update { it.copy(cryptoOutput = encrypted, cryptoError = false) }
        } else {
            _uiState.update { it.copy(cryptoError = true) }
        }
    }

    fun decryptCrypto() {
        val s = _uiState.value
        val decrypted = PrivacyToolsEngine.decryptAesGcm(s.cryptoInput, s.cryptoPassword)
        if (decrypted != null) {
            _uiState.update { it.copy(cryptoOutput = decrypted, cryptoError = false) }
        } else {
            _uiState.update { it.copy(cryptoError = true) }
        }
    }

    fun updateTotpInput(input: String) {
        val code = if (input.isNotBlank()) PrivacyToolsEngine.computeTotp(input) else null
        _uiState.update { it.copy(totpInput = input, totpResult = code) }
    }

    override fun onCleared() {
        super.onCleared()
        stopSoundMeter()
        stopwatchJob?.cancel()
        totpTickerJob?.cancel()
    }
}
