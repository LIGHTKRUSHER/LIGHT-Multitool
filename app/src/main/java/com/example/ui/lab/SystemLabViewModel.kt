package com.example.ui.lab

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.hardware.AppPermissionAuditItem
import com.example.data.hardware.NetworkLabProvider
import com.example.data.hardware.NetworkSnapshot
import com.example.data.hardware.PingResult
import com.example.data.privileged.AppPackageSummary
import com.example.data.privileged.CpuClusterInfo
import com.example.data.privileged.PairingError
import com.example.data.privileged.PairingStage
import com.example.data.privileged.PrivilegeManager
import com.example.data.privileged.ShizukuAdbManager
import com.example.data.privileged.ShizukuPairingException
import io.github.muntashirakon.adb.android.AdbMdns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

enum class PairingStatusKind {
    IDLE,
    WORKING,
    SUCCESS,
    ERROR
}

data class SystemLabUiState(
    val cpuClusters: List<CpuClusterInfo> = emptyList(),
    val network: NetworkSnapshot = NetworkSnapshot("Offline", false, false, null, null, null, "—"),
    val pingHostInput: String = "1.1.1.1",
    val pingInProgress: Boolean = false,
    val lastPingResult: PingResult? = null,
    val permissionAudit: List<AppPermissionAuditItem> = emptyList(),
    val auditingApps: Boolean = false,
    // Shizuku & Root workbench state
    val logcatOutput: String = "",
    val dumpsysOutput: String = "",
    val packages: List<AppPackageSummary> = emptyList(),
    val packageQuery: String = "",
    val workbenchStatus: String = "",
    val busyShell: Boolean = false,
    // Wireless debugging pairing state
    val pairingCode: String = "",
    val pairingPort: String = "",
    val pairingInProgress: Boolean = false,
    val pairingPortDetecting: Boolean = false,
    val pairingStatus: String = "",
    val pairingStatusKind: PairingStatusKind = PairingStatusKind.IDLE
)

class SystemLabViewModel(application: Application) : AndroidViewModel(application) {

    private val networkLab = NetworkLabProvider(application)
    private var liveJob: Job? = null
    private var privilegeManager: PrivilegeManager? = null

    private val _uiState = MutableStateFlow(
        SystemLabUiState(network = networkLab.snapshotNetwork())
    )
    val uiState: StateFlow<SystemLabUiState> = _uiState.asStateFlow()

    fun attachPrivilegeManager(manager: PrivilegeManager) {
        privilegeManager = manager
    }

    fun startLiveLab() {
        if (liveJob?.isActive == true) return
        liveJob = viewModelScope.launch {
            while (isActive) {
                val net = networkLab.snapshotNetwork()
                val cpus = privilegeManager?.readCpuClusters() ?: emptyList()
                _uiState.update { it.copy(network = net, cpuClusters = cpus) }
                delay(1500L)
            }
        }
    }

    fun stopLiveLab() {
        liveJob?.cancel()
        liveJob = null
    }

    fun updatePingHost(host: String) {
        _uiState.update { it.copy(pingHostInput = host) }
    }

    fun runPing() {
        val host = _uiState.value.pingHostInput
        viewModelScope.launch {
            _uiState.update { it.copy(pingInProgress = true) }
            val result = networkLab.pingHost(host)
            _uiState.update { it.copy(pingInProgress = false, lastPingResult = result) }
        }
    }

    fun runPermissionAudit() {
        viewModelScope.launch {
            _uiState.update { it.copy(auditingApps = true) }
            val list = networkLab.auditUserApps()
            _uiState.update { it.copy(auditingApps = false, permissionAudit = list) }
        }
    }

