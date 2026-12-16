package com.light.multitool

import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HardwareScreen() {
    val ctx = LocalContext.current
    val runner = rememberRunner()
    var hw by remember { mutableStateOf<HwInfo?>(null) }
    var refTab by remember { mutableStateOf(0) }
    var overlay by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(Unit) {
        hw = collectHardware(ctx)
    }

    Box(Modifier.fillMaxSize()) {
        ScreenColumn {
            SectionCard(stringResource(R.string.hw_cpu)) {
                val h = hw
                if (h == null) {
                    Text(stringResource(R.string.loading))
                } else {
                    KeyVal(stringResource(R.string.cc_soc), h.soc)
                    KeyVal("ABI", h.abis)
                    KeyVal(stringResource(R.string.hw_cores), h.cores.size.toString())
                    h.cores.forEach { c -> KeyVal("CPU ${c.index}", "${c.cur} / ${c.max}") }
                    KeyVal(stringResource(R.string.hw_memory), "${h.memAvail} / ${h.memTotal}")
                }
            }

            SectionCard(stringResource(R.string.hw_display)) {
                val h = hw
                if (h == null) {
                    Text(stringResource(R.string.loading))
                } else {
                    KeyVal("Resolution", h.resolution)
                    KeyVal("Density", h.density)
                    KeyVal(stringResource(R.string.hw_hdr), h.hdr)
                    KeyVal(stringResource(R.string.hw_wide_color), stringResource(if (h.wideColor) R.string.yes else R.string.no))
                    KeyVal(stringResource(R.string.hw_modes), h.modes.joinToString("\n"))
                }
                Text(stringResource(R.string.hw_uniformity), style = MaterialTheme.typography.bodyMedium)
                ChipFlow {
                    listOf(
                        "White" to Color.White,
                        "Gray" to Color(0xFF808080),
                        "Red" to Color.Red,
                        "Green" to Color.Green,
                        "Blue" to Color.Blue
                    ).forEach { (name, color) ->
                        ActionBtn(name) { overlay = color.toArgb() }
                    }
                }
            }

            SectionCard(stringResource(R.string.hw_sensors)) {
                val h = hw
                if (h == null) Text(stringResource(R.string.loading))
                else Text(h.sensors.joinToString("\n"), style = MaterialTheme.typography.bodySmall)
            }

            SectionCard(stringResource(R.string.hw_network)) {
                val h = hw
                if (h == null) {
                    Text(stringResource(R.string.loading))
                } else {
                    KeyVal(stringResource(R.string.hw_transport), h.transport)
                    KeyVal(stringResource(R.string.hw_operator), h.operator)
                    KeyVal("Link", h.link)
                }
                ActionBtn(stringResource(R.string.hw_ping)) { runner.run("ping -c 3 1.1.1.1", root = false) }
                OutBox(runner.output)
            }

            SectionCard(stringResource(R.string.hw_perm_audit)) {
                ActionBtn(stringResource(R.string.run)) {
                    runner.run("dumpsys package | grep -E 'requested permissions|install permissions' | head -40", root = false)
                }
                OutBox(runner.output)
            }

            SectionCard(stringResource(R.string.hw_reference)) {
                SelectRow(
                    listOf(
                        0 to stringResource(R.string.hw_pinout),
                        1 to stringResource(R.string.hw_wire),
                        2 to stringResource(R.string.hw_obd)
                    ),
                    refTab,
                    { refTab = it }
                )
                when (refTab) {
                    0 -> RefData.pinouts.forEach { (k, v) -> KeyVal(k, v) }
                    1 -> RefData.wireGauge.forEach { (k, v) -> KeyVal(k, v) }
                    else -> RefData.obdCodes.forEach { (k, v) -> KeyVal(k, v) }
                }
            }
        }

        val ov = overlay
        if (ov != null) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(ov))
                    .clickable { overlay = null }
            )
        }
    }
}

