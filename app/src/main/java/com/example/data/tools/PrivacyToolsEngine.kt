package com.example.data.tools

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.util.Base64
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class ExifInspectionResult(
    val tags: List<Pair<String, String>>,
    val hasGps: Boolean
)

data class ScrubbedPhotoResult(
    val savedUri: Uri,
    val removedTagCount: Int
)

data class TotpCodeResult(
    val label: String,
    val code: String,
    val remainingSeconds: Int
)

object PrivacyToolsEngine {

    private val trackingParams = setOf(
        "fbclid", "gclid", "dclid", "msclkid", "twclid", "yclid",
        "mc_cid", "mc_eid", "igshid", "igsh", "si", "s", "ref",
        "ref_src", "ref_url", "spm", "wickedid", "_hsenc", "_hsmi",
        "vero_id", "oly_anon_id", "oly_enc_id", "rb_clickid"
    )

    fun cleanUrl(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ""
        return try {
            val uri = Uri.parse(trimmed)
            val queryNames = uri.queryParameterNames
            if (queryNames.isEmpty()) return trimmed
            val builder = uri.buildUpon().clearQuery()
            for (name in queryNames) {
                val lower = name.lowercase(Locale.US)
                if (lower.startsWith("utm_") || lower in trackingParams) continue
                for (value in uri.getQueryParameters(name)) {
                    builder.appendQueryParameter(name, value)
                }
            }
            builder.build().toString()
        } catch (_: Exception) {
            trimmed
        }
    }

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap? {
        if (content.isBlank()) return null
        return try {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.CHARACTER_SET to "UTF-8"
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            for (x in 0 until sizePx) {
                for (y in 0 until sizePx) {
                    bmp.setPixel(x, y, if (matrix.get(x, y)) AndroidColor.BLACK else AndroidColor.WHITE)
                }
            }
            bmp
        } catch (_: Exception) {
            null
        }
    }

