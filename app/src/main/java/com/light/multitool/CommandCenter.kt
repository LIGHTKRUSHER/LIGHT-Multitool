package com.light.multitool

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Module(val id: String, val labelRes: Int, val nav: Triple<Int, Int, Int>)

private val modules = listOf(
    Module("anim", R.string.module_anim, Triple(1, 0, 0)),
    Module("debloat", R.string.module_debloat, Triple(1, 0, 1)),
    Module("battery", R.string.module_battery, Triple(1, 0, 2)),
    Module("privacy", R.string.module_privacy, Triple(1, 0, 3)),
    Module("logcat", R.string.module_logcat, Triple(1, 0, 4)),
    Module("flags", R.string.module_flags, Triple(1, 0, 5)),
    Module("hardware", R.string.module_hardware, Triple(1, 1, 0)),
    Module("root", R.string.module_root, Triple(1, 2, 0))
)

private val dockPresets: List<Pair<Int, Set<String>>> = listOf(
    R.string.preset_daily to setOf("anim", "debloat", "battery", "hardware"),
    R.string.preset_advanced to setOf("anim", "debloat", "logcat", "flags"),
    R.string.preset_root to setOf("anim", "battery", "root", "hardware"),
    R.string.preset_privacy to setOf("privacy", "logcat", "battery", "flags")
)

private val profiles: List<Pair<Int, List<String>>> = listOf(
    R.string.profile_stock to listOf(
        "settings put global window_animation_scale 0.75",
        "settings put global transition_animation_scale 0.75",
        "settings put global animator_duration_scale 0.75"
    ),
    R.string.profile_battery to listOf(
        "settings put global low_power 1",
        "settings put global wifi_scan_always_enabled 0",
        "settings put global ble_scan_always_enabled 0",
        "dumpsys deviceidle force-idle"
    )
)

