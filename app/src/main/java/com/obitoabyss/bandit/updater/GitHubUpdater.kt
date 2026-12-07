package com.obitoabyss.bandit.updater

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import com.obitoabyss.bandit.BuildConfig
import com.obitoabyss.bandit.logging.BanditLogger
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

@Immutable
data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val changelog: String,
    val htmlUrl: String,
    val apkUrl: String?,
    val apkSizeBytes: Long
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

object GitHubUpdater {
    const val REPO_OWNER = "ObitoAbyss"
    const val REPO_NAME = "Bandit"
    const val REPO_URL = "https://github.com/$REPO_OWNER/$REPO_NAME"
    const val ISSUES_URL = "$REPO_URL/issues"
    private const val LATEST_API = "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"

    fun checkForUpdates(): UpdateCheckResult {
        return runCatching {
            val conn = (URL(LATEST_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Bandit-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code == 404) {
                BanditLogger.log("UPDATER", "No public GitHub releases published yet.")
                return UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
            }
            if (code !in 200..299) {
                val msg = "GitHub returned HTTP $code"
                BanditLogger.log("UPDATER", msg, isError = true)
                return UpdateCheckResult.Error(msg)
            }

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val json = JSONObject(body)
            val tagName = json.optString("tag_name", "").trim()
            val versionName = tagName.removePrefix("v").removePrefix("V")
            val title = json.optString("name", tagName).ifBlank { "Bandit $tagName" }
            val changelog = json.optString("body", "No changelog notes provided.").trim()
            val htmlUrl = json.optString("html_url", "$REPO_URL/releases")

            var apkUrl: String? = null
            var apkSize = 0L
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "").ifBlank { null }
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
            }

            if (versionName.isNotBlank() && isNewerVersion(versionName, BuildConfig.VERSION_NAME)) {
                BanditLogger.log("UPDATER", "Update available: $versionName (current ${BuildConfig.VERSION_NAME})")
                UpdateCheckResult.UpdateAvailable(
                    ReleaseInfo(
                        tagName = tagName,
                        versionName = versionName,
                        title = title,
                        changelog = changelog,
                        htmlUrl = htmlUrl,
                        apkUrl = apkUrl,
                        apkSizeBytes = apkSize
                    )
                )
            } else {
                BanditLogger.log("UPDATER", "Already up to date (${BuildConfig.VERSION_NAME})")
                UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
            }
        }.getOrElse { e ->
            val msg = e.message ?: e.javaClass.simpleName
            BanditLogger.log("UPDATER", "Check failed: $msg", isError = true)
            UpdateCheckResult.Error("Unable to reach GitHub ($msg)")
        }
    }

    fun downloadAndInstallApk(
        context: Context,
        apkUrl: String,
        onProgress: (Float) -> Unit
    ): Result<Unit> {
        return runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val outFile = File(dir, "Bandit-update.apk")

            val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 12000
                readTimeout = 20000
                setRequestProperty("User-Agent", "Bandit-Android/${BuildConfig.VERSION_NAME}")
            }
            val total = conn.contentLengthLong.coerceAtLeast(1L)
            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var downloaded = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress((downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f))
                    }
                }
            }
            conn.disconnect()
            onProgress(1f)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
            BanditLogger.log("UPDATER", "Launched APK installer for ${outFile.name}")
        }.onFailure { e ->
            BanditLogger.log("UPDATER", "APK download/install failed: ${e.message}", isError = true)
        }
    }

    fun isNewerVersion(remote: String, local: String): Boolean {
        val rParts = remote.split("-", limit = 2)[0].split(".").map { it.toIntOrNull() ?: 0 }
        val lParts = local.split("-", limit = 2)[0].split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, lParts.size)
        for (i in 0 until maxLen) {
            val rv = rParts.getOrElse(i) { 0 }
            val lv = lParts.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "APK"
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(java.util.Locale.US, "%.1f MB", mb)
    }

    private const val AVATAR_URL = "https://github.com/$REPO_OWNER.png?size=160"
    private const val AVATAR_CACHE_MS = 7L * 24L * 60L * 60L * 1000L

    fun loadDeveloperAvatar(context: Context): Bitmap? {
        val cacheFile = File(context.cacheDir, "obito_avatar.png")
        val now = System.currentTimeMillis()
        if (cacheFile.exists() && (now - cacheFile.lastModified()) < AVATAR_CACHE_MS) {
            BitmapFactory.decodeFile(cacheFile.absolutePath)?.let { return it }
        }
        val fetched = runCatching {
            val conn = (URL(AVATAR_URL).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", "Bandit-Android/${BuildConfig.VERSION_NAME}")
            }
            if (conn.responseCode in 200..299) {
                val bytes = conn.inputStream.use { it.readBytes() }
                conn.disconnect()
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bmp != null) {
                    runCatching { cacheFile.writeBytes(bytes) }
                }
                bmp
            } else {
                conn.disconnect()
                null
            }
        }.getOrNull()
        return fetched ?: if (cacheFile.exists()) BitmapFactory.decodeFile(cacheFile.absolutePath) else null
    }

}
