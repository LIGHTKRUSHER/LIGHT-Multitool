package com.example.data.privileged

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import io.github.muntashirakon.adb.android.AdbMdns
import org.bouncycastle.asn1.x500.X500NameBuilder
import org.bouncycastle.asn1.x500.style.BCStyle
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.Certificate
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

enum class PairingStage {
    PAIRING,
    DISCOVERING_PORT,
    CONNECTING,
    STARTING
}

enum class PairingError {
    UNSUPPORTED,
    SHIZUKU_NOT_INSTALLED,
    STARTER_NOT_FOUND,
    PAIRING_FAILED,
    PORT_NOT_FOUND,
    CONNECTION_FAILED,
    STARTER_FAILED,
    UNKNOWN
}

class ShizukuPairingException(
    val reason: PairingError,
    val detail: String? = null,
    cause: Throwable? = null
) : Exception(detail ?: reason.name, cause)

/**
 * Pairs this app with Android's Wireless Debugging daemon over loopback and uses the
 * resulting ADB connection to launch Shizuku's starter binary.
 */
class ShizukuAdbManager private constructor(private val appContext: Context) {

    private val lock = Any()

    @Volatile
    private var connectionManager: AbsAdbConnectionManager? = null

    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R

    fun hasShizukuInstalled(): Boolean = getShizukuApplicationInfo() != null

