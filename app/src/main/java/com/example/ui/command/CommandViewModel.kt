package com.example.ui.command

import android.app.Application
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.privileged.PowerAction
import com.example.data.privileged.PrivilegeManager
import com.example.data.privileged.PrivilegeState
import com.example.data.privileged.ShellExecutionResult
import com.example.data.security.ApkIntegrityReport
import com.example.data.security.SecurityHardeningManager
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppMainTab {
    COMMAND,
    DAILY_FIELD,
    SYSTEM_LAB,
    SECURITY
}

enum class DailySubTab {
    LIGHT,
    SENSORS_DB,
    FIELD_TOOLS,
    PRIVACY_CRYPTO
}

enum class LabSubTab {
    TELEMETRY,
    HARDWARE_NET,
    SHIZUKU_ROOT
}

data class ToolCatalogItem(
    val id: String,
    @StringRes val titleRes: Int,
    @StringRes val subtitleRes: Int,
    val tab: AppMainTab,
    val dailySubTab: DailySubTab? = null,
    val labSubTab: LabSubTab? = null
)

data class CommandCenterUiState(
    val themeMode: AppThemeMode = AppThemeMode.OLED_STEALTH,
    val biometricLockEnabled: Boolean = false,
    val isAppLocked: Boolean = false,
    val canUseBiometric: Boolean = false,
    val demoMaskEnabled: Boolean = false,
    val flagSecureEnabled: Boolean = false,
    val pinnedToolIds: List<String> = SecurityHardeningManager.DEFAULT_PINS,
    val searchQuery: String = "",
    val privilege: PrivilegeState = PrivilegeState(),
    val apkIntegrity: ApkIntegrityReport? = null,
    val dryRunCommand: String? = null,
    val dryRunTitle: String? = null,
    val lastShellFeedback: String? = null
)

class CommandViewModel(application: Application) : AndroidViewModel(application) {

    val privilegeManager = PrivilegeManager(application)
    private val securityManager = SecurityHardeningManager(application)

    val allTools: List<ToolCatalogItem> = listOf(
        ToolCatalogItem("light_studio", R.string.tool_light_title, R.string.tool_light_sub, AppMainTab.DAILY_FIELD, dailySubTab = DailySubTab.LIGHT),
        ToolCatalogItem("sensors_db", R.string.tool_sensors_title, R.string.tool_sensors_sub, AppMainTab.DAILY_FIELD, dailySubTab = DailySubTab.SENSORS_DB),
        ToolCatalogItem("field_tools", R.string.tool_field_title, R.string.tool_field_sub, AppMainTab.DAILY_FIELD, dailySubTab = DailySubTab.FIELD_TOOLS),
        ToolCatalogItem("media_scrubber", R.string.tool_scrubber_title, R.string.tool_scrubber_sub, AppMainTab.DAILY_FIELD, dailySubTab = DailySubTab.PRIVACY_CRYPTO),
        ToolCatalogItem("cleanlink_qr", R.string.tool_cleanlink_title, R.string.tool_cleanlink_sub, AppMainTab.DAILY_FIELD, dailySubTab = DailySubTab.PRIVACY_CRYPTO),
        ToolCatalogItem("crypto_totp", R.string.tool_crypto_title, R.string.tool_crypto_sub, AppMainTab.DAILY_FIELD, dailySubTab = DailySubTab.PRIVACY_CRYPTO),
        ToolCatalogItem("system_telemetry", R.string.tool_telemetry_title, R.string.tool_telemetry_sub, AppMainTab.SYSTEM_LAB, labSubTab = LabSubTab.TELEMETRY),
        ToolCatalogItem("oled_net_lab", R.string.tool_lab_title, R.string.tool_lab_sub, AppMainTab.SYSTEM_LAB, labSubTab = LabSubTab.HARDWARE_NET),
        ToolCatalogItem("shizuku_root", R.string.tool_workbench_title, R.string.tool_workbench_sub, AppMainTab.SYSTEM_LAB, labSubTab = LabSubTab.SHIZUKU_ROOT),
        ToolCatalogItem("security_hardening", R.string.tool_security_title, R.string.tool_security_sub, AppMainTab.SECURITY)
    )

