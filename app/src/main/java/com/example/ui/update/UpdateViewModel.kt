package com.example.ui.update

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.R
import com.example.data.update.AppUpdateChecker
import com.example.data.update.UpdateCheckResult
import com.example.data.update.UpdateFirebaseMessagingService
import com.example.data.update.UpdateNotificationHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UpdateUiState(
    val installedVersion: String = BuildConfig.VERSION_NAME,
    val isChecking: Boolean = false,
    val fcmConnected: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val availableUpdate: UpdateCheckResult.UpdateAvailable? = null,
    val bannerDismissed: Boolean = false,
    val dialogDismissed: Boolean = false,
    val statusMessage: String? = null
)

class UpdateViewModel(application: Application) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(
        UpdateUiState(
            hasNotificationPermission = UpdateNotificationHelper.hasNotificationPermission(application),
            fcmConnected = UpdateFirebaseMessagingService.subscribeToUpdateTopicIfReady(application)
        )
    )
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private var notifiedVersion: String? = null

    init {
        UpdateNotificationHelper.ensureChannel(application)
        checkForUpdates(silentIfUnavailable = true)
    }

    fun refreshNotificationPermission() {
        val app = getApplication<Application>()
        val granted = UpdateNotificationHelper.hasNotificationPermission(app)
        _uiState.update {
            it.copy(
                hasNotificationPermission = granted,
                fcmConnected = UpdateFirebaseMessagingService.subscribeToUpdateTopicIfReady(app)
            )
        }
        val available = _uiState.value.availableUpdate
        if (granted && available != null && notifiedVersion != available.latestVersion) {
            dispatchTrayNotification(app, available)
        }
    }

    fun checkForUpdates(silentIfUnavailable: Boolean = false) {
        if (_uiState.value.isChecking) return
        viewModelScope.launch {
            _uiState.update { it.copy(isChecking = true, statusMessage = null) }
            val app = getApplication<Application>()
            when (val result = AppUpdateChecker.checkForUpdate()) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.update {
                        it.copy(
                            isChecking = false,
                            availableUpdate = result,
                            bannerDismissed = false,
                            dialogDismissed = false,
                            statusMessage = app.getString(R.string.update_banner_title, result.latestVersion)
                        )
                    }
                    if (notifiedVersion != result.latestVersion &&
                        UpdateNotificationHelper.hasNotificationPermission(app)
                    ) {
                        dispatchTrayNotification(app, result)
                    }
                }

                is UpdateCheckResult.UpToDate -> {
                    _uiState.update {
                        it.copy(
                            isChecking = false,
                            availableUpdate = null,
                            statusMessage = if (silentIfUnavailable) null
                            else app.getString(R.string.update_up_to_date, result.currentVersion)
                        )
                    }
                }

                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isChecking = false,
                            statusMessage = if (silentIfUnavailable) null
                            else app.getString(R.string.update_check_failed)
                        )
                    }
                }
            }
        }
    }

    private fun dispatchTrayNotification(
        app: Application,
        update: UpdateCheckResult.UpdateAvailable
    ) {
        notifiedVersion = update.latestVersion
        UpdateNotificationHelper.showUpdateNotification(
            context = app,
            title = app.getString(R.string.update_notif_title, update.latestVersion),
            body = update.releaseNotes.ifBlank {
                app.getString(R.string.update_notif_body)
            },
            releaseUrl = update.apkDownloadUrl ?: update.releaseUrl
        )
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerDismissed = true) }
    }

    fun dismissDialog() {
        _uiState.update { it.copy(dialogDismissed = true) }
    }
}
