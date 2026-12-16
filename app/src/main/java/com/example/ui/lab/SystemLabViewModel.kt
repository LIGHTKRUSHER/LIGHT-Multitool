package com.example.ui.lab

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.hardware.AppPermissionAuditItem
import com.example.data.hardware.NetworkLabProvider
import com.example.data.hardware.NetworkSnapshot
import com.example.data.hardware.PingResult
import com.example.data.privileged.AppPackageSummary
import com.example.data.privileged.CpuClusterInfo
import com.example.data.privileged.PrivilegeManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
    val busyShell: Boolean = false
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

    override fun onCleared() {
        super.onCleared()
        stopLiveLab()
    }
}
