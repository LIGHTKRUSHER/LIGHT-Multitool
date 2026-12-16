package com.light.multitool

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

object Prefs {
    private const val NAME = "light_prefs"

    fun get(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun str(ctx: Context, key: String, def: String = ""): String = get(ctx).getString(key, def) ?: def
    fun bool(ctx: Context, key: String, def: Boolean = false): Boolean = get(ctx).getBoolean(key, def)
    fun int(ctx: Context, key: String, def: Int = 0): Int = get(ctx).getInt(key, def)

    fun put(ctx: Context, key: String, value: String) {
        get(ctx).edit().putString(key, value).apply()
    }

    fun put(ctx: Context, key: String, value: Boolean) {
        get(ctx).edit().putBoolean(key, value).apply()
    }

    fun put(ctx: Context, key: String, value: Int) {
        get(ctx).edit().putInt(key, value).apply()
    }

    fun put(ctx: Context, key: String, value: Set<String>) {
        get(ctx).edit().putStringSet(key, value).apply()
    }

    fun strSet(ctx: Context, key: String): Set<String> = get(ctx).getStringSet(key, emptySet()) ?: emptySet()
}

object Shell {
    data class Result(val ok: Boolean, val output: String)

    @Volatile
    private var rootCache: Boolean? = null

    fun hasRoot(): Boolean {
        rootCache?.let { return it }
        val r = runOnce("id", true)
        val ok = r.ok && r.output.contains("uid=0")
        rootCache = ok
        return ok
    }

    fun refreshRoot(): Boolean {
        rootCache = null
        return hasRoot()
    }

    private fun runOnce(cmd: String, useSu: Boolean): Result {
        return try {
            val pb = if (useSu) ProcessBuilder("su", "-c", cmd) else ProcessBuilder("sh", "-c", cmd)
            pb.redirectErrorStream(true)
            val p = pb.start()
            val finished = p.waitFor(25, TimeUnit.SECONDS)
            if (!finished) {
                p.destroyForcibly()
                return Result(false, "timeout")
            }
            val out = p.inputStream.bufferedReader().use { it.readText() }.trim()
            Result(p.exitValue() == 0, out)
        } catch (e: Exception) {
            Result(false, e.message ?: "error")
        }
    }

    suspend fun exec(ctx: Context, cmd: String, root: Boolean = true): Result = withContext(Dispatchers.IO) {
        val useSu = root && hasRoot()
        runOnce(cmd, useSu)
    }
}

class Runner(private val ctx: Context, private val scope: CoroutineScope) {
    var output by mutableStateOf("")
    var busy by mutableStateOf(false)

    fun run(cmd: String, root: Boolean = true) {
        scope.launch {
            busy = true
            val r = Shell.exec(ctx, cmd, root)
            output = ((if (r.ok) "[ok] " else "[err] ") + r.output).trim()
            busy = false
        }
    }

    fun runAll(cmds: List<String>, root: Boolean = true) {
        scope.launch {
            busy = true
            val sb = StringBuilder()
            for (c in cmds) {
                val r = Shell.exec(ctx, c, root)
                sb.append(if (r.ok) "[ok] " else "[err] ").append(c).append('\n')
                if (r.output.isNotBlank()) sb.append(r.output).append('\n')
                sb.append('\n')
            }
            output = sb.toString().trim()
            busy = false
        }
    }

    fun setText(text: String) {
        output = text
    }
}

@Composable
fun rememberRunner(): Runner {
    val ctx = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    return remember { Runner(ctx, scope) }
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

fun copyText(ctx: Context, text: String) {
    val cm = ctx.getSystemService(ClipboardManager::class.java)
    cm.setPrimaryClip(ClipData.newPlainText("light", text))
}

fun saveImageToGallery(ctx: Context, bmp: Bitmap, name: String, mime: String = "image/jpeg"): Uri? {
    return try {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/LIGHT Multitool")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = ctx.contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        resolver.openOutputStream(uri)?.use { out ->
            val fmt = if (mime == "image/png") Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
            bmp.compress(fmt, 95, out)
        }
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        uri
    } catch (e: Exception) {
        null
    }
}

fun shareUri(ctx: Context, uri: Uri, type: String = "image/png") {
    try {
        val i = Intent(Intent.ACTION_SEND).apply {
            this.type = type
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(i, null)
        if (ctx !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(chooser)
    } catch (e: Exception) {
        // ignore
    }
}

fun readSmallFile(path: String): String {
    return try {
        val f = java.io.File(path)
        if (f.exists() && f.canRead()) f.readText().trim() else ""
    } catch (e: Exception) {
        ""
    }
}