    private val _uiState = MutableStateFlow(
        CommandCenterUiState(
            themeMode = securityManager.getThemeMode(),
            biometricLockEnabled = securityManager.isBiometricLockEnabled(),
            isAppLocked = securityManager.isBiometricLockEnabled() && securityManager.canAuthenticate(),
            canUseBiometric = securityManager.canAuthenticate(),
            demoMaskEnabled = securityManager.isDemoMaskEnabled(),
            flagSecureEnabled = securityManager.isFlagSecureEnabled(),
            pinnedToolIds = securityManager.getPinnedToolIds()
        )
    )
    val uiState: StateFlow<CommandCenterUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            privilegeManager.state.collect { priv ->
                _uiState.update { it.copy(privilege = priv) }
            }
        }
        viewModelScope.launch {
            privilegeManager.probeRoot()
        }
        viewModelScope.launch {
            val report = securityManager.computeApkIntegrity()
            _uiState.update { it.copy(apkIntegrity = report) }
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        securityManager.setThemeMode(mode)
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun cycleThemeMode() {
        val next = when (_uiState.value.themeMode) {
            AppThemeMode.OLED_STEALTH -> AppThemeMode.OBSIDIAN_INSTRUMENT
            AppThemeMode.OBSIDIAN_INSTRUMENT -> AppThemeMode.ANODIZED_LIGHT
            AppThemeMode.ANODIZED_LIGHT -> AppThemeMode.OLED_STEALTH
        }
        setThemeMode(next)
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        securityManager.setBiometricLockEnabled(enabled)
        _uiState.update { it.copy(biometricLockEnabled = enabled) }
    }

    fun lockNow() {
        if (_uiState.value.canUseBiometric) {
            _uiState.update { it.copy(isAppLocked = true) }
        }
    }

    fun unlockApp() {
        _uiState.update { it.copy(isAppLocked = false) }
    }

    fun setDemoMaskEnabled(enabled: Boolean) {
        securityManager.setDemoMaskEnabled(enabled)
        _uiState.update { it.copy(demoMaskEnabled = enabled) }
    }

    fun setFlagSecureEnabled(enabled: Boolean) {
        securityManager.setFlagSecureEnabled(enabled)
        _uiState.update { it.copy(flagSecureEnabled = enabled) }
    }

    fun setPinnedToolIds(ids: List<String>) {
        if (ids.isEmpty()) return
        val normalized = ids.distinct().take(4)
        securityManager.setPinnedToolIds(normalized)
        _uiState.update { it.copy(pinnedToolIds = normalized) }
    }

    fun refreshPrivilege() {
        privilegeManager.refreshStatus()
        viewModelScope.launch {
            privilegeManager.probeRoot()
        }
    }

    fun requestShizukuPermission() {
        privilegeManager.requestShizukuPermission()
    }

    fun previewDryRun(title: String, command: String) {
        _uiState.update { it.copy(dryRunTitle = title, dryRunCommand = command) }
    }

    fun dismissDryRun() {
        _uiState.update { it.copy(dryRunTitle = null, dryRunCommand = null) }
    }

    fun applySnappyPreset(onDone: (ShellExecutionResult) -> Unit) {
        viewModelScope.launch {
            val res = privilegeManager.setAnimationScale(0.75f)
            _uiState.update { it.copy(lastShellFeedback = res.output) }
            onDone(res)
        }
    }

    fun applyBatteryPreset(onDone: (ShellExecutionResult) -> Unit) {
        viewModelScope.launch {
            val res = privilegeManager.executeCommand(
                "settings put global low_power 1 || cmd power set-mode 1"
            )
            _uiState.update { it.copy(lastShellFeedback = res.output) }
            onDone(res)
        }
    }

    fun executeCustomShell(command: String, onDone: (ShellExecutionResult) -> Unit) {
        viewModelScope.launch {
            val res = privilegeManager.executeCommand(command)
            _uiState.update { it.copy(lastShellFeedback = res.output) }
            onDone(res)
        }
    }

    fun runPowerAction(action: PowerAction, onDone: (ShellExecutionResult) -> Unit) {
        viewModelScope.launch {
            val res = privilegeManager.performPowerAction(action)
            _uiState.update { it.copy(lastShellFeedback = res.output) }
            onDone(res)
        }
    }

    override fun onCleared() {
        super.onCleared()
        privilegeManager.release()
    }
}
