package com.light.multitool

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

@Composable
fun DailyScreen(dailyTab: Int, onDailyTab: (Int) -> Unit) {
    var light by remember { mutableStateOf<Color?>(null) }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp)) {
                SelectRow(
                    items = listOf(
                        0 to stringResource(R.string.daily_media),
                        1 to stringResource(R.string.daily_crypto),
                        2 to stringResource(R.string.daily_ledger),
                        3 to stringResource(R.string.daily_pocket)
                    ),
                    selected = dailyTab,
                    onSelect = onDailyTab
                )
            }
            Box(Modifier.fillMaxSize()) {
                when (dailyTab) {
                    0 -> DailyMediaScreen()
                    1 -> DailyCryptoScreen()
                    2 -> DailyLedgerScreen()
                    else -> DailyPocketScreen(onLight = { light = it })
                }
            }
        }

        val lc = light
        if (lc != null) {
            val view = LocalView.current
            DisposableEffect(lc) {
                val w = view.context.findActivity()?.window
                val old = w?.attributes?.screenBrightness
                if (w != null) {
                    val lp = w.attributes
                    lp.screenBrightness = 1f
                    w.attributes = lp
                }
                onDispose {
                    if (w != null) {
                        val lp = w.attributes
                        lp.screenBrightness = old ?: -1f
                        w.attributes = lp
                    }
                }
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(lc)
                    .clickable { light = null },
                contentAlignment = Alignment.Center
            ) {
                Text(stringResource(R.string.close), color = if (lc == Color.White) Color.Black else Color.White)
            }
        }
    }
}

@Composable
fun DailyMediaScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var exif by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }
    var message by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            photoUri = uri
            scope.launch {
                val pair = withContext(Dispatchers.IO) {
                    MediaTools.exifSummary(ctx, uri) to MediaTools.decodeBitmap(ctx, uri)
                }
                exif = pair.first
                preview = pair.second
            }
        }
    }

    var url by remember { mutableStateOf("https://example.com/page?utm_source=chat&fbclid=abc&id=42") }
    var cleaned by remember { mutableStateOf("") }
    var removed by remember { mutableStateOf<List<String>>(emptyList()) }
    var qr by remember { mutableStateOf<Bitmap?>(null) }

    ScreenColumn {
        SectionCard(stringResource(R.string.media_cleaner)) {
            ActionBtn(stringResource(R.string.media_pick)) {
                picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            preview?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp),
                    contentScale = ContentScale.Fit
                )
            }
            if (exif.isNotBlank()) {
                Text(stringResource(R.string.media_meta), style = MaterialTheme.typography.bodyMedium)
                OutBox(exif)
            }
            photoUri?.let { uri ->
                ActionBtn(stringResource(R.string.media_strip), primary = true) {
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) { MediaTools.stripExifAndSave(ctx, uri) }
                        message = if (saved != null) ctx.getString(R.string.saved) + ": " + saved.toString()
                        else ctx.getString(R.string.failed)
                    }
                }
            }
            if (message.isNotBlank()) Caption(message)
        }

        SectionCard(stringResource(R.string.link_cleaner)) {
            Field(url, { url = it }, label = stringResource(R.string.link_url))
            ActionBtn(stringResource(R.string.link_clean), primary = true) {
                val (c, r) = MediaTools.cleanLink(url)
                cleaned = c
                removed = r
                qr = null
            }
            if (cleaned.isNotBlank()) {
                OutBox(cleaned)
                if (removed.isNotEmpty()) {
                    Caption(stringResource(R.string.link_removed) + ": " + removed.joinToString(", "))
                }
                ChipFlow {
                    ActionBtn(stringResource(R.string.copy)) {
                        copyText(ctx, cleaned)
                        message = ctx.getString(R.string.copied)
                    }
                    ActionBtn(stringResource(R.string.link_make_qr)) { qr = MediaTools.qrBitmap(cleaned) }
                }
            }
            qr?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(240.dp),
                    contentScale = ContentScale.Fit
                )
                ActionBtn(stringResource(R.string.link_save_qr)) {
                    scope.launch {
                        val saved = withContext(Dispatchers.IO) {
                            saveImageToGallery(ctx, bmp, "qr_" + System.currentTimeMillis() + ".png", "image/png")
                        }
                        message = if (saved != null) ctx.getString(R.string.saved) + ": " + saved.toString()
                        else ctx.getString(R.string.failed)
                    }
                }
            }
            if (message.isNotBlank()) Caption(message)
        }
    }
}

