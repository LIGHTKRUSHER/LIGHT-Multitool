package com.example.data.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

data class ApkIntegrityReport(
    val packageName: String,
    val versionName: String,
    val apkSha256: String,
    val certSha256: String
)

class SecurityHardeningManager(context: Context) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("light_security_prefs", Context.MODE_PRIVATE)

    fun getThemeMode(): AppThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, AppThemeMode.OLED_STEALTH.name)
        return runCatching { AppThemeMode.valueOf(raw ?: "") }.getOrDefault(AppThemeMode.OLED_STEALTH)
    }

    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun isBiometricLockEnabled(): Boolean = prefs.getBoolean(KEY_BIOMETRIC_LOCK, false)

    fun setBiometricLockEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_LOCK, enabled).apply()
    }

    fun isDemoMaskEnabled(): Boolean = prefs.getBoolean(KEY_DEMO_MASK, false)

    fun setDemoMaskEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_DEMO_MASK, enabled).apply()
    }

    fun isFlagSecureEnabled(): Boolean = prefs.getBoolean(KEY_FLAG_SECURE, false)

    fun setFlagSecureEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_FLAG_SECURE, enabled).apply()
    }

    fun getPinnedToolIds(): List<String> {
        val stored = prefs.getString(KEY_PINNED_TOOLS, null)
        if (stored.isNullOrBlank()) return DEFAULT_PINS
        val parsed = stored.split(",").filter { it.isNotBlank() }
        return if (parsed.isEmpty()) DEFAULT_PINS else parsed.take(4)
    }

    fun setPinnedToolIds(ids: List<String>) {
        prefs.edit().putString(KEY_PINNED_TOOLS, ids.take(4).joinToString(",")).apply()
    }

    fun canAuthenticate(): Boolean {
        val manager = BiometricManager.from(appContext)
        val res = manager.canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
        )
        return res == BiometricManager.BIOMETRIC_SUCCESS
    }

    fun promptBiometric(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    onSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    onError(errString.toString())
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        prompt.authenticate(info)
    }

    suspend fun computeApkIntegrity(): ApkIntegrityReport = withContext(Dispatchers.IO) {
        val pkgName = appContext.packageName
        val pm = appContext.packageManager
        val pkgInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(pkgName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(pkgName, PackageManager.GET_SIGNATURES)
        }

        val apkSha256 = runCatching {
            val file = File(appContext.applicationInfo.sourceDir)
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(8192)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }.getOrDefault("Unavailable")

        val certBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo.signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            pkgInfo.signatures?.firstOrNull()?.toByteArray()
        }

        val certSha256 = if (certBytes != null) {
            MessageDigest.getInstance("SHA-256").digest(certBytes)
                .joinToString(":") { "%02X".format(it) }
        } else {
            "Unavailable"
        }

        ApkIntegrityReport(
            packageName = pkgName,
            versionName = pkgInfo.versionName ?: "1.0.0",
            apkSha256 = apkSha256,
            certSha256 = certSha256
        )
    }

    companion object {
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_BIOMETRIC_LOCK = "biometric_lock"
        private const val KEY_DEMO_MASK = "demo_mask"
        private const val KEY_FLAG_SECURE = "flag_secure"
        private const val KEY_PINNED_TOOLS = "pinned_tools"

        val DEFAULT_PINS = listOf("light_studio", "shizuku_root", "media_scrubber", "sensors_db")
    }
}
