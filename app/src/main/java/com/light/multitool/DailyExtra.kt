package com.light.multitool

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.MediaRecorder
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.io.File
import kotlin.math.log10

fun fmtDuration(totalSec: Long): String {
    val sec = if (totalSec < 0) 0 else totalSec
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

private fun convertUnits(category: String, v: Double): List<Pair<String, String>> {
    fun f(x: Double): String = if (kotlin.math.abs(x) >= 1000) "%.2f".format(x) else "%.4f".format(x)
    return when (category) {
        "length" -> listOf(
            "m" to f(v), "mm" to f(v * 1000), "cm" to f(v * 100), "km" to f(v / 1000),
            "in" to f(v / 0.0254), "ft" to f(v / 0.3048), "mi" to f(v / 1609.344)
        )
        "weight" -> listOf(
            "kg" to f(v), "g" to f(v * 1000), "lb" to f(v * 2.20462262),
            "oz" to f(v * 35.2739619), "t" to f(v / 1000)
        )
        "temp" -> listOf("°C" to f(v), "°F" to f(v * 9 / 5 + 32), "K" to f(v + 273.15))
        "volume" -> listOf(
            "L" to f(v), "mL" to f(v * 1000), "m³" to f(v / 1000),
            "gal" to f(v * 0.264172052), "cup" to f(v * 4.22675284)
        )
        else -> listOf(
            "m/s" to f(v), "km/h" to f(v * 3.6), "mph" to f(v * 2.23693629), "kn" to f(v * 1.94384449)
        )
    }
}

@Composable
fun DailyLedgerScreen() {
    val ctx = LocalContext.current
    var entries by remember { mutableStateOf(Ledger.load(ctx)) }
    var type by remember { mutableStateOf("expense") }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    var focusStart by remember { mutableStateOf(Prefs.str(ctx, "focus_start", "0").toLongOrNull() ?: 0L) }
    var focusTotal by remember { mutableStateOf(Prefs.str(ctx, "focus_total_s", "0").toLongOrNull() ?: 0L) }
    val focusElapsed = focusTotal + if (focusStart > 0) (now - focusStart) / 1000 else 0L

    var notifItems by remember { mutableStateOf(CaptureStore.load(ctx, "notifications.json")) }
    var clipItems by remember { mutableStateOf(CaptureStore.load(ctx, "clipboard.json")) }
    val notifEnabled = remember {
        val e = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners")
        e != null && e.contains(ctx.packageName)
    }

    DisposableEffect(Unit) {
        val cm = ctx.getSystemService(ClipboardManager::class.java)
        val listener = ClipboardManager.OnPrimaryClipChangedListener {
            try {
                val text = cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
                if (text.isNotBlank()) {
                    CaptureStore.add(ctx, "clipboard.json", text)
                    clipItems = CaptureStore.load(ctx, "clipboard.json")
                }
            } catch (e: Exception) {
                // ignore
            }
        }
        cm.addPrimaryClipChangedListener(listener)
        onDispose { cm.removePrimaryClipChangedListener(listener) }
    }

    ScreenColumn {
        SectionCard(stringResource(R.string.ledger_title)) {
            SelectRow(
                listOf(
                    "expense" to stringResource(R.string.ledger_expense),
                    "income" to stringResource(R.string.ledger_income),
                    "mileage" to stringResource(R.string.ledger_mileage)
                ),
                type,
                { type = it }
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(amount, { amount = it }, label = stringResource(R.string.ledger_amount), numeric = true, modifier = Modifier.weight(1f))
                Field(note, { note = it }, label = stringResource(R.string.ledger_note), modifier = Modifier.weight(1f))
            }
            ActionBtn(stringResource(R.string.ledger_add), primary = true) {
                val v = amount.toDoubleOrNull()
                if (v != null) {
                    Ledger.add(ctx, type, v, note)
                    entries = Ledger.load(ctx)
                    amount = ""
                    note = ""
                }
            }
            val expense = entries.filter { it.type == "expense" }.sumOf { it.amount }
            val income = entries.filter { it.type == "income" }.sumOf { it.amount }
            val dist = entries.filter { it.type == "mileage" }.sumOf { it.amount }
            KeyVal(stringResource(R.string.ledger_total), "%.2f".format(expense))
            KeyVal(stringResource(R.string.ledger_income_total), "%.2f".format(income))
            KeyVal(stringResource(R.string.ledger_mileage_total), "%.1f km".format(dist))
            entries.sortedByDescending { it.ts }.forEach { e ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        e.type + ": " + "%.2f".format(e.amount) + (if (e.note.isNotBlank()) " — " + e.note else ""),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    ActionBtn(stringResource(R.string.delete)) {
                        Ledger.remove(ctx, e.id)
                        entries = Ledger.load(ctx)
                    }
                }
            }
        }

        SectionCard(stringResource(R.string.focus_title)) {
            KeyVal(stringResource(R.string.focus_elapsed), fmtDuration(focusElapsed))
            ActionBtn(if (focusStart > 0) stringResource(R.string.stop) else stringResource(R.string.start), primary = true) {
                if (focusStart > 0) {
                    focusTotal = focusElapsed
                    focusStart = 0L
                    Prefs.put(ctx, "focus_total_s", focusTotal.toString())
                    Prefs.put(ctx, "focus_start", "0")
                } else {
                    focusStart = now
                    Prefs.put(ctx, "focus_start", now.toString())
                }
            }
        }

        SectionCard(stringResource(R.string.capture_title)) {
            Text(stringResource(R.string.capture_notif), style = MaterialTheme.typography.bodyMedium)
            if (!notifEnabled) {
                ActionBtn(stringResource(R.string.capture_enable)) {
                    try {
                        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        ctx.startActivity(intent)
                    } catch (e: Exception) {
                        // ignore
                    }
                }
            }
            ChipFlow {
                ActionBtn(stringResource(R.string.refresh)) { notifItems = CaptureStore.load(ctx, "notifications.json") }
                ActionBtn(stringResource(R.string.clear)) {
                    CaptureStore.clear(ctx, "notifications.json")
                    notifItems = emptyList()
                }
            }
            if (notifItems.isEmpty()) {
                Caption(stringResource(R.string.capture_empty))
            } else {
                notifItems.take(20).forEach { item ->
                    ActionBtn(item.text.take(100), modifier = Modifier.fillMaxWidth()) {
                        copyText(ctx, item.text)
                    }
                }
            }

            Text(stringResource(R.string.capture_clip), style = MaterialTheme.typography.bodyMedium)
            ChipFlow {
                ActionBtn(stringResource(R.string.refresh)) { clipItems = CaptureStore.load(ctx, "clipboard.json") }
                ActionBtn(stringResource(R.string.clear)) {
                    CaptureStore.clear(ctx, "clipboard.json")
                    clipItems = emptyList()
                }
            }
            if (clipItems.isEmpty()) {
                Caption(stringResource(R.string.capture_empty))
            } else {
                clipItems.take(20).forEach { item ->
                    ActionBtn(item.text.take(100), modifier = Modifier.fillMaxWidth()) {
                        copyText(ctx, item.text)
                    }
                }
            }
        }
    }
}