private fun loadAccounts(ctx: Context): List<TotpAccount> {
    return try {
        val arr = JSONArray(Prefs.str(ctx, "totp_accounts", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            TotpAccount(
                o.optString("label"),
                o.optString("secret"),
                o.optInt("digits", 6),
                o.optInt("period", 30),
                o.optString("algo", "HmacSHA1")
            )
        }
    } catch (e: Exception) {
        emptyList()
    }
}

private fun saveAccounts(ctx: Context, list: List<TotpAccount>) {
    try {
        val arr = JSONArray()
        list.forEach { a ->
            arr.put(
                JSONObject()
                    .put("label", a.label)
                    .put("secret", a.secret)
                    .put("digits", a.digits)
                    .put("period", a.period)
                    .put("algo", a.algo)
            )
        }
        Prefs.put(ctx, "totp_accounts", arr.toString())
    } catch (e: Exception) {
        // ignore
    }
}

@Composable
fun DailyCryptoScreen() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var accounts by remember { mutableStateOf(loadAccounts(ctx)) }
    var label by remember { mutableStateOf("") }
    var secretInput by remember { mutableStateOf("") }
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }

    var aesInput by remember { mutableStateOf("") }
    var aesPass by remember { mutableStateOf("") }
    var aesOut by remember { mutableStateOf("") }
    var fileEncrypt by remember { mutableStateOf(true) }
    var message by remember { mutableStateOf("") }

    var scanBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pdfs by remember { mutableStateOf(MediaTools.listPdfs(ctx)) }
    var viewer by remember { mutableStateOf<Pair<File, Int>?>(null) }
    var viewerBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var viewerPages by remember { mutableStateOf(0) }

    val openDoc = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (aesPass.isEmpty()) {
            message = ctx.getString(R.string.aes_pass)
        } else {
            scope.launch {
                message = withContext(Dispatchers.IO) {
                    try {
                        val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        if (bytes == null) {
                            "No data"
                        } else {
                            val outDir = File(ctx.getExternalFilesDir(null), "vault")
                            outDir.mkdirs()
                            val name = "file_" + System.currentTimeMillis()
                            if (fileEncrypt) {
                                val out = File(outDir, name + ".enc")
                                out.writeBytes(Crypto.encrypt(aesPass, bytes))
                                ctx.getString(R.string.aes_file_out) + ": " + out.absolutePath
                            } else {
                                val out = File(outDir, name + ".dec")
                                out.writeBytes(Crypto.decrypt(aesPass, bytes))
                                ctx.getString(R.string.aes_file_out) + ": " + out.absolutePath
                            }
                        }
                    } catch (e: Exception) {
                        "ERR: " + (e.message ?: "")
                    }
                }
            }
        }
    }

    val scanPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            scope.launch {
                scanBitmap = withContext(Dispatchers.IO) { MediaTools.decodeBitmap(ctx, uri) }
            }
        }
    }

    ScreenColumn {
        SectionCard(stringResource(R.string.totp_title)) {
            accounts.forEach { acc ->
                val code = Crypto.totp(acc.secret, now, acc.period, acc.digits, acc.algo)
                val left = Crypto.secondsLeft(acc.period, now)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(acc.label, style = MaterialTheme.typography.bodyMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (code.isEmpty()) "—" else code,
                            style = MaterialTheme.typography.titleLarge,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.weight(1f)
                        )
                        Caption("$left s")
                    }
                    ChipFlow {
                        ActionBtn(stringResource(R.string.copy)) {
                            if (code.isNotEmpty()) {
                                copyText(ctx, code)
                                message = ctx.getString(R.string.copied)
                            }
                        }
                        ActionBtn(stringResource(R.string.delete)) {
                            accounts = accounts.filterNot { it.label == acc.label && it.secret == acc.secret }
                            saveAccounts(ctx, accounts)
                        }
                    }
                }
            }
            Field(label, { label = it }, label = stringResource(R.string.totp_label))
            Field(secretInput, { secretInput = it }, label = stringResource(R.string.totp_secret))
            ActionBtn(stringResource(R.string.totp_add), primary = true) {
                if (secretInput.isNotBlank()) {
                    val parsed = Crypto.parseTotpInput(secretInput)
                    val acc = parsed.copy(label = label.ifBlank { parsed.label })
                    if (acc.secret.isNotBlank()) {
                        accounts = accounts + acc
                        saveAccounts(ctx, accounts)
                        label = ""
                        secretInput = ""
                    }
                }
            }
        }

        SectionCard(stringResource(R.string.aes_title)) {
            OutlinedTextField(
                value = aesInput,
                onValueChange = { aesInput = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 80.dp),
                label = { Text(stringResource(R.string.aes_text)) }
            )
            Field(aesPass, { aesPass = it }, label = stringResource(R.string.aes_pass))
            ChipFlow {
                ActionBtn(stringResource(R.string.aes_encrypt), primary = true) {
                    if (aesPass.isNotEmpty() && aesInput.isNotEmpty()) {
                        scope.launch {
                            aesOut = withContext(Dispatchers.IO) {
                                try {
                                    Crypto.encryptText(aesPass, aesInput)
                                } catch (e: Exception) {
                                    "ERR: " + (e.message ?: "")
                                }
                            }
                        }
                    }
                }
                ActionBtn(stringResource(R.string.aes_decrypt)) {
                    if (aesPass.isNotEmpty() && aesInput.isNotEmpty()) {
                        scope.launch {
                            aesOut = withContext(Dispatchers.IO) {
                                try {
                                    Crypto.decryptText(aesPass, aesInput)
                                } catch (e: Exception) {
                                    "ERR: " + (e.message ?: "")
                                }
                            }
                        }
                    }
                }
            }
            OutBox(aesOut)
            if (aesOut.isNotBlank()) {
                ActionBtn(stringResource(R.string.copy)) {
                    copyText(ctx, aesOut)
                    message = ctx.getString(R.string.copied)
                }
            }
            Text(stringResource(R.string.aes_file), style = MaterialTheme.typography.bodyMedium)
            ChipFlow {
                ActionBtn(stringResource(R.string.aes_encrypt) + " / " + stringResource(R.string.aes_pick_file)) {
                    fileEncrypt = true
                    openDoc.launch(arrayOf("*/*"))
                }
                ActionBtn(stringResource(R.string.aes_decrypt) + " / " + stringResource(R.string.aes_pick_file)) {
                    fileEncrypt = false
                    openDoc.launch(arrayOf("*/*"))
                }
            }
        }

        SectionCard(stringResource(R.string.scan_title)) {
            ActionBtn(stringResource(R.string.scan_pick)) {
                scanPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
            scanBitmap?.let { bmp ->
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                    contentScale = ContentScale.Fit
                )
                ActionBtn(stringResource(R.string.scan_enhance), primary = true) {
                    scope.launch {
                        val file = withContext(Dispatchers.IO) {
                            val src = scanBitmap ?: return@withContext null
                            MediaTools.savePdf(ctx, MediaTools.enhance(src), "scan_" + System.currentTimeMillis() + ".pdf")
                        }
                        if (file != null) {
                            pdfs = MediaTools.listPdfs(ctx)
                            message = ctx.getString(R.string.saved) + ": " + file.name
                        } else {
                            message = ctx.getString(R.string.failed)
                        }
                    }
                }
            }
            Text(stringResource(R.string.scan_saved), style = MaterialTheme.typography.bodyMedium)
            if (pdfs.isEmpty()) {
                Caption(stringResource(R.string.none))
            } else {
                pdfs.forEach { f ->
                    ActionBtn(f.name, modifier = Modifier.fillMaxWidth()) {
                        viewer = f to 0
                        viewerPages = MediaTools.pdfPageCount(f)
                        viewerBitmap = MediaTools.renderPdf(f, 0)
                    }
                }
            }
        }

        if (message.isNotBlank()) Caption(message)
    }

    val vw = viewer
    if (vw != null) {
        AlertDialog(
            onDismissRequest = { viewer = null },
            title = { Text(vw.first.name) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    viewerBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(320.dp),
                            contentScale = ContentScale.Fit
                        )
                    }
                    Caption(stringResource(R.string.scan_page) + ": " + (vw.second + 1) + " / " + viewerPages)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ActionBtn("<") {
                            if (vw.second > 0) {
                                val p = vw.second - 1
                                viewer = vw.first to p
                                viewerBitmap = MediaTools.renderPdf(vw.first, p)
                            }
                        }
                        ActionBtn(">") {
                            if (vw.second + 1 < viewerPages) {
                                val p = vw.second + 1
                                viewer = vw.first to p
                                viewerBitmap = MediaTools.renderPdf(vw.first, p)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewer = null }) { Text(stringResource(R.string.close)) }
            }
        )
    }
}
