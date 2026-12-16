package com.light.multitool

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.provider.Settings
import android.telephony.TelephonyManager
import android.view.Display
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.Inet4Address
import java.net.NetworkInterface

data class Telemetry(
    val model: String = "",
    val soc: String = "",
    val batteryPct: Int = 0,
    val charging: Boolean = false,
    val tempC: Float? = null,
    val refreshHz: Float = 0f,
    val hasRoot: Boolean = false,
    val adbEnabled: Boolean = false,
    val serial: String = "—",
    val androidId: String = "—",
    val ip: String = "—",
    val mac: String = "—"
)

private fun localIp(): String {
    return try {
        NetworkInterface.getNetworkInterfaces().toList()
            .flatMap { it.inetAddresses.toList() }
            .filterIsInstance<Inet4Address>()
            .firstOrNull { !it.isLoopbackAddress && it.isSiteLocalAddress }
            ?.hostAddress ?: "—"
    } catch (e: Exception) {
        "—"
    }
}

private fun localMac(): String {
    return try {
        NetworkInterface.getNetworkInterfaces().toList()
            .firstOrNull { it.name.startsWith("wlan") && it.hardwareAddress != null }
            ?.hardwareAddress?.joinToString(":") { "%02X".format(it) } ?: "—"
    } catch (e: Exception) {
        "—"
    }
}

private fun socName(): String {
    if (Build.VERSION.SDK_INT >= 31) {
        val s = listOf(Build.SOC_MANUFACTURER, Build.SOC_MODEL)
            .filter { it.isNotBlank() && it != "unknown" }
            .joinToString(" ")
        if (s.isNotBlank()) return s
    }
    val lines = readSmallFile("/proc/cpuinfo").lines()
    return lines.firstOrNull { it.startsWith("Hardware") }?.substringAfter(":")?.trim()
        ?.takeIf { it.isNotBlank() } ?: "Unknown"
}

suspend fun collectTelemetry(ctx: Context, demo: Boolean): Telemetry = withContext(Dispatchers.IO) {
    val cr = ctx.contentResolver
    val bm = ctx.getSystemService(BatteryManager::class.java)
    val pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    val batteryIntent = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
    val rawTemp = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
    val temp = if (rawTemp != Int.MIN_VALUE) rawTemp / 10f else null
    val dm = ctx.getSystemService(DisplayManager::class.java)
    val hz = dm.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate ?: 0f
    val adb = try {
        Settings.Global.getInt(cr, Settings.Global.ADB_ENABLED, 0) == 1
    } catch (e: Exception) {
        false
    }
    val serial = try {
        Build.getSerial()
    } catch (e: Exception) {
        "—"
    }
    val aid = Settings.Secure.getString(cr, Settings.Secure.ANDROID_ID) ?: "—"
    val ip = localIp()
    val mac = localMac()
    Telemetry(
        model = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
        soc = socName(),
        batteryPct = pct,
        charging = charging,
        tempC = temp,
        refreshHz = hz,
        hasRoot = Shell.hasRoot(),
        adbEnabled = adb,
        serial = if (demo) "•••" else serial,
        androidId = if (demo) "•••" else aid,
        ip = if (demo) "•••" else ip,
        mac = if (demo) "•••" else mac
    )
}

data class CoreFreq(val index: Int, val cur: String, val max: String)

data class HwInfo(
    val soc: String = "",
    val abis: String = "",
    val cores: List<CoreFreq> = emptyList(),
    val memTotal: String = "",
    val memAvail: String = "",
    val resolution: String = "",
    val density: String = "",
    val modes: List<String> = emptyList(),
    val hdr: String = "",
    val wideColor: Boolean = false,
    val sensors: List<String> = emptyList(),
    val transport: String = "",
    val operator: String = "",
    val link: String = ""
)