    suspend fun inspectExif(context: Context, uri: Uri): ExifInspectionResult = withContext(Dispatchers.IO) {
        val found = mutableListOf<Pair<String, String>>()
        var hasGps = false
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val exif = ExifInterface(stream)
                val latLong = exif.latLong
                if (latLong != null) {
                    hasGps = true
                    found += "GPS" to String.format(Locale.US, "%.5f, %.5f", latLong[0], latLong[1])
                }
                val keys = listOf(
                    ExifInterface.TAG_MAKE,
                    ExifInterface.TAG_MODEL,
                    ExifInterface.TAG_DATETIME_ORIGINAL,
                    ExifInterface.TAG_DATETIME,
                    ExifInterface.TAG_SOFTWARE,
                    ExifInterface.TAG_LENS_MODEL,
                    ExifInterface.TAG_BODY_SERIAL_NUMBER,
                    ExifInterface.TAG_IMAGE_WIDTH,
                    ExifInterface.TAG_IMAGE_LENGTH
                )
                for (k in keys) {
                    val v = exif.getAttribute(k)
                    if (!v.isNullOrBlank()) {
                        found += k to v
                    }
                }
            }
        } catch (_: Exception) {
        }
        ExifInspectionResult(found, hasGps)
    }

    suspend fun scrubPhotoToGallery(
        context: Context,
        sourceUri: Uri,
        removedCount: Int
    ): ScrubbedPhotoResult? = withContext(Dispatchers.IO) {
        try {
            val bitmap = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            } ?: return@withContext null

            val fileName = "LIGHT_CLEAN_${System.currentTimeMillis()}.jpg"
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/LIGHT Multitool")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
            }

            val resolver = context.contentResolver
            val outUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext null

            resolver.openOutputStream(outUri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(outUri, values, null, null)
            }
            bitmap.recycle()
            ScrubbedPhotoResult(outUri, removedCount)
        } catch (_: Exception) {
            null
        }
    }

    fun encryptAesGcm(plainText: String, password: String): String? {
        if (plainText.isEmpty() || password.isEmpty()) return null
        return try {
            val random = SecureRandom()
            val salt = ByteArray(16).also { random.nextBytes(it) }
            val iv = ByteArray(12).also { random.nextBytes(it) }
            val key = deriveAesKey(password, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val combined = ByteArray(salt.size + iv.size + encrypted.size)
            System.arraycopy(salt, 0, combined, 0, salt.size)
            System.arraycopy(iv, 0, combined, salt.size, iv.size)
            System.arraycopy(encrypted, 0, combined, salt.size + iv.size, encrypted.size)
            Base64.getEncoder().encodeToString(combined)
        } catch (_: Exception) {
            null
        }
    }

    fun decryptAesGcm(base64Payload: String, password: String): String? {
        if (base64Payload.isBlank() || password.isEmpty()) return null
        return try {
            val combined = Base64.getDecoder().decode(base64Payload.trim())
            if (combined.size <= 28) return null
            val salt = combined.copyOfRange(0, 16)
            val iv = combined.copyOfRange(16, 28)
            val encrypted = combined.copyOfRange(28, combined.size)
            val key = deriveAesKey(password, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun deriveAesKey(password: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(password.toCharArray(), salt, 65536, 256)
        val secret = factory.generateSecret(spec)
        return SecretKeySpec(secret.encoded, "AES")
    }

    fun computeTotp(inputSecretOrUri: String, nowSeconds: Long = System.currentTimeMillis() / 1000L): TotpCodeResult? {
        val trimmed = inputSecretOrUri.trim()
        if (trimmed.isEmpty()) return null
        var label = "TOTP"
        var rawSecret = trimmed
        var period = 30L
        var digits = 6

        if (trimmed.startsWith("otpauth://", ignoreCase = true)) {
            val uri = Uri.parse(trimmed)
            val pathLabel = uri.path?.removePrefix("/")?.takeIf { it.isNotBlank() }
            val issuer = uri.getQueryParameter("issuer")
            label = listOfNotNull(issuer, pathLabel).distinct().joinToString(" • ").ifBlank { "TOTP" }
            rawSecret = uri.getQueryParameter("secret") ?: return null
            period = uri.getQueryParameter("period")?.toLongOrNull()?.coerceIn(10L, 120L) ?: 30L
            digits = uri.getQueryParameter("digits")?.toIntOrNull()?.coerceIn(6, 8) ?: 6
        }

        val keyBytes = decodeBase32(rawSecret) ?: return null
        if (keyBytes.isEmpty()) return null

        val counter = nowSeconds / period
        val remaining = (period - (nowSeconds % period)).toInt()
        val counterBytes = ByteBuffer.allocate(8).putLong(counter).array()

        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA1"))
        val hash = mac.doFinal(counterBytes)
        val offset = hash.last().toInt() and 0x0F
        val binary = ((hash[offset].toInt() and 0x7F) shl 24) or
            ((hash[offset + 1].toInt() and 0xFF) shl 16) or
            ((hash[offset + 2].toInt() and 0xFF) shl 8) or
            (hash[offset + 3].toInt() and 0xFF)

        var mod = 1
        repeat(digits) { mod *= 10 }
        val otp = (binary % mod).toString().padStart(digits, '0')
        return TotpCodeResult(label = label, code = otp, remainingSeconds = remaining)
    }

    private fun decodeBase32(input: String): ByteArray? {
        val clean = input.uppercase(Locale.US).replace(Regex("[^A-Z2-7]"), "")
        if (clean.isEmpty()) return null
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val output = ArrayList<Byte>()
        var buffer = 0
        var bitsLeft = 0
        for (ch in clean) {
            val idx = alphabet.indexOf(ch)
            if (idx < 0) return null
            buffer = (buffer shl 5) or idx
            bitsLeft += 5
            if (bitsLeft >= 8) {
                output.add(((buffer shr (bitsLeft - 8)) and 0xFF).toByte())
                bitsLeft -= 8
            }
        }
        return output.toByteArray()
    }
}