    /**
     * Discovers a port advertised by Android's mDNS/NSD service. Must not be called on the main thread.
     */
    fun discoverPort(serviceType: String, timeoutMs: Long): Int? {
        val mainHandler = Handler(Looper.getMainLooper())
        val latch = CountDownLatch(1)
        val portRef = AtomicInteger(-1)
        val mdnsRef = AtomicReference<AdbMdns?>(null)
        mainHandler.post {
            try {
                val mdns = AdbMdns(appContext, serviceType) { host, port ->
                    if (host != null && port in 1..65535 && portRef.compareAndSet(-1, port)) {
                        latch.countDown()
                    }
                }
                mdnsRef.set(mdns)
                mdns.start()
            } catch (_: Throwable) {
                latch.countDown()
            }
        }
        try {
            latch.await(timeoutMs.coerceAtLeast(1L), TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } finally {
            mainHandler.post {
                runCatching { mdnsRef.get()?.stop() }
            }
        }
        return portRef.get().takeIf { it in 1..65535 }
    }

    /**
     * Pairs with the Wireless Debugging pairing port, connects to the ADB TLS port and runs
     * libshizuku.so to start the Shizuku service. Blocking; call from a background thread.
     */
    fun pairAndStartShizuku(
        pairingPort: Int,
        pairingCode: String,
        onStage: (PairingStage) -> Unit
    ): String {
        if (!isSupported()) {
            throw ShizukuPairingException(PairingError.UNSUPPORTED)
        }
        val appInfo = getShizukuApplicationInfo()
            ?: throw ShizukuPairingException(PairingError.SHIZUKU_NOT_INSTALLED)
        val starterFile = File(appInfo.nativeLibraryDir, "libshizuku.so")
        if (!starterFile.exists()) {
            throw ShizukuPairingException(
                PairingError.STARTER_NOT_FOUND,
                "Missing ${starterFile.absolutePath}"
            )
        }
        val command = buildStarterCommand(starterFile.absolutePath, appInfo.sourceDir)

        synchronized(lock) {
            val manager = ensureConnectionManager()
            runCatching { manager.disconnect() }
            try {
                onStage(PairingStage.PAIRING)
                val paired = try {
                    manager.pair(LOOPBACK_HOST, pairingPort, pairingCode)
                } catch (e: Throwable) {
                    throw ShizukuPairingException(PairingError.PAIRING_FAILED, e.localizedMessage, e)
                }
                if (!paired) {
                    throw ShizukuPairingException(PairingError.PAIRING_FAILED)
                }

                onStage(PairingStage.DISCOVERING_PORT)
                val connectPort = discoverConnectPort()
                    ?: throw ShizukuPairingException(PairingError.PORT_NOT_FOUND)

                onStage(PairingStage.CONNECTING)
                val connected = try {
                    manager.connect(LOOPBACK_HOST, connectPort)
                } catch (e: Throwable) {
                    throw ShizukuPairingException(PairingError.CONNECTION_FAILED, e.localizedMessage, e)
                }
                if (!connected || !manager.isConnected) {
                    throw ShizukuPairingException(
                        PairingError.CONNECTION_FAILED,
                        "Timed out opening ADB connection"
                    )
                }

                onStage(PairingStage.STARTING)
                return try {
                    runStarterCommand(manager, command)
                } catch (e: ShizukuPairingException) {
                    throw e
                } catch (e: Throwable) {
                    throw ShizukuPairingException(PairingError.STARTER_FAILED, e.localizedMessage, e)
                }
            } finally {
                runCatching { manager.disconnect() }
            }
        }
    }

    private fun discoverConnectPort(): Int? {
        var attempt = 0
        while (attempt < 4) {
            val timeoutMs = if (attempt == 0) 4500L else 2500L
            val port = discoverPort(AdbMdns.SERVICE_TYPE_TLS_CONNECT, timeoutMs)
            if (port != null) return port
            attempt++
            if (attempt < 4) {
                try {
                    Thread.sleep(400L)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return null
                }
            }
        }
        return null
    }

    private fun runStarterCommand(manager: AbsAdbConnectionManager, command: String): String {
        val stream = try {
            manager.openStream("shell:$command")
        } catch (e: Throwable) {
            throw ShizukuPairingException(PairingError.STARTER_FAILED, e.localizedMessage, e)
        }
        val output = StringBuilder()
        val executor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "shizuku-starter-reader").apply { isDaemon = true }
        }
        val future = executor.submit(Runnable {
            try {
                val buffer = ByteArray(4096)
                while (true) {
                    val read = stream.read(buffer, 0, buffer.size)
                    if (read < 0) break
                    if (read > 0) {
                        synchronized(output) {
                            output.append(String(buffer, 0, read, Charsets.UTF_8))
                        }
                    }
                }
            } catch (_: Throwable) {
            }
        })
        try {
            future.get(STARTER_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (_: TimeoutException) {
            throw ShizukuPairingException(
                PairingError.STARTER_FAILED,
                "Timed out waiting for Shizuku starter"
            )
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw ShizukuPairingException(PairingError.STARTER_FAILED, "Interrupted", e)
        } catch (e: Throwable) {
            throw ShizukuPairingException(PairingError.STARTER_FAILED, e.localizedMessage, e)
        } finally {
            runCatching { stream.close() }
            executor.shutdownNow()
        }
        return synchronized(output) { output.toString() }
    }

    private fun ensureConnectionManager(): AbsAdbConnectionManager {
        connectionManager?.let { return it }
        synchronized(lock) {
            connectionManager?.let { return it }
            val (privateKey, certificate) = loadOrCreateKeyMaterial()
            val manager = ConnectionManager(privateKey, certificate, DEFAULT_DEVICE_NAME).apply {
                setHostAddress(LOOPBACK_HOST)
                setApi(Build.VERSION.SDK_INT)
                setTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                setThrowOnUnauthorised(true)
            }
            connectionManager = manager
            return manager
        }
    }

    private fun loadOrCreateKeyMaterial(): Pair<PrivateKey, X509Certificate> {
        val dir = File(appContext.noBackupFilesDir, "adb_keys")
        val identityFile = File(dir, "adb_identity.bin")
        if (identityFile.isFile) {
            try {
                DataInputStream(identityFile.inputStream()).use { input ->
                    val keyLength = input.readInt()
                    if (keyLength <= 0 || keyLength > MAX_IDENTITY_BYTES) {
                        throw IOException("Invalid key length")
                    }
                    val keyBytes = ByteArray(keyLength)
                    input.readFully(keyBytes)
                    val certLength = input.readInt()
                    if (certLength <= 0 || certLength > MAX_IDENTITY_BYTES) {
                        throw IOException("Invalid certificate length")
                    }
                    val certBytes = ByteArray(certLength)
                    input.readFully(certBytes)
                    val privateKey = KeyFactory.getInstance("RSA")
                        .generatePrivate(PKCS8EncodedKeySpec(keyBytes))
                    val certificate = CertificateFactory.getInstance("X.509")
                        .generateCertificate(certBytes.inputStream()) as X509Certificate
                    return privateKey to certificate
                }
            } catch (_: Throwable) {
                // Corrupt or unreadable identity; regenerate below.
            }
        }

        val keyPair = try {
            KeyPairGenerator.getInstance("RSA").apply {
                initialize(KEY_SIZE_BITS, SecureRandom())
            }.generateKeyPair()
        } catch (e: Throwable) {
            throw ShizukuPairingException(PairingError.UNKNOWN, "Unable to generate ADB key", e)
        }
        val certificate = try {
            createSelfSignedCertificate(keyPair)
        } catch (e: Throwable) {
            throw ShizukuPairingException(PairingError.UNKNOWN, "Unable to create ADB certificate", e)
        }
        try {
            if (!dir.exists()) dir.mkdirs()
            val tmpFile = File(dir, "adb_identity.tmp")
            DataOutputStream(tmpFile.outputStream()).use { output ->
                val keyBytes = keyPair.private.encoded
                val certBytes = certificate.encoded
                output.writeInt(keyBytes.size)
                output.write(keyBytes)
                output.writeInt(certBytes.size)
                output.write(certBytes)
                output.flush()
            }
            if (identityFile.exists()) identityFile.delete()
            if (!tmpFile.renameTo(identityFile)) {
                tmpFile.copyTo(identityFile, overwrite = true)
                tmpFile.delete()
            }
        } catch (e: Throwable) {
            throw ShizukuPairingException(PairingError.UNKNOWN, "Unable to save ADB key", e)
        }
        return keyPair.private to certificate
    }

    private fun createSelfSignedCertificate(keyPair: KeyPair): X509Certificate {
        val now = System.currentTimeMillis()
        val subject = X500NameBuilder(BCStyle.INSTANCE)
            .addRDN(BCStyle.CN, CERT_SUBJECT)
            .build()
        val serial = BigInteger(64, SecureRandom()).abs().add(BigInteger.ONE)
        val builder = JcaX509v3CertificateBuilder(
            subject,
            serial,
            Date(now - VALIDITY_SKEW_MS),
            Date(now + VALIDITY_MS),
            subject,
            keyPair.public
        )
        val signer = JcaContentSignerBuilder("SHA256withRSA").build(keyPair.private)
        return JcaX509CertificateConverter().getCertificate(builder.build(signer))
    }

    @Suppress("DEPRECATION")
    private fun getShizukuApplicationInfo(): ApplicationInfo? {
        val pm = appContext.packageManager
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(SHIZUKU_PACKAGE, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                pm.getApplicationInfo(SHIZUKU_PACKAGE, 0)
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun buildStarterCommand(starterPath: String, apkPath: String): String =
        "${shellQuote(starterPath)} --apk=${shellQuote(apkPath)}"

    private fun shellQuote(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"

    private class ConnectionManager(
        private val key: PrivateKey,
        private val cert: Certificate,
        private val name: String
    ) : AbsAdbConnectionManager() {
        override fun getPrivateKey(): PrivateKey = key

        override fun getCertificate(): Certificate = cert

        override fun getDeviceName(): String = name
    }

    companion object {
        private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val LOOPBACK_HOST = "127.0.0.1"
        private const val DEFAULT_DEVICE_NAME = "light-multitool"
        private const val CERT_SUBJECT = "CN=light-multitool"
        private const val KEY_SIZE_BITS = 2048
        private const val CONNECT_TIMEOUT_SECONDS = 12L
        private const val STARTER_TIMEOUT_SECONDS = 20L
        private const val MAX_IDENTITY_BYTES = 64 * 1024
        private const val VALIDITY_SKEW_MS = 24L * 60L * 60L * 1000L
        private const val VALIDITY_MS = 10L * 365L * 24L * 60L * 60L * 1000L

        @Volatile
        private var instance: ShizukuAdbManager? = null

        fun getInstance(context: Context): ShizukuAdbManager {
            return instance ?: synchronized(this) {
                instance ?: ShizukuAdbManager(context.applicationContext).also { instance = it }
            }
        }
    }
}
