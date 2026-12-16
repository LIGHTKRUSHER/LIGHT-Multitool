package com.light.multitool

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun SystemLabScreen(deck: Int, onDeck: (Int) -> Unit, systemTab: Int, onSystemTab: (Int) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SelectRow(
                items = listOf(
                    0 to stringResource(R.string.sys_workbench),
                    1 to stringResource(R.string.sys_hardware),
                    2 to stringResource(R.string.sys_root)
                ),
                selected = systemTab,
                onSelect = onSystemTab
            )
            if (systemTab == 0) {
                SelectRow(
                    items = listOf(
                        0 to stringResource(R.string.deck_ui),
                        1 to stringResource(R.string.deck_packages),
                        2 to stringResource(R.string.deck_battery),
                        3 to stringResource(R.string.deck_privacy),
                        4 to stringResource(R.string.deck_diag),
                        5 to stringResource(R.string.deck_flags)
                    ),
                    selected = deck,
                    onSelect = onDeck
                )
            }
        }
        Box(Modifier.fillMaxSize()) {
            when (systemTab) {
                0 -> when (deck) {
                    0 -> Deck1Screen()
                    1 -> Deck2Screen()
                    2 -> Deck3Screen()
                    3 -> Deck4Screen()
                    4 -> Deck5Screen()
                    else -> Deck6Screen()
                }
                1 -> HardwareScreen()
                else -> RootScreen()
            }
        }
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

