package com.example.data.privileged

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import java.io.File
import java.util.concurrent.TimeUnit

enum class PrivilegeTier {
    STANDARD,
    SHIZUKU_PERMISSION_REQUIRED,
    SHIZUKU_READY,
    ROOT_READY
}

enum class PowerAction {
    REBOOT,
    RECOVERY,
    BOOTLOADER,
    SOFT_REBOOT
}

data class CpuClusterInfo(
    val cpuIndex: Int,
    val currentKhz: Long?,
    val minKhz: Long?,
    val maxKhz: Long?,
    val governor: String
)

data class AppPackageSummary(
    val packageName: String,
    val appName: String,
    val isSystem: Boolean,
    val isEnabled: Boolean
)

data class ShellExecutionResult(
    val success: Boolean,
    val output: String,
    val tierUsed: PrivilegeTier
)

data class PrivilegeState(
    val tier: PrivilegeTier = PrivilegeTier.STANDARD,
    val shizukuInstalled: Boolean = false,
    val shizukuRunning: Boolean = false,
    val shizukuPermissionGranted: Boolean = false,
    val shizukuServiceBound: Boolean = false,
    val rootAvailable: Boolean = false,
    val checkingRoot: Boolean = false
) {
    val canRunShellActions: Boolean
        get() = tier == PrivilegeTier.ROOT_READY || tier == PrivilegeTier.SHIZUKU_READY
}

class PrivilegeManager(context: Context) {

    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(PrivilegeState())
    val state: StateFlow<PrivilegeState> = _state.asStateFlow()

    @Volatile
    private var userService: ICommandUserService? = null