@Composable
fun DailyPocketScreen(onLight: (Color) -> Unit) {
    val ctx = LocalContext.current
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    // Interval timer
    var workSec by remember { mutableStateOf("30") }
    var restSec by remember { mutableStateOf("15") }
    var rounds by remember { mutableStateOf("8") }
    var intervalRunning by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf("work") }
    var remaining by remember { mutableStateOf(0) }
    var round by remember { mutableStateOf(1) }
    LaunchedEffect(intervalRunning) {
        if (!intervalRunning) return@LaunchedEffect
        while (intervalRunning) {
            delay(1000)
            val w = workSec.toIntOrNull() ?: 30
            val r = restSec.toIntOrNull() ?: 15
            val total = rounds.toIntOrNull() ?: 8
            if (remaining > 1) {
                remaining -= 1
            } else if (phase == "work") {
                if (r > 0) {
                    phase = "rest"
                    remaining = r
                } else if (round < total) {
                    round += 1
                    remaining = w
                } else {
                    intervalRunning = false
                }
            } else {
                if (round < total) {
                    round += 1
                    phase = "work"
                    remaining = w
                } else {
                    intervalRunning = false
                }
            }
        }
    }

    // Fasting timer
    var fastStart by remember { mutableStateOf(Prefs.str(ctx, "fast_start", "0").toLongOrNull() ?: 0L) }
    val fastElapsed = if (fastStart > 0) (now - fastStart) / 1000 else 0L

    // Stopwatch
    var swRunning by remember { mutableStateOf(false) }
    var swStart by remember { mutableStateOf(0L) }
    var swAccum by remember { mutableStateOf(0L) }
    var swLaps by remember { mutableStateOf(listOf<Long>()) }
    val swNow = swAccum + if (swRunning) (now - swStart) else 0L

    // Sensors: compass + level
    var azimuth by remember { mutableStateOf(0f) }
    var ax by remember { mutableStateOf(0f) }
    var ay by remember { mutableStateOf(0f) }
    val sm = remember { ctx.getSystemService(SensorManager::class.java) }
    DisposableEffect(Unit) {
        val rot = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                    try {
                        val matrix = FloatArray(9)
                        val orientation = FloatArray(3)
                        SensorManager.getRotationMatrixFromVector(matrix, event.values)
                        SensorManager.getOrientation(matrix, orientation)
                        var deg = Math.toDegrees(orientation[0].toDouble()).toFloat()
                        if (deg < 0) deg += 360f
                        azimuth = deg
                    } catch (e: Exception) {
                        // ignore
                    }
                } else if (event.sensor.type == Sensor.TYPE_ACCELEROMETER) {
                    ax = event.values[0]
                    ay = event.values[1]
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {
                // no-op
            }
        }
        if (rot != null) sm.registerListener(listener, rot, SensorManager.SENSOR_DELAY_UI)
        if (acc != null) sm.registerListener(listener, acc, SensorManager.SENSOR_DELAY_UI)
        onDispose { sm.unregisterListener(listener) }
    }

    // Sound meter
    var dbRunning by remember { mutableStateOf(false) }
    var db by remember { mutableStateOf(0.0) }
    val audioPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) dbRunning = true
    }
    LaunchedEffect(dbRunning) {
        if (!dbRunning) return@LaunchedEffect
        var rec: MediaRecorder? = null
        try {
            val r = if (Build.VERSION.SDK_INT >= 31) {
                MediaRecorder(ctx)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            rec = r
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.THREE_GPP)
            r.setOutputFile(File(ctx.cacheDir, "db.tmp").absolutePath)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AMR_NB)
            r.prepare()
            r.start()
            while (dbRunning) {
                delay(120)
                val amp = try { r.maxAmplitude } catch (e: Exception) { 0 }
                db = 20.0 * log10(amp.toDouble().coerceAtLeast(1.0))
            }
        } catch (e: Exception) {
            db = 0.0
        } finally {
            try { rec?.stop() } catch (e: Exception) { }
            try { rec?.release() } catch (e: Exception) { }
        }
    }

    // Unit converter
    var cat by remember { mutableStateOf("length") }
    var unitInput by remember { mutableStateOf("1") }

    // Light
    var torchOn by remember { mutableStateOf(false) }
    var sosOn by remember { mutableStateOf(false) }
    val camManager = remember { ctx.getSystemService(CameraManager::class.java) }
    fun setTorch(on: Boolean) {
        try {
            val list = camManager.cameraIdList
            val id = list.firstOrNull { cid ->
                camManager.getCameraCharacteristics(cid).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: list.firstOrNull()
            if (id != null) camManager.setTorchMode(id, on)
        } catch (e: Exception) {
            // ignore
        }
    }
    LaunchedEffect(sosOn) {
        if (!sosOn) return@LaunchedEffect
        try {
            while (sosOn) {
                for (len in listOf(150L, 150L, 150L, 450L, 450L, 450L, 150L, 150L, 150L)) {
                    if (!sosOn) break
                    setTorch(true)
                    delay(len)
                    setTorch(false)
                    delay(150L)
                }
                delay(600L)
            }
        } finally {
            setTorch(false)
        }
    }

    ScreenColumn {
        SectionCard(stringResource(R.string.pocket_interval)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Field(workSec, { workSec = it }, label = stringResource(R.string.pocket_work), numeric = true, modifier = Modifier.weight(1f))
                Field(restSec, { restSec = it }, label = stringResource(R.string.pocket_rest), numeric = true, modifier = Modifier.weight(1f))
                Field(rounds, { rounds = it }, label = stringResource(R.string.pocket_rounds), numeric = true, modifier = Modifier.weight(1f))
            }
            KeyVal(
                stringResource(if (phase == "work") R.string.pocket_work else R.string.pocket_rest),
                fmtDuration(remaining.toLong())
            )
            Caption(stringResource(R.string.pocket_round) + ": $round / $rounds")
            ChipFlow {
                ActionBtn(if (intervalRunning) stringResource(R.string.stop) else stringResource(R.string.start), primary = true) {
                    if (intervalRunning) {
                        intervalRunning = false
                    } else {
                        phase = "work"
                        round = 1
                        remaining = workSec.toIntOrNull() ?: 30
                        intervalRunning = true
                    }
                }
                ActionBtn(stringResource(R.string.reset)) {
                    intervalRunning = false
                    round = 1
                    phase = "work"
                    remaining = 0
                }
            }
        }

        SectionCard(stringResource(R.string.pocket_fasting)) {
            KeyVal(stringResource(R.string.focus_elapsed), fmtDuration(fastElapsed))
            ChipFlow {
                ActionBtn(if (fastStart > 0) stringResource(R.string.stop) else stringResource(R.string.start), primary = true) {
                    if (fastStart > 0) {
                        fastStart = 0L
                        Prefs.put(ctx, "fast_start", "0")
                    } else {
                        fastStart = now
                        Prefs.put(ctx, "fast_start", now.toString())
                    }
                }
                ActionBtn(stringResource(R.string.reset)) {
                    fastStart = 0L
                    Prefs.put(ctx, "fast_start", "0")
                }
            }
        }

        SectionCard(stringResource(R.string.pocket_stopwatch)) {
            Text(fmtDuration(swNow / 1000), style = MaterialTheme.typography.headlineSmall)
            ChipFlow {
                ActionBtn(
                    if (swRunning) stringResource(R.string.pause) else stringResource(R.string.start),
                    primary = true
                ) {
                    if (swRunning) {
                        swAccum += now - swStart
                        swRunning = false
                    } else {
                        swStart = now
                        swRunning = true
                    }
                }
                ActionBtn(stringResource(R.string.pocket_lap)) {
                    if (swNow > 0) swLaps = swLaps + swNow
                }
                ActionBtn(stringResource(R.string.reset)) {
                    swRunning = false
                    swAccum = 0L
                    swStart = 0L
                    swLaps = emptyList()
                }
            }
            swLaps.takeLast(8).forEach { lap ->
                Caption(fmtDuration(lap / 1000))
            }
        }

        SectionCard(stringResource(R.string.pocket_compass)) {
            KeyVal(stringResource(R.string.pocket_azimuth), "%.0f°".format(azimuth))
        }

        SectionCard(stringResource(R.string.pocket_level)) {
            LevelCanvas(ax, ay)
            Caption("X: %.2f  Y: %.2f".format(ax, ay))
        }

        SectionCard(stringResource(R.string.pocket_db)) {
            KeyVal("dB", "%.1f".format(db))
            ActionBtn(if (dbRunning) stringResource(R.string.stop) else stringResource(R.string.start), primary = true) {
                if (dbRunning) {
                    dbRunning = false
                } else if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                    dbRunning = true
                } else {
                    audioPerm.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }

        SectionCard(stringResource(R.string.pocket_convert)) {
            SelectRow(
                listOf(
                    "length" to stringResource(R.string.cat_length),
                    "weight" to stringResource(R.string.cat_weight),
                    "temp" to stringResource(R.string.cat_temp),
                    "volume" to stringResource(R.string.cat_volume),
                    "speed" to stringResource(R.string.cat_speed)
                ),
                cat,
                { cat = it }
            )
            Field(unitInput, { unitInput = it }, label = stringResource(R.string.pocket_value))
            val v = unitInput.toDoubleOrNull()
            if (v != null) {
                convertUnits(cat, v).forEach { (unit, value) -> KeyVal(unit, value) }
            }
        }

        SectionCard(stringResource(R.string.pocket_flash)) {
            ChipFlow {
                ActionBtn(
                    (if (torchOn) "- " else "+ ") + stringResource(R.string.pocket_torch),
                    primary = true
                ) {
                    torchOn = !torchOn
                    setTorch(torchOn)
                }
                ActionBtn((if (sosOn) stringResource(R.string.stop) else stringResource(R.string.pocket_sos))) {
                    if (!sosOn) torchOn = false
                    sosOn = !sosOn
                }
                ActionBtn(stringResource(R.string.pocket_screen_white)) { onLight(Color.White) }
                ActionBtn(stringResource(R.string.pocket_screen_red)) { onLight(Color.Red) }
            }
        }
    }
}

@Composable
private fun LevelCanvas(ax: Float, ay: Float) {
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(140.dp)
    ) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val radius = (size.height / 2f) - 8.dp.toPx()
        drawCircle(color = Color.Gray, radius = radius, center = Offset(cx, cy), style = Stroke(width = 2.dp.toPx()))
        drawCircle(
            color = Color.Gray.copy(alpha = 0.5f),
            radius = radius * 0.5f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx())
        )
        val maxTilt = 5f
        val ox = (ax.coerceIn(-maxTilt, maxTilt) / maxTilt) * radius * 0.7f
        val oy = (ay.coerceIn(-maxTilt, maxTilt) / maxTilt) * radius * 0.7f
        drawCircle(color = Color(0xFF22D3EE), radius = 14.dp.toPx(), center = Offset(cx + ox, cy + oy))
    }
}
