package com.light.multitool

import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class TotpAccount(val label: String, val secret: String, val digits: Int = 6, val period: Int = 30, val algo: String = "HmacSHA1")

object Crypto {
    fun base32Decode(input: String): ByteArray {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"
        val s = input.uppercase().replace("=", "").replace(" ", "").replace("-", "")
        val out = ByteArrayOutputStream()
        var buffer = 0
        var bits = 0
        for (ch in s) {
            val v = alphabet.indexOf(ch)
            if (v < 0) continue
            buffer = (buffer shl 5) or v
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out.write((buffer shr bits) and 0xFF)
            }
        }
        return out.toByteArray()
    }

    fun totp(secret: String, atMillis: Long = System.currentTimeMillis(), period: Int = 30, digits: Int = 6, algo: String = "HmacSHA1"): String {
        return try {
            val key = base32Decode(secret)
            if (key.isEmpty()) return ""
            val counter = atMillis / 1000 / period
            val data = ByteBuffer.allocate(8).putLong(counter).array()
            val mac = Mac.getInstance(algo)
            mac.init(SecretKeySpec(key, algo))
            val hash = mac.doFinal(data)
            val offset = hash[hash.size - 1].toInt() and 0x0F
            val code = ((hash[offset].toInt() and 0x7F) shl 24) or
                ((hash[offset + 1].toInt() and 0xFF) shl 16) or
                ((hash[offset + 2].toInt() and 0xFF) shl 8) or
                (hash[offset + 3].toInt() and 0xFF)
            val mod = when (digits) {
                8 -> 100000000
                7 -> 10000000
                5 -> 100000
                else -> 1000000
            }
            (code % mod).toString().padStart(digits, '0')
        } catch (e: Exception) {
            ""
        }
    }

    fun secondsLeft(period: Int = 30, atMillis: Long = System.currentTimeMillis()): Int =
        period - ((atMillis / 1000) % period).toInt()

    private fun derive(pass: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(pass.toCharArray(), salt, 60000, 256)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    fun encrypt(pass: String, plain: ByteArray): ByteArray {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also { rnd.nextBytes(it) }
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, derive(pass, salt), GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(plain)
        return salt + iv + ct
    }

    fun decrypt(pass: String, blob: ByteArray): ByteArray {
        require(blob.size > 28) { "Bad data" }
        val salt = blob.copyOfRange(0, 16)
        val iv = blob.copyOfRange(16, 28)
        val ct = blob.copyOfRange(28, blob.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, derive(pass, salt), GCMParameterSpec(128, iv))
        return cipher.doFinal(ct)
    }

    fun encryptText(pass: String, text: String): String =
        Base64.encodeToString(encrypt(pass, text.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)

    fun decryptText(pass: String, blob: String): String =
        String(decrypt(pass, Base64.decode(blob.trim(), Base64.DEFAULT)), Charsets.UTF_8)

    fun parseTotpInput(input: String): TotpAccount {
        val s = input.trim()
        if (s.startsWith("otpauth://", true)) {
            return try {
                val uri = Uri.parse(s)
                val secret = uri.getQueryParameter("secret") ?: ""
                val label = uri.getQueryParameter("label")
                    ?: uri.lastPathSegment?.substringAfterLast(':')
                    ?: "Account"
                val digits = uri.getQueryParameter("digits")?.toIntOrNull() ?: 6
                val period = uri.getQueryParameter("period")?.toIntOrNull() ?: 30
                val algo = when (uri.getQueryParameter("algorithm")?.uppercase()) {
                    "SHA256" -> "HmacSHA256"
                    "SHA512" -> "HmacSHA512"
                    else -> "HmacSHA1"
                }
                TotpAccount(label, secret, digits, period, algo)
            } catch (e: Exception) {
                TotpAccount("Account", "", 6, 30, "HmacSHA1")
            }
        }
        return TotpAccount("Account", s.uppercase().replace(" ", ""), 6, 30, "HmacSHA1")
    }
}