@Composable
fun Deck1Screen() {
    val ctx = LocalContext.current
    val runner = rememberRunner()
    var window by remember { mutableStateOf("1.0") }
    var transition by remember { mutableStateOf("1.0") }
    var animator by remember { mutableStateOf("1.0") }
    var minHz by remember { mutableStateOf("") }
    var maxHz by remember { mutableStateOf("") }
    var dpi by remember { mutableStateOf(ctx.resources.displayMetrics.densityDpi.toString()) }
    var res by remember { mutableStateOf("") }
    var blacklist by remember { mutableStateOf("") }
    var rollbackActive by remember { mutableStateOf(false) }
    var countdown by remember { mutableStateOf(0) }
    var reverting by remember { mutableStateOf<List<String>>(emptyList()) }
    val writeOk = remember { Settings.System.canWrite(ctx) }

    LaunchedEffect(Unit) {
        fun readScale(name: String): Float = try {
            Settings.Global.getFloat(ctx.contentResolver, name, 1f)
        } catch (e: Exception) {
            1f
        }
        window = readScale(Settings.Global.WINDOW_ANIMATION_SCALE).toString()
        transition = readScale(Settings.Global.TRANSITION_ANIMATION_SCALE).toString()
        animator = readScale(Settings.Global.ANIMATOR_DURATION_SCALE).toString()
    }

    LaunchedEffect(rollbackActive) {
        if (!rollbackActive) return@LaunchedEffect
        for (i in 15 downTo 1) {
            countdown = i
            delay(1000)
        }
        rollbackActive = false
        runner.runAll(reverting)
    }

    ScreenColumn {
        SectionCard(stringResource(R.string.d1_scales)) {
            val options = listOf("0.0", "0.5", "0.75", "1.0", "1.5")
            Text("${stringResource(R.string.d1_window)}: $window", style = MaterialTheme.typography.bodyMedium)
            SelectRow(options.map { it to it }, window, { window = it })
            Text("${stringResource(R.string.d1_transition)}: $transition", style = MaterialTheme.typography.bodyMedium)
            SelectRow(options.map { it to it }, transition, { transition = it })
            Text("${stringResource(R.string.d1_animator)}: $animator", style = MaterialTheme.typography.bodyMedium)
            SelectRow(options.map { it to it }, animator, { animator = it })
            ActionBtn(stringResource(R.string.apply), primary = true) {
                runner.runAll(
                    listOf(
                        "settings put global window_animation_scale $window",
                        "settings put global transition_animation_scale $transition",
                        "settings put global animator_duration_scale $animator"
                    )
                )
            }
            if (!writeOk) {
                ActionBtn(stringResource(R.string.d1_write_settings)) { openWriteSettings(ctx) }
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.d1_refresh)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(minHz, { minHz = it }, label = stringResource(R.string.d1_min_hz), numeric = true, modifier = Modifier.weight(1f))
                Field(maxHz, { maxHz = it }, label = stringResource(R.string.d1_max_hz), numeric = true, modifier = Modifier.weight(1f))
            }
            ActionBtn(stringResource(R.string.apply)) {
                val cmds = mutableListOf<String>()
                if (minHz.isNotBlank()) cmds += "settings put system min_refresh_rate $minHz"
                if (maxHz.isNotBlank()) cmds += "settings put system peak_refresh_rate $maxHz"
                if (cmds.isEmpty()) runner.setText(ctx.getString(R.string.hint_optional)) else runner.runAll(cmds)
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.d1_density)) {
            Field(dpi, { dpi = it }, label = stringResource(R.string.d1_density), numeric = true)
            Field(res, { res = it }, label = stringResource(R.string.d1_resolution), placeholder = "1080x2400")
            Caption(stringResource(R.string.d1_rollback_hint))
            if (rollbackActive) {
                Text("$countdown s", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleMedium)
                ActionBtn(stringResource(R.string.confirm), primary = true) {
                    rollbackActive = false
                    runner.setText("[ok] confirmed")
                }
            } else {
                ActionBtn(stringResource(R.string.d1_apply_rollback)) {
                    val apply = mutableListOf<String>()
                    val revert = mutableListOf<String>()
                    if (dpi.isNotBlank()) {
                        apply += "wm density $dpi"
                        revert += "wm density reset"
                    }
                    if (res.isNotBlank()) {
                        apply += "wm size $res"
                        revert += "wm size reset"
                    }
                    if (apply.isEmpty()) {
                        runner.setText(ctx.getString(R.string.hint_optional))
                    } else {
                        reverting = revert
                        runner.runAll(apply)
                        rollbackActive = true
                    }
                }
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.d1_status_icons)) {
            Field(blacklist, { blacklist = it }, label = "icon_blacklist")
            ChipFlow {
                ActionBtn(stringResource(R.string.apply)) {
                    if (blacklist.isBlank()) runner.run("settings put secure icon_blacklist null")
                    else runner.run("settings put secure icon_blacklist $blacklist")
                }
                ActionBtn(stringResource(R.string.reset)) { runner.run("settings put secure icon_blacklist null") }
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.d1_force_dark)) {
            ChipFlow {
                ActionBtn(stringResource(R.string.on)) { runner.run("cmd uimode night yes") }
                ActionBtn(stringResource(R.string.off)) { runner.run("cmd uimode night no") }
                ActionBtn(stringResource(R.string.auto)) { runner.run("cmd uimode night auto") }
            }
            OutBox(runner.output)
        }
    }
}