@Composable
fun CommandCenterScreen(demo: Boolean, onNavigate: (Int, Int, Int) -> Unit) {
    val ctx = LocalContext.current
    val runner = rememberRunner()
    val scope = rememberCoroutineScope()
    var tel by remember { mutableStateOf<Telemetry?>(null) }
    var loading by remember { mutableStateOf(true) }
    var refreshKey by remember { mutableStateOf(0) }
    var showReboot by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<List<String>?>(null) }
    var previewTitle by remember { mutableStateOf("") }
    var dock by remember {
        mutableStateOf(Prefs.strSet(ctx, "dock").ifEmpty { setOf("anim", "debloat", "battery", "hardware") })
    }
    val writeGranted = remember { Settings.System.canWrite(ctx) }

    LaunchedEffect(refreshKey, demo) {
        loading = true
        tel = collectTelemetry(ctx, demo)
        loading = false
    }

    ScreenColumn {
        SectionCard(stringResource(R.string.cc_telemetry)) {
            val t = tel
            if (t == null || loading) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(stringResource(R.string.loading))
                }
            } else {
                KeyVal(stringResource(R.string.cc_device), t.model)
                KeyVal(stringResource(R.string.cc_soc), t.soc)
                KeyVal(stringResource(R.string.cc_battery), "${t.batteryPct}%")
                KeyVal(stringResource(R.string.cc_charging), stringResource(if (t.charging) R.string.yes else R.string.no))
                KeyVal(stringResource(R.string.cc_temp), t.tempC?.let { "%.1f °C".format(it) } ?: "—")
                KeyVal(stringResource(R.string.cc_refresh), "%.0f Hz".format(t.refreshHz))
                KeyVal(stringResource(R.string.cc_root), stringResource(if (t.hasRoot) R.string.yes else R.string.no))
                KeyVal(stringResource(R.string.cc_adb), stringResource(if (t.adbEnabled) R.string.on else R.string.off))
                KeyVal("IP", t.ip)
                KeyVal("MAC", t.mac)
                KeyVal("Android ID", t.androidId)
                ActionBtn(stringResource(R.string.refresh)) { refreshKey++ }
            }
        }

        SectionCard(stringResource(R.string.cc_alerts)) {
            val t = tel
            var dismissed by remember(refreshKey) { mutableStateOf(false) }
            val alerts = mutableListOf<String>()
            if (t != null && !dismissed) {
                if (t.batteryPct >= 80 && t.charging) alerts += stringResource(R.string.cc_alert_battery)
                if ((t.tempC ?: 0f) >= 40f) alerts += stringResource(R.string.cc_alert_temp)
            }
            if (alerts.isEmpty()) {
                Text(stringResource(R.string.cc_alert_none))
            } else {
                alerts.forEach { Text(it, color = MaterialTheme.colorScheme.error) }
                ActionBtn(stringResource(R.string.ok)) { dismissed = true }
            }
        }

        SectionCard(stringResource(R.string.cc_quick)) {
            ChipFlow {
                ActionBtn(stringResource(R.string.cc_anim_075)) {
                    scope.launch {
                        if (Settings.System.canWrite(ctx)) {
                            withContext(Dispatchers.IO) {
                                val cr = ctx.contentResolver
                                Settings.System.putFloat(cr, Settings.System.WINDOW_ANIMATION_SCALE, 0.75f)
                                Settings.System.putFloat(cr, Settings.System.TRANSITION_ANIMATION_SCALE, 0.75f)
                                Settings.System.putFloat(cr, Settings.System.ANIMATOR_DURATION_SCALE, 0.75f)
                            }
                            runner.setText("[ok] animations = 0.75x")
                        } else {
                            runner.run(
                                "settings put global window_animation_scale 0.75; " +
                                    "settings put global transition_animation_scale 0.75; " +
                                    "settings put global animator_duration_scale 0.75"
                            )
                        }
                    }
                }
                ActionBtn(stringResource(R.string.cc_debloat)) { onNavigate(1, 0, 1) }
                ActionBtn(stringResource(R.string.cc_clear_cache)) { runner.run("pm trim-caches 999999999999") }
                ActionBtn(stringResource(R.string.cc_reboot)) { showReboot = true }
            }
            if (!writeGranted) {
                ActionBtn(stringResource(R.string.d1_write_settings)) { openWriteSettings(ctx) }
            }
            if (runner.busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.cc_profiles)) {
            Caption(stringResource(R.string.cc_profiles_hint))
            ChipFlow {
                profiles.forEach { (labelRes, cmds) ->
                    ActionBtn(stringResource(labelRes)) {
                        previewTitle = ctx.getString(labelRes)
                        preview = cmds
                    }
                }
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.cc_dock)) {
            Caption(stringResource(R.string.cc_dock_hint))
            ChipFlow {
                modules.filter { it.id in dock }.forEach { m ->
                    ActionBtn(stringResource(m.labelRes), primary = true) {
                        onNavigate(m.nav.first, m.nav.second, m.nav.third)
                    }
                }
            }
            Text(stringResource(R.string.cc_dock_presets), style = MaterialTheme.typography.bodyMedium)
            ChipFlow {
                dockPresets.forEach { (labelRes, ids) ->
                    ActionBtn(stringResource(labelRes)) {
                        dock = ids
                        Prefs.put(ctx, "dock", ids)
                    }
                }
            }
            ChipFlow {
                modules.forEach { m ->
                    val inDock = m.id in dock
                    ActionBtn((if (inDock) "- " else "+ ") + stringResource(m.labelRes)) {
                        if (inDock) {
                            dock = dock - m.id
                            Prefs.put(ctx, "dock", dock)
                        } else if (dock.size < 4) {
                            dock = dock + m.id
                            Prefs.put(ctx, "dock", dock)
                        } else {
                            runner.setText(ctx.getString(R.string.cc_dock_full))
                        }
                    }
                }
            }
            OutBox(runner.output)
        }
    }

    if (showReboot) {
        val options = listOf(
            R.string.cc_reboot_normal to "svc power reboot",
            R.string.cc_reboot_recovery to "svc power reboot recovery",
            R.string.cc_reboot_bootloader to "svc power reboot bootloader",
            R.string.cc_reboot_fastboot to "svc power reboot fastboot",
            R.string.cc_reboot_safe to "setprop persist.sys.safemode 1; svc power reboot",
            R.string.cc_reboot_systemui to "pkill -f com.android.systemui"
        )
        AlertDialog(
            onDismissRequest = { showReboot = false },
            title = { Text(stringResource(R.string.cc_reboot_title)) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    options.forEach { (label, cmd) ->
                        ActionBtn(stringResource(label), modifier = Modifier.fillMaxWidth()) {
                            showReboot = false
                            runner.run(cmd)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReboot = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    val pv = preview
    if (pv != null) {
        AlertDialog(
            onDismissRequest = { preview = null },
            title = { Text(stringResource(R.string.cc_preview)) },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Caption(previewTitle)
                    pv.forEach { line ->
                        Text(line, fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    preview = null
                    runner.runAll(pv)
                }) { Text(stringResource(R.string.apply)) }
            },
            dismissButton = {
                TextButton(onClick = { preview = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

private fun openWriteSettings(ctx: Context) {
    try {
        val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + ctx.packageName))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
    } catch (e: Exception) {
        // ignore
    }
}