    private val userServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(appContext, CommandUserService::class.java)
        )
            .daemon(false)
            .processNameSuffix("cmd")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service != null && service.pingBinder()) {
                userService = ICommandUserService.Stub.asInterface(service)
                _state.update { it.copy(shizukuServiceBound = true) }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            userService = null
            _state.update { it.copy(shizukuServiceBound = false) }
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshStatusInternal()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        userService = null
        _state.update {
            it.copy(
                shizukuRunning = false,
                shizukuServiceBound = false
            )
        }
        recomputeTier()
    }

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == SHIZUKU_PERMISSION_REQUEST_CODE) {
            val granted = grantResult == PackageManager.PERMISSION_GRANTED
            _state.update { it.copy(shizukuPermissionGranted = granted) }
            if (granted) {
                bindShizukuService()
            }
            recomputeTier()
        }
    }

    init {
        try {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionListener)
        } catch (_: Throwable) {
        }
        refreshStatusInternal()
    }

    fun release() {
        try {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionListener)
            if (userService != null) {
                Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
            }
        } catch (_: Throwable) {
        }
        userService = null
    }

    fun refreshStatus() {
        refreshStatusInternal()
    }

    private fun refreshStatusInternal() {
        val shizukuInstalled = isPackageInstalled("moe.shizuku.privileged.api")
        val shizukuRunning = try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
        val shizukuPerm = if (shizukuRunning) {
            try {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            } catch (_: Throwable) {
                false
            }
        } else {
            false
        }

        _state.update {
            it.copy(
                shizukuInstalled = shizukuInstalled,
                shizukuRunning = shizukuRunning,
                shizukuPermissionGranted = shizukuPerm
            )
        }

        if (shizukuRunning && shizukuPerm && userService == null) {
            bindShizukuService()
        }
        recomputeTier()
    }

    fun requestShizukuPermission() {
        try {
            if (!Shizuku.pingBinder()) return
            if (Shizuku.isPreV11()) return
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                _state.update { it.copy(shizukuPermissionGranted = true) }
                bindShizukuService()
                recomputeTier()
            } else {
                Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
            }
        } catch (_: Throwable) {
        }
    }

    private fun bindShizukuService() {
        try {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        } catch (_: Throwable) {
        }
    }

    suspend fun probeRoot(): Boolean = withContext(Dispatchers.IO) {
        _state.update { it.copy(checkingRoot = true) }
        val hasRoot = try {
            val process = ProcessBuilder("su", "-c", "id")
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(4, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                false
            } else {
                val out = process.inputStream.bufferedReader().use { it.readText() }
                process.exitValue() == 0 && out.contains("uid=0")
            }
        } catch (_: Exception) {
            false
        }
        _state.update { it.copy(rootAvailable = hasRoot, checkingRoot = false) }
        recomputeTier()
        hasRoot
    }

    private fun recomputeTier() {
        _state.update { cur ->
            val tier = when {
                cur.rootAvailable -> PrivilegeTier.ROOT_READY
                cur.shizukuRunning && cur.shizukuPermissionGranted -> PrivilegeTier.SHIZUKU_READY
                cur.shizukuRunning && !cur.shizukuPermissionGranted -> PrivilegeTier.SHIZUKU_PERMISSION_REQUIRED
                else -> PrivilegeTier.STANDARD
            }
            cur.copy(tier = tier)
        }
    }

    suspend fun executeCommand(command: String): ShellExecutionResult = withContext(Dispatchers.IO) {
        val currentState = _state.value
        if (currentState.rootAvailable) {
            return@withContext runRootCommand(command)
        }
        if (currentState.shizukuRunning && currentState.shizukuPermissionGranted) {
            val svc = userService
            if (svc != null) {
                return@withContext try {
                    val res = svc.executeCommand(command)
                    val ok = !res.startsWith("ERR_")
                    ShellExecutionResult(ok, res, PrivilegeTier.SHIZUKU_READY)
                } catch (e: Exception) {
                    ShellExecutionResult(false, e.localizedMessage ?: "Binder error", PrivilegeTier.SHIZUKU_READY)
                }
            } else {
                bindShizukuService()
                return@withContext ShellExecutionResult(
                    false,
                    "Shizuku UserService is binding, please retry in a moment.",
                    PrivilegeTier.SHIZUKU_READY
                )
            }
        }
        ShellExecutionResult(
            false,
            "Requires active Shizuku or Root access.",
            PrivilegeTier.STANDARD
        )
    }

    private fun runRootCommand(command: String): ShellExecutionResult {
        return try {
            val process = ProcessBuilder("su", "-c", command)
                .redirectErrorStream(true)
                .start()
            val finished = process.waitFor(12, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return ShellExecutionResult(false, "Timeout after 12s", PrivilegeTier.ROOT_READY)
            }
            val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
            val exit = process.exitValue()
            ShellExecutionResult(exit == 0, output.ifEmpty { "OK" }, PrivilegeTier.ROOT_READY)
        } catch (e: Exception) {
            ShellExecutionResult(false, e.localizedMessage ?: "su error", PrivilegeTier.ROOT_READY)
        }
    }

    suspend fun setAnimationScale(scale: Float): ShellExecutionResult {
        val v = scale.toString()
        val cmd = "settings put global window_animation_scale $v && " +
            "settings put global transition_animation_scale $v && " +
            "settings put global animator_duration_scale $v"
        return executeCommand(cmd)
    }

    suspend fun trimSystemCaches(): ShellExecutionResult {
        return executeCommand("pm trim-caches 512M")
    }

    suspend fun readLogcat(lines: Int = 120): ShellExecutionResult {
        return executeCommand("logcat -d -t $lines -v time")
    }

    suspend fun readDumpsys(service: String): ShellExecutionResult {
        val safeService = when (service) {
            "battery", "thermalservice", "meminfo" -> service
            else -> "battery"
        }
        return executeCommand("dumpsys $safeService | head -n 140")
    }

    suspend fun setPackageEnabled(packageName: String, enable: Boolean): ShellExecutionResult {
        if (!packageName.matches(Regex("^[a-zA-Z0-9._]+$"))) {
            return ShellExecutionResult(false, "Invalid package name", _state.value.tier)
        }
        val cmd = if (enable) {
            "pm enable $packageName"
        } else {
            "pm disable-user --user 0 $packageName"
        }
        return executeCommand(cmd)
    }

    suspend fun setCpuGovernor(governor: String): ShellExecutionResult {
        if (!governor.matches(Regex("^[a-zA-Z0-9_-]+$"))) {
            return ShellExecutionResult(false, "Invalid governor", _state.value.tier)
        }
        val cmd = "for f in /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; do echo $governor > \"\$f\"; done"
        return executeCommand(cmd)
    }

    suspend fun performPowerAction(action: PowerAction): ShellExecutionResult {
        val cmd = when (action) {
            PowerAction.REBOOT -> "svc power reboot || reboot"
            PowerAction.RECOVERY -> "reboot recovery"
            PowerAction.BOOTLOADER -> "reboot bootloader"
            PowerAction.SOFT_REBOOT -> "setprop ctl.restart zygote"
        }
        return executeCommand(cmd)
    }

    suspend fun readCpuClusters(): List<CpuClusterInfo> = withContext(Dispatchers.IO) {
        val cores = Runtime.getRuntime().availableProcessors().coerceIn(1, 16)
        (0 until cores).map { idx ->
            val base = "/sys/devices/system/cpu/cpu$idx/cpufreq"
            val cur = readSysfsLong("$base/scaling_cur_freq")
            val min = readSysfsLong("$base/scaling_min_freq")
            val max = readSysfsLong("$base/scaling_max_freq")
            val gov = readSysfsString("$base/scaling_governor") ?: "—"
            CpuClusterInfo(
                cpuIndex = idx,
                currentKhz = cur,
                minKhz = min,
                maxKhz = max,
                governor = gov
            )
        }
    }

    suspend fun listInstalledPackages(limit: Int = 120): List<AppPackageSummary> = withContext(Dispatchers.IO) {
        val pm = appContext.packageManager
        val packages = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        packages
            .asSequence()
            .filter { it.packageName != appContext.packageName }
            .map { info ->
                val isSystem = (info.flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
                val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(info.packageName)
                AppPackageSummary(
                    packageName = info.packageName,
                    appName = label,
                    isSystem = isSystem,
                    isEnabled = info.enabled
                )
            }
            .sortedWith(compareBy<AppPackageSummary> { it.isSystem }.thenBy { it.appName.lowercase() })
            .take(limit)
            .toList()
    }

    private fun readSysfsLong(path: String): Long? {
        return try {
            File(path).takeIf { it.exists() && it.canRead() }?.readText()?.trim()?.toLongOrNull()
        } catch (_: Exception) {
            null
        }
    }

    private fun readSysfsString(path: String): String? {
        return try {
            File(path).takeIf { it.exists() && it.canRead() }?.readText()?.trim()?.ifBlank { null }
        } catch (_: Exception) {
            null
        }
    }

    private fun isPackageInstalled(packageName: String): Boolean {
        return try {
            appContext.packageManager.getPackageInfo(packageName, 0)
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        private const val SHIZUKU_PERMISSION_REQUEST_CODE = 4201
    }
}