@Composable
fun RootScreen() {
    val ctx = LocalContext.current
    val runner = rememberRunner()
    val scope = rememberCoroutineScope()
    var rootOk by remember { mutableStateOf<Boolean?>(null) }
    var governor by remember { mutableStateOf("") }
    var minFreq by remember { mutableStateOf("") }
    var maxFreq by remember { mutableStateOf("") }
    var uclamp by remember { mutableStateOf("") }
    var gpuPath by remember { mutableStateOf("/sys/class/kgsl/kgsl-3d0/devfreq/cur_freq") }
    var gpuValue by remember { mutableStateOf("") }
    var ioValue by remember { mutableStateOf("") }
    var swappiness by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf("") }
    var bootScript by remember { mutableStateOf("settings put global window_animation_scale 0.75") }

    LaunchedEffect(Unit) {
        rootOk = withContext(Dispatchers.IO) { Shell.refreshRoot() }
    }

    ScreenColumn {
        SectionCard(stringResource(R.string.root_status)) {
            val available = rootOk == true
            KeyVal(stringResource(R.string.root_status), stringResource(if (available) R.string.root_available else R.string.root_missing))
            Caption(stringResource(R.string.root_note))
            if (!available) {
                ActionBtn(stringResource(R.string.refresh)) {
                    scope.launch { rootOk = withContext(Dispatchers.IO) { Shell.refreshRoot() } }
                }
            }
        }

        SectionCard(stringResource(R.string.root_governor)) {
            Field(governor, { governor = it }, label = stringResource(R.string.root_governor), placeholder = "schedutil / performance / powersave")
            ChipFlow {
                ActionBtn(stringResource(R.string.read)) {
                    runner.run("cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_available_governors; echo; cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_governor")
                }
                ActionBtn(stringResource(R.string.apply)) {
                    if (governor.isNotBlank()) {
                        runner.run("for p in /sys/devices/system/cpu/cpu*/cpufreq/scaling_governor; do echo $governor > \$p; done; cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_governor")
                    }
                }
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.root_min_freq) + " / " + stringResource(R.string.root_max_freq)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(minFreq, { minFreq = it }, label = stringResource(R.string.root_min_freq), numeric = true, modifier = Modifier.weight(1f))
                Field(maxFreq, { maxFreq = it }, label = stringResource(R.string.root_max_freq), numeric = true, modifier = Modifier.weight(1f))
            }
            ChipFlow {
                ActionBtn(stringResource(R.string.read)) {
                    runner.run("cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_available_frequencies; echo; cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_min_freq; cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_max_freq")
                }
                ActionBtn(stringResource(R.string.apply)) {
                    val cmds = mutableListOf<String>()
                    if (minFreq.isNotBlank()) cmds += "for p in /sys/devices/system/cpu/cpu*/cpufreq/scaling_min_freq; do echo $minFreq > \$p; done"
                    if (maxFreq.isNotBlank()) cmds += "for p in /sys/devices/system/cpu/cpu*/cpufreq/scaling_max_freq; do echo $maxFreq > \$p; done"
                    if (cmds.isNotEmpty()) runner.runAll(cmds)
                }
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.root_uclamp)) {
            Field(uclamp, { uclamp = it }, label = stringResource(R.string.root_uclamp), numeric = true)
            ChipFlow {
                ActionBtn(stringResource(R.string.read)) {
                    runner.run("cat /proc/sys/kernel/sched_util_clamp_max; cat /proc/sys/kernel/sched_util_clamp_min")
                }
                ActionBtn(stringResource(R.string.apply)) {
                    if (uclamp.isNotBlank()) runner.run("echo $uclamp > /proc/sys/kernel/sched_util_clamp_max")
                }
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.root_gpu)) {
            Field(gpuPath, { gpuPath = it }, label = stringResource(R.string.root_path))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(gpuValue, { gpuValue = it }, label = stringResource(R.string.root_value), numeric = true, modifier = Modifier.weight(1f))
                ActionBtn(stringResource(R.string.apply)) {
                    if (gpuValue.isNotBlank()) runner.run("echo $gpuValue > $gpuPath")
                }
            }
            ChipFlow {
                ActionBtn(stringResource(R.string.read)) {
                    runner.run("ls /sys/class/devfreq 2>/dev/null; for f in /sys/class/devfreq/*/available_frequencies; do echo \$f; cat \$f; done 2>/dev/null | head -20; cat $gpuPath")
                }
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.root_io)) {
            Field(ioValue, { ioValue = it }, label = stringResource(R.string.root_value), placeholder = "mq-deadline / cfq / bfq / none")
            ChipFlow {
                ActionBtn(stringResource(R.string.read)) {
                    runner.run("for b in /sys/block/*/queue/scheduler; do echo \$b; cat \$b; done")
                }
                ActionBtn(stringResource(R.string.apply)) {
                    if (ioValue.isNotBlank()) runner.run("for p in /sys/block/*/queue/scheduler; do echo $ioValue > \$p; done")
                }
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.root_swappiness)) {
            Field(swappiness, { swappiness = it }, label = stringResource(R.string.root_swappiness), numeric = true)
            ChipFlow {
                ActionBtn(stringResource(R.string.read)) {
                    runner.run("cat /proc/sys/vm/swappiness; cat /proc/swaps; cat /sys/block/zram0/disksize 2>/dev/null")
                }
                ActionBtn(stringResource(R.string.apply)) {
                    if (swappiness.isNotBlank()) runner.run("echo $swappiness > /proc/sys/vm/swappiness")
                }
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.root_kcal)) {
            Field(kcal, { kcal = it }, label = "R G B", placeholder = "255 255 255")
            ChipFlow {
                ActionBtn(stringResource(R.string.read)) {
                    runner.run("cat /sys/devices/platform/kcal_ctrl.0/kcal 2>/dev/null; ls /sys/devices/platform 2>/dev/null | grep -i kcal")
                }
                ActionBtn(stringResource(R.string.apply)) {
                    if (kcal.isNotBlank()) runner.run("echo $kcal > /sys/devices/platform/kcal_ctrl.0/kcal")
                }
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.root_wakelocks)) {
            ActionBtn(stringResource(R.string.read)) {
                runner.run("dumpsys power | grep -iE 'wake lock|wakelock|mHolding' | head -30")
            }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.root_modules)) {
            ActionBtn(stringResource(R.string.read)) { runner.run("lsmod") }
            OutBox(runner.output)
        }

        SectionCard(stringResource(R.string.root_boot)) {
            OutlinedTextField(
                value = bootScript,
                onValueChange = { bootScript = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 80.dp),
                label = { Text("/data/adb/service.d/light_multitool_boot.sh") }
            )
            ChipFlow {
                ActionBtn(stringResource(R.string.root_install_boot), primary = true) {
                    val b64 = Base64.encodeToString((bootScript + "\n").toByteArray(), Base64.NO_WRAP)
                    runner.run("mkdir -p /data/adb/service.d && echo $b64 | base64 -d > /data/adb/service.d/light_multitool_boot.sh && chmod 755 /data/adb/service.d/light_multitool_boot.sh")
                }
                ActionBtn(stringResource(R.string.root_remove_boot)) {
                    runner.run("rm -f /data/adb/service.d/light_multitool_boot.sh")
                }
            }
            OutBox(runner.output)
        }
    }
}
