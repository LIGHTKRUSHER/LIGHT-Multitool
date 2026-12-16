package com.example.data.hardware

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

data class NetworkSnapshot(
    val transportType: String,
    val isConnected: Boolean,
    val isValidated: Boolean,
    val linkSpeedMbps: Int?,
    val frequencyMhz: Int?,
    val rssiDbm: Int?,
    val localIp: String
)

data class PingResult(
    val host: String,
    val reachable: Boolean,
    val rttMs: Long?
)

data class AppPermissionAuditItem(
    val appName: String,
    val packageName: String,
    val sensitivePermissions: List<String>
)

class NetworkLabProvider(private val context: Context) {

    private val appContext = context.applicationContext

    @Suppress("DEPRECATION")
    fun snapshotNetwork(): NetworkSnapshot {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = cm?.activeNetwork
        val caps = cm?.getNetworkCapabilities(network)

        val isConnected = caps != null
        val isValidated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val transport = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Active"
        }

        val wifiInfo: WifiInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (caps?.transportInfo as? WifiInfo)
                ?: (appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.connectionInfo
        } else {
            (appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager)?.connectionInfo
        }

        val isWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val linkSpeed = if (isWifi && wifiInfo != null && wifiInfo.linkSpeed > 0) wifiInfo.linkSpeed else null
        val freq = if (isWifi && wifiInfo != null && wifiInfo.frequency > 0) wifiInfo.frequency else null
        val rssi = if (isWifi && wifiInfo != null && wifiInfo.rssi in -120..-1) wifiInfo.rssi else null

        return NetworkSnapshot(
            transportType = transport,
            isConnected = isConnected,
            isValidated = isValidated,
            linkSpeedMbps = linkSpeed,
            frequencyMhz = freq,
            rssiDbm = rssi,
            localIp = resolveLocalIp()
        )
    }

    suspend fun pingHost(host: String, port: Int = 443): PingResult = withContext(Dispatchers.IO) {
        val cleanHost = host.trim().ifEmpty { "1.1.1.1" }
        try {
            val start = System.nanoTime()
            Socket().use { socket ->
                socket.connect(InetSocketAddress(cleanHost, port), 2500)
            }
            val elapsed = ((System.nanoTime() - start) / 1_000_000L).coerceAtLeast(1L)
            PingResult(host = cleanHost, reachable = true, rttMs = elapsed)
        } catch (_: Exception) {
            PingResult(host = cleanHost, reachable = false, rttMs = null)
        }
    }

    suspend fun auditUserApps(limit: Int = 40): List<AppPermissionAuditItem> = withContext(Dispatchers.IO) {
        val pm = appContext.packageManager
        val watched = mapOf(
            "android.permission.CAMERA" to "Camera",
            "android.permission.RECORD_AUDIO" to "Mic",
            "android.permission.ACCESS_FINE_LOCATION" to "Fine GPS",
            "android.permission.ACCESS_BACKGROUND_LOCATION" to "Bg GPS",
            "android.permission.READ_CONTACTS" to "Contacts",
            "android.permission.READ_SMS" to "SMS",
            "android.permission.REQUEST_INSTALL_PACKAGES" to "Install APK"
        )
        val installed = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
        installed
            .asSequence()
            .filter { pkg ->
                val appInfo = pkg.applicationInfo ?: return@filter false
                (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) == 0
            }
            .mapNotNull { pkg ->
                val requested = pkg.requestedPermissions?.toList().orEmpty()
                val hits = requested.mapNotNull { watched[it] }.distinct()
                if (hits.isEmpty()) return@mapNotNull null
                val label = pkg.applicationInfo?.loadLabel(pm)?.toString() ?: pkg.packageName
                AppPermissionAuditItem(
                    appName = label,
                    packageName = pkg.packageName,
                    sensitivePermissions = hits
                )
            }
            .sortedByDescending { it.sensitivePermissions.size }
            .take(limit)
            .toList()
    }

    private fun resolveLocalIp(): String {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "—"
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                for (addr in intf.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress ?: "—"
                    }
                }
            }
            "—"
        } catch (_: Exception) {
            "—"
        }
    }
}