suspend fun collectHardware(ctx: Context): HwInfo = withContext(Dispatchers.IO) {
    val cores = mutableListOf<CoreFreq>()
    for (i in 0 until 8) {
        val dir = File("/sys/devices/system/cpu/cpu$i")
        if (!dir.exists()) continue
        val cur = readSmallFile("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq")
            .toLongOrNull()?.div(1000)?.let { "$it MHz" } ?: "—"
        val max = readSmallFile("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq")
            .toLongOrNull()?.div(1000)?.let { "$it MHz" } ?: "—"
        cores += CoreFreq(i, cur, max)
    }
    val am = ctx.getSystemService(ActivityManager::class.java)
    val mi = ActivityManager.MemoryInfo()
    am.getMemoryInfo(mi)
    val dm = ctx.getSystemService(DisplayManager::class.java)
    val display: Display? = dm.getDisplay(Display.DEFAULT_DISPLAY)
    val mode = display?.mode
    val resolution = if (mode != null) "${mode.physicalWidth}x${mode.physicalHeight}" else "—"
    val density = ctx.resources.displayMetrics.densityDpi.toString() + " dpi"
    val modes = display?.supportedModes?.map { m ->
        "${m.physicalWidth}x${m.physicalHeight}@${"%.0f".format(m.refreshRate)}Hz"
    } ?: emptyList()
    val hdr = try {
        display?.hdrCapabilities?.supportedHdrTypes?.joinToString(", ") { t ->
            when (t) {
                Display.HdrCapabilities.HDR_TYPE_HDR10 -> "HDR10"
                Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS -> "HDR10+"
                Display.HdrCapabilities.HDR_TYPE_HLG -> "HLG"
                Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION -> "Dolby Vision"
                else -> "Type $t"
            }
        }?.ifBlank { "—" } ?: "—"
    } catch (e: Exception) {
        "—"
    }
    val sensors = try {
        ctx.getSystemService(SensorManager::class.java)
            .getSensorList(Sensor.TYPE_ALL).map { it.name }.take(40)
    } catch (e: Exception) {
        emptyList()
    }
    val cm = ctx.getSystemService(ConnectivityManager::class.java)
    val caps = cm.getNetworkCapabilities(cm.activeNetwork)
    val transports = mutableListOf<String>()
    if (caps != null) {
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) transports += "Wi-Fi"
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) transports += "Cellular"
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) transports += "Ethernet"
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) transports += "VPN"
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH)) transports += "Bluetooth"
    }
    val operator = try {
        ctx.getSystemService(TelephonyManager::class.java).networkOperatorName.ifBlank { "—" }
    } catch (e: Exception) {
        "—"
    }
    val link = try {
        val lp = cm.activeNetwork?.let { cm.getLinkProperties(it) }
        if (lp != null) {
            val addrs = lp.linkAddresses.joinToString(", ") { it.toString() }
            "${lp.interfaceName ?: "?"}: $addrs"
        } else "—"
    } catch (e: Exception) {
        "—"
    }
    HwInfo(
        soc = socName(),
        abis = Build.SUPPORTED_ABIS.joinToString(", "),
        cores = cores,
        memTotal = "%.1f GB".format(mi.totalMem / 1024.0 / 1024.0 / 1024.0),
        memAvail = "%.1f GB".format(mi.availMem / 1024.0 / 1024.0 / 1024.0),
        resolution = resolution,
        density = density,
        modes = modes,
        hdr = hdr,
        wideColor = try { display?.isWideColorGamut == true } catch (e: Exception) { false },
        sensors = sensors,
        transport = transports.joinToString(", ").ifBlank { "—" },
        operator = operator,
        link = link
    )
}

data class AppEntry(val label: String, val pkg: String)

suspend fun loadApps(ctx: Context): List<AppEntry> = withContext(Dispatchers.IO) {
    val pm = ctx.packageManager
    try {
        pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .map { AppEntry(it.loadLabel(pm).toString(), it.packageName) }
            .sortedBy { it.label.lowercase() }
    } catch (e: Exception) {
        emptyList()
    }
}

object BloatPresets {
    data class Bloat(val pkg: String, val risk: String)

