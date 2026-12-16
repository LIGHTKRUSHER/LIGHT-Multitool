package com.light.multitool

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay
import java.security.MessageDigest

@Composable
fun SecurityScreen(
    activity: Activity,
    themeMode: String,
    onTheme: (String) -> Unit,
    compact: Boolean,
    onCompact: (Boolean) -> Unit,
    demo: Boolean,
    onDemo: (Boolean) -> Unit,
    onWipe: () -> Unit
) {
    val ctx = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var pinConfirm by remember { mutableStateOf("") }
    var duressPin by remember { mutableStateOf("") }
    var lockEnabled by remember { mutableStateOf(Lock.isEnabled(ctx)) }
    var biometric by remember { mutableStateOf(Prefs.bool(ctx, "biometric", false)) }
    var timeout by remember { mutableStateOf(Prefs.int(ctx, "lock_timeout", 0)) }
    var secureLock by remember { mutableStateOf(Prefs.bool(ctx, "secure_lock", true)) }
    var usbAlert by remember { mutableStateOf(Prefs.bool(ctx, "usb_alert", false)) }
    var message by remember { mutableStateOf("") }
    var showWipe by remember { mutableStateOf(false) }
    var usbDevices by remember { mutableStateOf<List<String>>(emptyList()) }
    var usbConnected by remember { mutableStateOf(false) }
    val usbManager = remember { ctx.getSystemService(UsbManager::class.java) }
    val canBio = remember { Lock.canBiometric(ctx) }
    val signature = remember {
        try {
            val info = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val certs = info.signingInfo?.apkContentsSigners
            certs?.joinToString("\n") { sig ->
                MessageDigest.getInstance("SHA-256").digest(sig.toByteArray()).joinToString(":") { "%02X".format(it) }
            } ?: "—"
        } catch (e: Exception) {
            "—"
        }
    }

    LaunchedEffect(usbAlert) {
        var last = -1
        while (true) {
            val list = try {
                usbManager.deviceList.values.map { it.productName ?: it.deviceName ?: "USB" }
            } catch (e: Exception) {
                emptyList()
            }
            usbDevices = list
            usbConnected = list.isNotEmpty()
            if (last >= 0 && list.size > last && usbAlert) {
                message = ctx.getString(R.string.sec_usb_alert)
            }
            last = list.size
            delay(2000)
        }
    }

    ScreenColumn {
        SectionCard(stringResource(R.string.sec_theme)) {
            SelectRow(
                listOf(
                    "OLED" to stringResource(R.string.theme_oled),
                    "MATERIAL" to stringResource(R.string.theme_material),
                    "MONO" to stringResource(R.string.theme_mono)
                ),
                themeMode,
                onTheme
            )
        }

        SectionCard(stringResource(R.string.sec_lock)) {
            KeyVal(stringResource(R.string.sec_lock), stringResource(if (lockEnabled) R.string.sec_lock_on else R.string.sec_lock_off))
            Field(pin, { pin = it.filter { ch -> ch.isDigit() } }, label = stringResource(R.string.sec_pin), numeric = true)
            Field(pinConfirm, { pinConfirm = it.filter { ch -> ch.isDigit() } }, label = stringResource(R.string.sec_pin_confirm), numeric = true)
            ChipFlow {
                ActionBtn(stringResource(R.string.sec_set_pin), primary = true) {
                    if (pin.length < 4) {
                        message = ctx.getString(R.string.sec_fill_pin)
                    } else if (pin != pinConfirm) {
                        message = ctx.getString(R.string.sec_pin_mismatch)
                    } else {
                        Lock.setPin(ctx, pin)
                        lockEnabled = true
                        pin = ""
                        pinConfirm = ""
                        message = ctx.getString(R.string.sec_lock_on)
                    }
                }
                ActionBtn(stringResource(R.string.sec_clear_pin)) {
                    Lock.disable(ctx)
                    lockEnabled = false
                    message = ctx.getString(R.string.sec_lock_off)
                }
            }
            Field(duressPin, { duressPin = it.filter { ch -> ch.isDigit() } }, label = stringResource(R.string.sec_duress), numeric = true)
            ActionBtn(stringResource(R.string.sec_set_duress)) {
                if (duressPin.length >= 4) {
                    Lock.setDuress(ctx, duressPin)
                    duressPin = ""
                    message = ctx.getString(R.string.saved)
                } else {
                    message = ctx.getString(R.string.sec_fill_pin)
                }
            }
            if (canBio) {
                ToggleRow(stringResource(R.string.sec_biometric), biometric) {
                    biometric = it
                    Prefs.put(ctx, "biometric", it)
                }
            } else {
                Caption(stringResource(R.string.sec_biometric_unavailable))
            }
            Text(stringResource(R.string.sec_timeout), style = MaterialTheme.typography.bodyMedium)
            SelectRow(
                listOf(
                    0 to stringResource(R.string.sec_timeout_0),
                    60 to stringResource(R.string.sec_timeout_1),
                    300 to stringResource(R.string.sec_timeout_2)
                ),
                timeout,
                {
                    timeout = it
                    Prefs.put(ctx, "lock_timeout", it)
                }
            )
        }

        SectionCard(stringResource(R.string.sec_display)) {
            ToggleRow(stringResource(R.string.sec_compact), compact, onCompact)
            ToggleRow(stringResource(R.string.sec_demo), demo, onDemo)
            ToggleRow(stringResource(R.string.sec_secure_lock), secureLock) {
                secureLock = it
                Prefs.put(ctx, "secure_lock", it)
            }
            ToggleRow(stringResource(R.string.sec_usb), usbAlert) {
                usbAlert = it
                Prefs.put(ctx, "usb_alert", it)
            }
            Caption(if (usbConnected) stringResource(R.string.sec_usb_connected) else stringResource(R.string.sec_usb_none))
            usbDevices.forEach { Caption(it) }
            Text(stringResource(R.string.sec_signature), style = MaterialTheme.typography.bodyMedium)
            OutBox(signature)
        }

        SectionCard(stringResource(R.string.sec_panic)) {
            Caption(stringResource(R.string.sec_panic_desc))
            ActionBtn(stringResource(R.string.sec_panic), primary = true) { showWipe = true }
        }

        if (message.isNotBlank()) Caption(message)
    }

    if (showWipe) {
        AlertDialog(
            onDismissRequest = { showWipe = false },
            title = { Text(stringResource(R.string.sec_panic)) },
            text = { Text(stringResource(R.string.sec_panic_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    showWipe = false
                    onWipe()
                }) { Text(stringResource(R.string.sec_panic)) }
            },
            dismissButton = {
                TextButton(onClick = { showWipe = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}
