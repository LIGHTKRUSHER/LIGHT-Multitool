package com.example.data.update

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL

@Serializable
private data class GitHubAssetDto(
    val name: String = "",
    val browser_download_url: String = ""
)

@Serializable
private data class GitHubReleaseDto(
    val tag_name: String = "",
    val name: String = "",
    val body: String = "",
    val html_url: String = "",
    val published_at: String = "",
    val assets: List<GitHubAssetDto> = emptyList()
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(
        val latestVersion: String,
        val releaseNotes: String,
        val releaseUrl: String,
        val apkDownloadUrl: String?
    ) : UpdateCheckResult

    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object AppUpdateChecker {
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/LIGHTKRUSHER/LIGHT-Multitool/releases/latest"

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkForUpdate(): UpdateCheckResult = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL(LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "LIGHT-Multitool-Android/${BuildConfig.VERSION_NAME}")
            }

            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("HTTP $code")
            }

            val bodyText = connection.inputStream.bufferedReader().use { it.readText() }
            val release = json.decodeFromString<GitHubReleaseDto>(bodyText)
            val remoteVersion = release.tag_name.trim().removePrefix("v").removePrefix("V")
            val currentVersion = BuildConfig.VERSION_NAME.trim().removePrefix("v").removePrefix("V")

            if (remoteVersion.isNotEmpty() && isNewerVersion(remoteVersion, currentVersion)) {
                val apkAsset = release.assets.firstOrNull {
                    it.name.endsWith(".apk", ignoreCase = true)
                }?.browser_download_url
                UpdateCheckResult.UpdateAvailable(
                    latestVersion = remoteVersion,
                    releaseNotes = release.body.trim(),
                    releaseUrl = release.html_url,
                    apkDownloadUrl = apkAsset
                )
            } else {
                UpdateCheckResult.UpToDate(currentVersion)
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.localizedMessage ?: "Network error")
        } finally {
            connection?.disconnect()
        }
    }

    internal fun isNewerVersion(remote: String, current: String): Boolean {
        val rParts = remote.split(".", "-", "+").mapNotNull { it.toIntOrNull() }
        val cParts = current.split(".", "-", "+").mapNotNull { it.toIntOrNull() }
        val len = maxOf(rParts.size, cParts.size)
        for (i in 0 until len) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }
}
