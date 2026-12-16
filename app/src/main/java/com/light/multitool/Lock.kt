package com.light.multitool

import android.content.Context
import androidx.biometric.BiometricManager
import java.security.MessageDigest

object Lock {
    fun hash(s: String): String =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    fun setPin(ctx: Context, pin: String) {
        Prefs.put(ctx, "pin_hash", hash(pin))
        Prefs.put(ctx, "lock_enabled", true)
    }

    fun setDuress(ctx: Context, pin: String) {
        Prefs.put(ctx, "duress_hash", hash(pin))
    }

    fun disable(ctx: Context) {
        Prefs.put(ctx, "lock_enabled", false)
    }

    fun isEnabled(ctx: Context): Boolean = Prefs.bool(ctx, "lock_enabled", false)

    fun verify(ctx: Context, pin: String): String {
        val h = hash(pin)
        val duress = Prefs.str(ctx, "duress_hash", "")
        val normal = Prefs.str(ctx, "pin_hash", "")
        if (duress.isNotEmpty() && h == duress) return "duress"
        if (normal.isNotEmpty() && h == normal) return "ok"
        return "none"
    }

    fun canBiometric(ctx: Context): Boolean =
        BiometricManager.from(ctx).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS

    fun wipeAll(ctx: Context) {
        val app = ctx.applicationContext
        try {
            Prefs.get(app).edit().clear().commit()
        } catch (e: Exception) {
            // ignore
        }
        try {
            app.filesDir.listFiles()?.forEach { it.deleteRecursively() }
        } catch (e: Exception) {
            // ignore
        }
        try {
            app.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        } catch (e: Exception) {
            // ignore
        }
        try {
            app.getExternalFilesDir(null)?.listFiles()?.forEach { it.deleteRecursively() }
        } catch (e: Exception) {
            // ignore
        }
    }
}