    val presets: Map<String, List<Bloat>> = mapOf(
        "Pixel" to listOf(
            Bloat("com.google.android.videos", "SAFE"),
            Bloat("com.google.android.apps.podcasts", "SAFE"),
            Bloat("com.google.android.apps.magazines", "SAFE"),
            Bloat("com.google.android.apps.tachyon", "WARN"),
            Bloat("com.google.android.apps.youtube.music", "WARN"),
            Bloat("com.google.android.apps.wellbeing", "SAFE"),
            Bloat("com.google.android.apps.subscriptions.red", "WARN")
        ),
        "Samsung" to listOf(
            Bloat("com.samsung.android.bixby.agent", "SAFE"),
            Bloat("com.samsung.android.bixby.wakeup", "SAFE"),
            Bloat("com.samsung.android.app.spage", "SAFE"),
            Bloat("com.samsung.android.game.gamehome", "SAFE"),
            Bloat("com.samsung.android.samsungpass", "WARN"),
            Bloat("com.sec.android.app.sbrowser", "WARN"),
            Bloat("com.facebook.katana", "SAFE"),
            Bloat("com.samsung.android.messaging", "CRITICAL")
        ),
        "OnePlus" to listOf(
            Bloat("com.oneplus.appstore", "SAFE"),
            Bloat("com.oneplus.gamespace", "SAFE"),
            Bloat("com.oneplus.membership", "SAFE"),
            Bloat("com.heytap.browser", "WARN"),
            Bloat("com.facebook.appmanager", "SAFE"),
            Bloat("com.netflix.partner.activation", "SAFE"),
            Bloat("com.oneplus.bbs", "WARN")
        ),
        "Stock AOSP" to listOf(
            Bloat("com.android.wallpaper.livepicker", "SAFE"),
            Bloat("com.android.bookmarkprovider", "SAFE"),
            Bloat("com.android.printspooler", "WARN"),
            Bloat("com.android.wallpaperbackup", "SAFE")
        ),
        "GrapheneOS" to listOf(
            Bloat("com.android.printspooler", "WARN")
        )
    )
}

object RefData {
    val pinouts: List<Pair<String, String>> = listOf(
        "USB-C (24-pin)" to "VBUS, GND, D+/D-, CC1/CC2, SBU1/SBU2. Reversible. 5.1k CC pull-down = sink.",
        "USB-A (4-pin)" to "1 VBUS (red), 2 D- (white), 3 D+ (green), 4 GND (black).",
        "HDMI (19-pin)" to "1-9 TMDS data/shield, 10-12 TMDS clock, 13 CEC, 14 Utility, 15 SCL, 16 SDA, 17 DDC/CEC GND, 18 +5V, 19 HPD.",
        "RJ45 T568B" to "1 white-orange, 2 orange, 3 white-green, 4 blue, 5 white-blue, 6 green, 7 white-brown, 8 brown.",
        "3.5mm TRRS" to "Tip L, Ring1 R, Ring2 GND, Sleeve MIC (CTIA)."
    )
    val wireGauge: List<Pair<String, String>> = listOf(
        "22 AWG" to "~5 A",
        "20 AWG" to "~7 A",
        "18 AWG" to "~10 A",
        "16 AWG" to "~15 A",
        "14 AWG" to "~25 A",
        "12 AWG" to "~30 A",
        "10 AWG" to "~40 A"
    )
    val obdCodes: List<Pair<String, String>> = listOf(
        "P0100" to "Mass air flow circuit malfunction",
        "P0101" to "MAF range or performance",
        "P0110" to "Intake air temperature circuit",
        "P0120" to "Throttle position sensor A circuit",
        "P0171" to "System too lean (bank 1)",
        "P0172" to "System too rich (bank 1)",
        "P0300" to "Random or multiple cylinder misfire",
        "P0301" to "Cylinder 1 misfire",
        "P0420" to "Catalyst efficiency below threshold (bank 1)",
        "P0500" to "Vehicle speed sensor",
        "P0562" to "System voltage low",
        "P0700" to "Transmission control system",
        "U0100" to "Lost communication with ECM/PCM",
        "C0035" to "Left front wheel speed sensor circuit"
    )
}
