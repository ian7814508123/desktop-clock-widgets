package com.ian.deskclockwidgets.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.ian.deskclockwidgets.config.AuthorConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val releaseNotes: String,
    val apkDownloadUrl: String?,
    val htmlUrl: String,
    val apkFileName: String
)

object AppUpdateManager {

    private const val CONNECT_TIMEOUT_MS = 12_000
    private const val READ_TIMEOUT_MS = 25_000
    private const val MAX_REDIRECTS = 5
    private const val UPDATES_DIR = "updates"

    suspend fun fetchLatestRelease(
        repo: String = AuthorConfig.GITHUB_REPO
    ): Result<ReleaseInfo> = withContext(Dispatchers.IO) {
        runCatching {
            require(repo.isNotBlank()) { "GitHub repository is not configured." }
            val apiUrl = "https://api.github.com/repos/$repo/releases/latest"
            val conn = openConnectionWithRedirects(
                urlString = apiUrl,
                headers = mapOf(
                    "Accept" to "application/vnd.github+json",
                    "User-Agent" to "DeskClockWidgets-Android"
                )
            )
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("GitHub API returned HTTP $code")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                parseReleaseJson(body, repo)
            } finally {
                conn.disconnect()
            }
        }
    }

    internal fun parseReleaseJson(jsonText: String, repo: String): ReleaseInfo {
        val json = JSONObject(jsonText)
        val tagName = json.optString("tag_name", "").trim()
        require(tagName.isNotEmpty()) { "Latest release has no tag_name." }

        val versionName = tagName.removePrefix("v").removePrefix("V")
        val releaseNotes = json.optString("body", "").trim()
        val htmlUrl = json.optString("html_url", "https://github.com/$repo/releases/latest")

        var apkUrl: String? = null
        var apkName = "deskclockwidgets.apk"
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                val downloadUrl = asset.optString("browser_download_url", "")
                if (name.endsWith(".apk", ignoreCase = true) && downloadUrl.isNotBlank()) {
                    if (apkUrl == null || name.equals("deskclockwidgets.apk", ignoreCase = true)) {
                        apkUrl = downloadUrl
                        apkName = name
                    }
                }
            }
        }

        return ReleaseInfo(
            tagName = tagName,
            versionName = versionName,
            releaseNotes = releaseNotes,
            apkDownloadUrl = apkUrl,
            htmlUrl = htmlUrl,
            apkFileName = apkName
        )
    }

    /**
     * 比較語意化版本號（例如 "2.0.1" > "2.0.0"、"2.0.10" > "2.0.2"）。
     * 會自動忽略前綴 'v'/'V' 與預發行標籤（如 "-beta.1"）。
     */
    fun isNewerVersion(currentVersion: String, latestVersion: String): Boolean {
        val currentParts = parseVersionParts(currentVersion)
        val latestParts = parseVersionParts(latestVersion)
        val maxLen = maxOf(currentParts.size, latestParts.size)
        for (i in 0 until maxLen) {
            val cur = currentParts.getOrElse(i) { 0 }
            val lat = latestParts.getOrElse(i) { 0 }
            if (lat != cur) return lat > cur
        }
        return false
    }

    private fun parseVersionParts(version: String): List<Int> {
        val cleaned = version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('-')
            .substringBefore('+')
        if (cleaned.isEmpty()) return listOf(0)
        return cleaned.split('.').map { it.toIntOrNull() ?: 0 }
    }

    /**
     * 在 App 私有快取目錄 (cacheDir/updates) 下載 APK，並透過回呼回報 0..100（或未知總大小時 -1）進度。
     */
    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        fileName: String,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = fileName.substringAfterLast('/').ifBlank { "deskclockwidgets.apk" }
            val updatesDir = File(context.cacheDir, UPDATES_DIR).apply { mkdirs() }
            // 清理舊的暫存更新檔
            updatesDir.listFiles()?.forEach { oldFile ->
                if (oldFile.isFile) oldFile.delete()
            }

            val tmpFile = File(updatesDir, "$safeName.tmp")
            val finalFile = File(updatesDir, safeName)

            val conn = openConnectionWithRedirects(
                urlString = downloadUrl,
                headers = mapOf(
                    "Accept" to "application/octet-stream",
                    "User-Agent" to "DeskClockWidgets-Android"
                )
            )
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IllegalStateException("Download failed with HTTP $code")
                }

                val totalBytes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    conn.contentLengthLong
                } else {
                    conn.contentLength.toLong()
                }

                if (totalBytes <= 0L) {
                    onProgress(-1)
                } else {
                    onProgress(0)
                }

                conn.inputStream.use { input ->
                    FileOutputStream(tmpFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var downloaded = 0L
                        var lastReported = -1
                        while (true) {
                            coroutineContext.ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastReported) {
                                    lastReported = pct
                                    onProgress(pct)
                                }
                            }
                        }
                        output.flush()
                    }
                }

                if (finalFile.exists()) finalFile.delete()
                if (!tmpFile.renameTo(finalFile)) {
                    tmpFile.copyTo(finalFile, overwrite = true)
                    tmpFile.delete()
                }
                onProgress(100)
                finalFile
            } catch (e: Throwable) {
                if (tmpFile.exists()) tmpFile.delete()
                throw e
            } finally {
                conn.disconnect()
            }
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        val apkUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
        } else {
            Uri.fromFile(apkFile)
        }

        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun openConnectionWithRedirects(
        urlString: String,
        headers: Map<String, String>
    ): HttpURLConnection {
        var currentUrl = urlString
        repeat(MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                requestMethod = "GET"
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }
            val code = conn.responseCode
            if (code in listOf(
                    HttpURLConnection.HTTP_MOVED_PERM,
                    HttpURLConnection.HTTP_MOVED_TEMP,
                    HttpURLConnection.HTTP_SEE_OTHER,
                    307,
                    308
                )
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect without Location header")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects while fetching $urlString")
    }
}