    fun loadPackages() {
        val mgr = privilegeManager ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(busyShell = true) }
            val pkgs = mgr.listInstalledPackages()
            _uiState.update { it.copy(busyShell = false, packages = pkgs) }
        }
    }

    fun updatePackageQuery(query: String) {
        _uiState.update { it.copy(packageQuery = query) }
    }

    fun togglePackageEnabled(pkg: AppPackageSummary) {
        val mgr = privilegeManager ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(busyShell = true) }
            val res = mgr.setPackageEnabled(pkg.packageName, !pkg.isEnabled)
            val refreshed = mgr.listInstalledPackages()
            _uiState.update {
                it.copy(
                    busyShell = false,
                    packages = refreshed,
                    workbenchStatus = res.output
                )
            }
        }
    }

    fun fetchLogcat() {
        val mgr = privilegeManager ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(busyShell = true) }
            val res = mgr.readLogcat(120)
            _uiState.update {
                it.copy(
                    busyShell = false,
                    logcatOutput = res.output,
                    workbenchStatus = if (res.success) "OK" else res.output
                )
            }
        }
    }

    fun fetchDumpsys(service: String) {
        val mgr = privilegeManager ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(busyShell = true) }
            val res = mgr.readDumpsys(service)
            _uiState.update {
                it.copy(
                    busyShell = false,
                    dumpsysOutput = res.output,
                    workbenchStatus = if (res.success) "OK" else res.output
                )
            }
        }
    }

    fun setAnimationScale(scale: Float) {
        val mgr = privilegeManager ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(busyShell = true) }
            val res = mgr.setAnimationScale(scale)
            _uiState.update { it.copy(busyShell = false, workbenchStatus = res.output) }
        }
    }

    fun trimCaches() {
        val mgr = privilegeManager ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(busyShell = true) }
            val res = mgr.trimSystemCaches()
            _uiState.update { it.copy(busyShell = false, workbenchStatus = res.output) }
        }
    }

    fun setCpuGovernor(governor: String) {
        val mgr = privilegeManager ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(busyShell = true) }
            val res = mgr.setCpuGovernor(governor)
            val cpus = mgr.readCpuClusters()
            _uiState.update { it.copy(busyShell = false, cpuClusters = cpus, workbenchStatus = res.output) }
        }
    }

    fun updatePairingCode(value: String) {
        val digits = value.filter { it.isDigit() }.take(6)
        _uiState.update { it.copy(pairingCode = digits) }
    }

    fun updatePairingPort(value: String) {
        val digits = value.filter { it.isDigit() }.take(5)
        _uiState.update { it.copy(pairingPort = digits) }
    }

    fun detectPairingPort() {
        val app = getApplication<Application>()
        val current = _uiState.value
        if (current.pairingInProgress || current.pairingPortDetecting) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            updatePairingStatus(app.getString(R.string.wb_pair_unsupported), PairingStatusKind.ERROR)
            return
        }
        val shizukuInstalled = privilegeManager?.state?.value?.shizukuInstalled
            ?: ShizukuAdbManager.getInstance(app).hasShizukuInstalled()
        if (!shizukuInstalled) {
            updatePairingStatus(app.getString(R.string.wb_pair_need_shizuku), PairingStatusKind.ERROR)
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    pairingPortDetecting = true,
                    pairingStatus = app.getString(R.string.wb_pair_status_detecting_port),
                    pairingStatusKind = PairingStatusKind.WORKING
                )
            }
            val port = withContext(Dispatchers.IO) {
                ShizukuAdbManager.getInstance(app).discoverPort(AdbMdns.SERVICE_TYPE_TLS_PAIRING, 6000L)
            }
            _uiState.update { state ->
                if (port != null) {
                    state.copy(
                        pairingPortDetecting = false,
                        pairingPort = port.toString(),
                        pairingStatus = app.getString(R.string.wb_pair_status_port_found, port),
                        pairingStatusKind = PairingStatusKind.SUCCESS
                    )
                } else {
                    state.copy(
                        pairingPortDetecting = false,
                        pairingStatus = app.getString(R.string.wb_pair_status_port_not_found),
                        pairingStatusKind = PairingStatusKind.ERROR
                    )
                }
            }
        }
    }

    fun pairAndStartShizuku() {
        val app = getApplication<Application>()
        val current = _uiState.value
        if (current.pairingInProgress) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            updatePairingStatus(app.getString(R.string.wb_pair_unsupported), PairingStatusKind.ERROR)
            return
        }
        val shizukuInstalled = privilegeManager?.state?.value?.shizukuInstalled
            ?: ShizukuAdbManager.getInstance(app).hasShizukuInstalled()
        if (!shizukuInstalled) {
            updatePairingStatus(app.getString(R.string.wb_pair_need_shizuku), PairingStatusKind.ERROR)
            return
        }
        val code = current.pairingCode.trim()
        if (code.length != 6 || !code.all { it.isDigit() }) {
            updatePairingStatus(app.getString(R.string.wb_pair_invalid_code), PairingStatusKind.ERROR)
            return
        }
        val port = current.pairingPort.trim().toIntOrNull()
        if (port == null || port !in 1..65535) {
            updatePairingStatus(app.getString(R.string.wb_pair_invalid_port), PairingStatusKind.ERROR)
            return
        }

        val manager = privilegeManager
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    pairingInProgress = true,
                    pairingStatus = app.getString(R.string.wb_pair_status_pairing),
                    pairingStatusKind = PairingStatusKind.WORKING
                )
            }
            val outcome = try {
                withContext(Dispatchers.IO) {
                    ShizukuAdbManager.getInstance(app).pairAndStartShizuku(port, code) { stage ->
                        val message = when (stage) {
                            PairingStage.PAIRING -> app.getString(R.string.wb_pair_status_pairing)
                            PairingStage.DISCOVERING_PORT -> app.getString(R.string.wb_pair_status_discovering)
                            PairingStage.CONNECTING -> app.getString(R.string.wb_pair_status_connecting)
                            PairingStage.STARTING -> app.getString(R.string.wb_pair_status_starting)
                        }
                        _uiState.update {
                            it.copy(
                                pairingStatus = message,
                                pairingStatusKind = PairingStatusKind.WORKING
                            )
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ShizukuPairingException) {
                val message = when (e.reason) {
                    PairingError.UNSUPPORTED -> app.getString(R.string.wb_pair_unsupported)
                    PairingError.SHIZUKU_NOT_INSTALLED -> app.getString(R.string.wb_pair_need_shizuku)
                    PairingError.STARTER_NOT_FOUND -> app.getString(R.string.wb_pair_error_starter)
                    PairingError.PAIRING_FAILED -> app.getString(R.string.wb_pair_error_pairing)
                    PairingError.PORT_NOT_FOUND -> app.getString(R.string.wb_pair_error_port)
                    PairingError.CONNECTION_FAILED -> app.getString(R.string.wb_pair_error_connect)
                    PairingError.STARTER_FAILED -> app.getString(R.string.wb_pair_error_starter)
                    PairingError.UNKNOWN -> app.getString(
                        R.string.wb_pair_error_generic,
                        e.detail?.takeIf { it.isNotBlank() } ?: "Unknown error"
                    )
                }
                updatePairingStatus(message, PairingStatusKind.ERROR, inProgress = false)
                return@launch
            } catch (e: Throwable) {
                updatePairingStatus(
                    app.getString(
                        R.string.wb_pair_error_generic,
                        e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                    ),
                    PairingStatusKind.ERROR,
                    inProgress = false
                )
                return@launch
            }

            var running = false
            for (attempt in 0 until 14) {
                manager?.refreshStatus()
                running = if (manager != null) {
                    manager.state.value.shizukuRunning
                } else {
                    runCatching { Shizuku.pingBinder() }.getOrDefault(false)
                }
                if (running) break
                delay(500L)
            }
            when {
                running -> {
                    _uiState.update {
                        it.copy(
                            pairingInProgress = false,
                            pairingCode = "",
                            pairingStatus = app.getString(R.string.wb_pair_status_success),
                            pairingStatusKind = PairingStatusKind.SUCCESS
                        )
                    }
                }
                outcome.contains("shizuku_starter exit with 0") -> {
                    _uiState.update {
                        it.copy(
                            pairingInProgress = false,
                            pairingCode = "",
                            pairingStatus = app.getString(R.string.wb_pair_status_started_unconfirmed),
                            pairingStatusKind = PairingStatusKind.WORKING
                        )
                    }
                }
                else -> {
                    val detail = outcome.trim()
                        .lineSequence()
                        .lastOrNull { it.isNotBlank() }
                        ?.take(160)
                        ?: app.getString(R.string.wb_pair_error_starter)
                    _uiState.update {
                        it.copy(
                            pairingInProgress = false,
                            pairingStatus = app.getString(R.string.wb_pair_error_generic, detail),
                            pairingStatusKind = PairingStatusKind.ERROR
                        )
                    }
                }
            }
        }
    }

    private fun updatePairingStatus(
        status: String,
        kind: PairingStatusKind,
        inProgress: Boolean? = null
    ) {
        _uiState.update { state ->
            state.copy(
                pairingStatus = status,
                pairingStatusKind = kind,
                pairingInProgress = inProgress ?: state.pairingInProgress
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopLiveLab()
    }
}