@Composable
fun Deck2Screen() {
    val ctx = LocalContext.current
    val runner = rememberRunner()
    val scope = rememberCoroutineScope()
    var apps by remember { mutableStateOf<List<AppEntry>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<AppEntry?>(null) }
    var preset by remember { mutableStateOf("Pixel") }
    var riskyPkg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        apps = loadApps(ctx)
    }
    val filtered = remember(apps, query) {
        if (query.isBlank()) apps else apps.filter { it.label.contains(query, true) || it.pkg.contains(query, true) }
    }

    ScreenColumn {
        SectionCard(stringResource(R.string.d2_installed)) {
            Field(query, { query = it }, placeholder = stringResource(R.string.d2_search))
            LazyColumn(Modifier.fillMaxWidth().height(260.dp)) {
                items(filtered.take(300)) { app ->
                    TextButton(onClick = { selected = app }, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(
                                app.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (selected?.pkg == app.pkg) FontWeight.Bold else FontWeight.Normal
                            )
                            Text(
                                app.pkg,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        selected?.let { app ->
            SectionCard(stringResource(R.string.d2_actions)) {
                Caption(stringResource(R.string.d2_selected) + ": " + app.label)
                Caption(app.pkg)
                ChipFlow {
                    ActionBtn(stringResource(R.string.d2_disable)) { runner.run("pm disable-user --user 0 ${app.pkg}") }
                    ActionBtn(stringResource(R.string.d2_uninstall)) { runner.run("pm uninstall -k --user 0 ${app.pkg}") }
                    ActionBtn(stringResource(R.string.d2_enable)) { runner.run("pm enable ${app.pkg}") }
                    ActionBtn(stringResource(R.string.d2_suspend)) { runner.run("pm suspend ${app.pkg}") }
                    ActionBtn(stringResource(R.string.d2_unsuspend)) { runner.run("pm unsuspend ${app.pkg}") }
                    ActionBtn(stringResource(R.string.d2_compile)) { runner.run("cmd package compile -m speed -f ${app.pkg}") }
                    ActionBtn(stringResource(R.string.d2_clear_cache)) { runner.run("rm -rf /data/data/${app.pkg}/cache/*") }
                    ActionBtn(stringResource(R.string.d2_extract)) {
                        scope.launch {
                            runner.setText(extractApk(ctx, app.pkg))
                        }
                    }
                }
                OutBox(runner.output)
            }
        }

        SectionCard(stringResource(R.string.d2_presets)) {
            SelectRow(BloatPresets.presets.keys.map { it to it }, preset, { preset = it })
            val list = BloatPresets.presets[preset] ?: emptyList()
            if (list.isEmpty()) {
                Text(stringResource(R.string.d2_no_bloat))
            }
            list.forEach { b ->
                val badge = when (b.risk) {
                    "SAFE" -> stringResource(R.string.risk_safe)
                    "WARN" -> stringResource(R.string.risk_warn)
                    else -> stringResource(R.string.risk_critical)
                }
                val badgeColor = when (b.risk) {
                    "SAFE" -> MaterialTheme.colorScheme.secondary
                    "WARN" -> Color(0xFFF59E0B)
                    else -> MaterialTheme.colorScheme.error
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(b.pkg, style = MaterialTheme.typography.bodySmall)
                        Text(badge, style = MaterialTheme.typography.labelSmall, color = badgeColor)
                    }
                    ActionBtn(stringResource(R.string.d2_disable)) {
                        if (b.risk == "SAFE") runner.run("pm disable-user --user 0 ${b.pkg}")
                        else riskyPkg = b.pkg
                    }
                }
            }
            ActionBtn(stringResource(R.string.d2_disable_safe), primary = true) {
                val cmds = list.filter { it.risk == "SAFE" }.map { "pm disable-user --user 0 ${it.pkg}" }
                if (cmds.isEmpty()) runner.setText(ctx.getString(R.string.d2_no_bloat)) else runner.runAll(cmds)
            }
            OutBox(runner.output)
        }
    }

    riskyPkg?.let { pkg ->
        AlertDialog(
            onDismissRequest = { riskyPkg = null },
            title = { Text(stringResource(R.string.d2_presets)) },
            text = { Text(stringResource(R.string.d2_confirm_risky) + "\n" + pkg) },
            confirmButton = {
                TextButton(onClick = {
                    riskyPkg = null
                    runner.run("pm disable-user --user 0 $pkg")
                }) { Text(stringResource(R.string.confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { riskyPkg = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}

private suspend fun extractApk(ctx: Context, pkg: String): String {
    return try {
        val pm = ctx.packageManager
        val info = pm.getPackageInfo(pkg, 0)
        val src = info.applicationInfo?.sourceDir
        val dir = File(ctx.getExternalFilesDir(null), "apk")
        dir.mkdirs()
        val out = File(dir, "$pkg.apk")
        if (src != null && File(src).exists()) {
            File(src).inputStream().use { input ->
                out.outputStream().use { output -> input.copyTo(output) }
            }
            val splits = info.applicationInfo?.splitSourceDirs ?: emptyArray()
            splits.forEachIndexed { i, s ->
                val sf = File(s)
                if (sf.exists()) {
                    sf.inputStream().use { input ->
                        File(dir, "${pkg}_split$i.apk").outputStream().use { output -> input.copyTo(output) }
                    }
                }
            }
            "Saved: " + out.absolutePath + (if (splits.isNotEmpty()) "\nSplits: " + splits.size else "")
        } else {
            "APK path not readable: $src"
        }
    } catch (e: Exception) {
        e.message ?: "error"
    }
}

@Composable
fun Deck3Screen() {
    val ctx = LocalContext.current
    val runner = rememberRunner()
    var pkg by remember { mutableStateOf("") }
    var maxCached by remember { mutableStateOf("") }

    ScreenColumn {
        SectionCard(stringResource(R.string.d3_doze)) {
            ChipFlow {
                ActionBtn(stringResource(R.string.d3_force_idle)) { runner.run("dumpsys deviceidle force-idle") }
                ActionBtn(stringResource(R.string.d3_unforce)) { runner.run("dumpsys deviceidle unforce") }
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.d3_appops)) {
            Field(pkg, { pkg = it }, label = stringResource(R.string.label_package), placeholder = stringResource(R.string.hint_package))
            ChipFlow {
                ActionBtn(stringResource(R.string.d3_ignore)) {
                    if (pkg.isNotBlank()) runner.run("cmd appops set $pkg WAKE_LOCK ignore") else runner.setText(ctx.getString(R.string.hint_package))
                }
                ActionBtn(stringResource(R.string.d3_allow)) {
                    if (pkg.isNotBlank()) runner.run("cmd appops set $pkg WAKE_LOCK allow") else runner.setText(ctx.getString(R.string.hint_package))
                }
            }
            Text(stringResource(R.string.d3_bucket), style = MaterialTheme.typography.bodyMedium)
            ChipFlow {
                listOf(
                    R.string.d3_bucket_active to "active",
                    R.string.d3_bucket_working to "working_set",
                    R.string.d3_bucket_frequent to "frequent",
                    R.string.d3_bucket_rare to "rare",
                    R.string.d3_bucket_restricted to "restricted"
                ).forEach { (label, value) ->
                    ActionBtn(stringResource(label)) {
                        if (pkg.isNotBlank()) runner.run("am set-standby-bucket $pkg $value")
                    }
                }
            }
            Text(stringResource(R.string.d3_game), style = MaterialTheme.typography.bodyMedium)
            ChipFlow {
                listOf(
                    R.string.d3_game_perf to "performance",
                    R.string.d3_game_battery to "battery",
                    R.string.d3_game_standard to "standard"
                ).forEach { (label, mode) ->
                    ActionBtn(stringResource(label)) {
                        if (pkg.isNotBlank()) runner.run("cmd game mode $mode $pkg")
                    }
                }
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.d3_cached)) {
            Field(maxCached, { maxCached = it }, numeric = true)
            ActionBtn(stringResource(R.string.apply)) {
                if (maxCached.isNotBlank()) runner.run("settings put global max_cached_processes $maxCached")
            }
            OutBox(runner.output)
        }
    }
}

@Composable
fun Deck4Screen() {
    val ctx = LocalContext.current
    val runner = rememberRunner()
    var custom by remember { mutableStateOf("") }
    var pkg by remember { mutableStateOf("") }
    var perm by remember { mutableStateOf("android.permission.CAMERA") }
    val perms = listOf(
        "android.permission.CAMERA",
        "android.permission.RECORD_AUDIO",
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.READ_CONTACTS",
        "android.permission.POST_NOTIFICATIONS",
        "android.permission.READ_MEDIA_IMAGES"
    )

    ScreenColumn {
        SectionCard(stringResource(R.string.d4_dns)) {
            ChipFlow {
                listOf(
                    "Cloudflare" to "one.one.one.one",
                    "Quad9" to "dns.quad9.net",
                    "Mullvad" to "dns.mullvad.net",
                    "AdGuard" to "dns.adguard-dns.com"
                ).forEach { (name, host) ->
                    ActionBtn(name) {
                        runner.runAll(
                            listOf(
                                "settings put global private_dns_mode hostname",
                                "settings put global private_dns_specifier $host"
                            )
                        )
                    }
                }
                ActionBtn(stringResource(R.string.auto)) { runner.run("settings put global private_dns_mode opportunistic") }
                ActionBtn(stringResource(R.string.off)) {
                    runner.runAll(
                        listOf(
                            "settings put global private_dns_mode off",
                            "settings delete global private_dns_specifier"
                        )
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(custom, { custom = it }, label = stringResource(R.string.d4_dns_custom), modifier = Modifier.weight(1f))
                ActionBtn(stringResource(R.string.apply)) {
                    if (custom.isNotBlank()) {
                        runner.runAll(
                            listOf(
                                "settings put global private_dns_mode hostname",
                                "settings put global private_dns_specifier $custom"
                            )
                        )
                    }
                }
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.d4_scan)) {
            ChipFlow {
                ActionBtn(stringResource(R.string.d4_disable_wifi_scan)) { runner.run("settings put global wifi_scan_always_enabled 0") }
                ActionBtn(stringResource(R.string.d4_disable_ble_scan)) { runner.run("settings put global ble_scan_always_enabled 0") }
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.d4_grant)) {
            Field(pkg, { pkg = it }, label = stringResource(R.string.label_package), placeholder = stringResource(R.string.hint_package))
            SelectRow(perms.map { it to it.substringAfterLast('.') }, perm, { perm = it })
            ChipFlow {
                ActionBtn(stringResource(R.string.d4_grant)) {
                    if (pkg.isNotBlank()) runner.run("pm grant $pkg $perm")
                    else runner.setText(ctx.getString(R.string.hint_package))
                }
                ActionBtn(stringResource(R.string.d4_open_app_info)) {
                    if (pkg.isNotBlank()) openAppInfo(ctx, pkg, runner) else runner.setText(ctx.getString(R.string.hint_package))
                }
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.d4_restricted)) {
            Caption(stringResource(R.string.d4_open_app_info))
            Field(pkg, { pkg = it }, label = stringResource(R.string.label_package), placeholder = stringResource(R.string.hint_package))
            ActionBtn(stringResource(R.string.d4_open_app_info)) {
                if (pkg.isNotBlank()) openAppInfo(ctx, pkg, runner) else runner.setText(ctx.getString(R.string.hint_package))
            }
        }
    }
}

private fun openAppInfo(ctx: Context, pkg: String, runner: Runner) {
    try {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg"))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
    } catch (e: Exception) {
        runner.setText(e.message ?: "error")
    }
}

@Composable
fun Deck5Screen() {
    val ctx = LocalContext.current
    val runner = rememberRunner()
    val scope = rememberCoroutineScope()
    var filter by remember { mutableStateOf("") }
    var macro by remember {
        mutableStateOf(
            Prefs.str(
                ctx,
                "macro_text",
                "settings put global window_animation_scale 0.75\nsettings put global transition_animation_scale 0.75"
            )
        )
    }
    var logText by remember { mutableStateOf("") }

    ScreenColumn {
        SectionCard(stringResource(R.string.d5_logcat)) {
            Field(filter, { filter = it }, label = stringResource(R.string.d5_filter))
            ChipFlow {
                ActionBtn(stringResource(R.string.d5_view)) {
                    scope.launch {
                        val r = Shell.exec(ctx, "logcat -d -t 400", root = false)
                        val lines = r.output.lines()
                        logText = if (filter.isBlank()) r.output else lines.filter { it.contains(filter, true) }.joinToString("\n")
                        if (logText.isBlank()) logText = r.output
                    }
                }
                ActionBtn(stringResource(R.string.d5_export)) {
                    scope.launch {
                        try {
                            val dir = File(ctx.getExternalFilesDir(null), "logs")
                            dir.mkdirs()
                            val file = File(dir, "logcat_" + System.currentTimeMillis() + ".txt")
                            file.writeText(logText)
                            runner.setText("[ok] " + ctx.getString(R.string.saved) + ": " + file.absolutePath)
                        } catch (e: Exception) {
                            runner.setText(e.message ?: "error")
                        }
                    }
                }
                ActionBtn(stringResource(R.string.clear)) {
                    logText = ""
                    runner.run("logcat -c", root = false)
                }
            }
            OutBox(logText)
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.d5_dumpsys)) {
            ChipFlow {
                ActionBtn(stringResource(R.string.d5_battery_info)) { runner.run("dumpsys battery") }
                ActionBtn(stringResource(R.string.d5_thermal_info)) { runner.run("dumpsys thermalservice") }
                ActionBtn(stringResource(R.string.d5_memory_info)) { runner.run("dumpsys meminfo | head -40") }
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.d5_macro)) {
            OutlinedTextField(
                value = macro,
                onValueChange = { macro = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 100.dp),
                label = { Text(".amtprofile") }
            )
            ChipFlow {
                ActionBtn(stringResource(R.string.d5_run_macro), primary = true) {
                    val cmds = macro.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
                    if (cmds.isEmpty()) runner.setText("Macro is empty") else runner.runAll(cmds)
                }
                ActionBtn(stringResource(R.string.d5_save_macro)) {
                    Prefs.put(ctx, "macro_text", macro)
                    runner.setText("[ok] " + ctx.getString(R.string.saved))
                }
            }
            OutBox(runner.output)
        }
    }
}

@Composable
private fun FlagRow(title: String, runner: Runner, onCmd: List<String>, offCmd: List<String>) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        ActionBtn(stringResource(R.string.on)) { runner.runAll(onCmd) }
        Spacer(Modifier.width(6.dp))
        ActionBtn(stringResource(R.string.off)) { runner.runAll(offCmd) }
    }
}

@Composable
fun Deck6Screen() {
    val ctx = LocalContext.current
    val runner = rememberRunner()

    ScreenColumn {
        SectionCard(stringResource(R.string.deck_flags)) {
            FlagRow(
                stringResource(R.string.d6_freeform),
                runner,
                listOf("settings put global enable_freeform_support 1", "settings put global force_resizable_activities 1"),
                listOf("settings put global enable_freeform_support 0", "settings put global force_resizable_activities 0")
            )
            FlagRow(
                stringResource(R.string.d6_desktop),
                runner,
                listOf("settings put global force_desktop_mode_on_external_displays 1"),
                listOf("settings put global force_desktop_mode_on_external_displays 0")
            )
            FlagRow(
                stringResource(R.string.d6_predictive),
                runner,
                listOf("settings put global predictive_back_enabled 1"),
                listOf("settings put global predictive_back_enabled 0")
            )
            ChipFlow {
                ActionBtn(stringResource(R.string.d6_tuner)) { runner.run("am start -n com.android.systemui/.tuner.TunerActivity") }
                ActionBtn(stringResource(R.string.d6_radio)) { runner.run("am start -a android.intent.action.MAIN -n com.android.phone/.settings.RadioInfo") }
                ActionBtn(stringResource(R.string.d6_gms)) { runner.run("am start -n com.google.android.gms/.flag.FlagTogglerActivity") }
                ActionBtn(stringResource(R.string.d6_dial_code)) {
                    copyText(ctx, "*#*#4636#*#*")
                    try {
                        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:*%23*%234636%23*%23*"))
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        ctx.startActivity(intent)
                    } catch (e: Exception) {
                        // ignore
                    }
                    runner.setText("[ok] " + ctx.getString(R.string.d6_dial_code))
                }
            }
            OutBox(runner.output)
        }
    }
}
