package com.obitoabyss.bandit.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import com.obitoabyss.bandit.BuildConfig
import com.obitoabyss.bandit.logging.BanditLogger
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

@Immutable
data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val changelog: String,
    val htmlUrl: String,
    val apkName: String?,
    val apkUrl: String?,
    val apkSizeBytes: Long,
    val expectedSha256: String?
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
    private const val AVATAR_URL = "https://github.com/$REPO_OWNER.png?size=160"
    private const val AVATAR_CACHE_MS = 7L * 24L * 60L * 60L * 1000L

    fun checkForUpdates(): UpdateCheckResult {
        var conn: HttpURLConnection? = null
        return runCatching {
            conn = (URL(LATEST_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Bandit-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn!!.responseCode
            if (code == 404) {
                BanditLogger.log("UPDATER", "No public GitHub releases published yet.")
                return UpdateCheckResult.UpToDate(BuildConfig.VERSION_NAME)
            }
            if (code !in 200..299) {
                val msg = "GitHub returned HTTP $code"
                BanditLogger.log("UPDATER", msg, isError = true)
                return UpdateCheckResult.Error(msg)
            }

            val body = conn!!.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tagName = json.optString("tag_name", "").trim()
            val versionName = tagName.removePrefix("v").removePrefix("V")
            val title = json.optString("name", tagName).ifBlank { "Bandit $tagName" }
            val changelog = json.optString("body", "No changelog notes provided.").trim()
            val htmlUrl = json.optString("html_url", "$REPO_URL/releases")

            var apkName: String? = null
            var apkUrl: String? = null
            var apkSize = 0L
            var assetDigest: String? = null
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkName = name
                        apkUrl = asset.optString("browser_download_url", "").ifBlank { null }
                        apkSize = asset.optLong("size", 0L)
                        assetDigest = parseDigestField(asset.optString("digest", ""))
                        break
                    }
                }
            }

            // Prefer GitHub's official asset digest field; fallback to release notes SHA-256 block
            val expectedSha256 = assetDigest ?: extractSha256FromReleaseNotes(changelog, apkName)

            if (versionName.isNotBlank() && isNewerVersion(versionName, BuildConfig.VERSION_NAME)) {
                BanditLogger.log("UPDATER", "Update available: $versionName (current ${BuildConfig.VERSION_NAME})")
                UpdateCheckResult.UpdateAvailable(
                    ReleaseInfo(
                        tagName = tagName,
                        versionName = versionName,
                        title = title,
                        changelog = changelog,
                        htmlUrl = htmlUrl,
                        apkName = apkName,
                        apkUrl = apkUrl,
                        apkSizeBytes = apkSize,
                        expectedSha256 = expectedSha256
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
        }.also {
            conn?.disconnect()
        }
    }

    fun downloadAndInstallApk(
        context: Context,
        release: ReleaseInfo,
        onProgress: (Float) -> Unit
    ): Result<Unit> {
        val apkUrl = release.apkUrl ?: return Result.failure(IllegalArgumentException("Release has no APK asset"))
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val partFile = File(dir, "Bandit-update.apk.part")
        val finalFile = File(dir, "Bandit-update.apk")
        var conn: HttpURLConnection? = null

        return runCatching {
            dir.listFiles()?.forEach { it.delete() }

            conn = openFollowingRedirects(apkUrl)
            val status = conn!!.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("Download failed with HTTP $status")
            }

            val contentLength = conn!!.contentLengthLong
            val expectedSize = when {
                release.apkSizeBytes > 0L -> release.apkSizeBytes
                contentLength > 0L -> contentLength
                else -> -1L
            }

            val digest = MessageDigest.getInstance("SHA-256")
            var downloaded = 0L

            conn!!.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        downloaded += read
                        if (expectedSize > 0L) {
                            onProgress((downloaded.toFloat() / expectedSize.toFloat()).coerceIn(0f, 1f))
                        }
                    }
                    output.fd.sync()
                }
            }

            if (downloaded <= 0L) {
                throw IllegalStateException("Downloaded APK is empty")
            }
            if (expectedSize > 0L && downloaded != expectedSize) {
                throw IllegalStateException("Incomplete download ($downloaded / $expectedSize bytes)")
            }

            val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
            val expectedSha = release.expectedSha256
            if (!expectedSha.isNullOrBlank() && !actualSha256.equals(expectedSha, ignoreCase = true)) {
                throw SecurityException("APK SHA-256 mismatch (expected $expectedSha, got $actualSha256)")
            }

            validateDownloadedApk(context, partFile)

            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }
            onProgress(1f)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                finalFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
            BanditLogger.log("UPDATER", "Verified APK (SHA-256=${actualSha256.take(12)}...) and launched installer")
        }.onFailure { e ->
            partFile.delete()
            finalFile.delete()
            BanditLogger.log("UPDATER", "Update aborted: ${e.message}", isError = true)
        }.also {
            conn?.disconnect()
        }
    }

    private fun openFollowingRedirects(initialUrl: String, maxHops: Int = 5): HttpURLConnection {
        var current = initialUrl
        repeat(maxHops) {
            val url = URL(current)
            if (!url.protocol.equals("https", ignoreCase = true)) {
                throw SecurityException("Refused non-HTTPS download URL: $current")
            }
            val conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 12000
                readTimeout = 20000
                setRequestProperty("User-Agent", "Bandit-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location")
                conn.disconnect()
                if (loc.isNullOrBlank()) throw IllegalStateException("Redirect missing Location header")
                current = URL(url, loc).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many HTTP redirects")
    }

    @Suppress("DEPRECATION")
    private fun validateDownloadedApk(context: Context, apkFile: File) {
        val pm = context.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val archiveInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        } ?: throw IllegalStateException("Downloaded file is not a valid Android APK")

        if (archiveInfo.packageName != context.packageName) {
            throw SecurityException("APK package mismatch: ${archiveInfo.packageName}")
        }

        val installedInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            pm.getPackageInfo(context.packageName, flags)
        }

        if (!areSigningCertsCompatible(installedInfo, archiveInfo)) {
            throw SecurityException("Downloaded APK signing certificate is incompatible with installed Bandit")
        }
    }

    /**
     * Validates signing compatibility supporting:
     * - Standard single-signer match
     * - Legitimate Android APK Signature Scheme v3 key rotation (signingCertificateHistory)
     * - Multiple-signer exact set matching
     */
    private fun areSigningCertsCompatible(installed: PackageInfo, candidate: PackageInfo): Boolean {
        val instInfo = installed.signingInfo ?: return false
        val candInfo = candidate.signingInfo ?: return false

        val instSigners = instInfo.apkContentsSigners?.map(::sha256Signature)?.toSet().orEmpty()
        val candSigners = candInfo.apkContentsSigners?.map(::sha256Signature)?.toSet().orEmpty()
        if (instSigners.isEmpty() || candSigners.isEmpty()) return false

        if (instInfo.hasMultipleSigners() || candInfo.hasMultipleSigners()) {
            return instSigners == candSigners
        }

        if (instSigners == candSigners) return true

        // Support legitimate v3 key rotation: installed signer appears in candidate's signing history
        val candHistory = candInfo.signingCertificateHistory?.map(::sha256Signature)?.toSet().orEmpty()
        val instActive = instSigners.first()
        return instActive in candHistory
    }

    private fun sha256Signature(sig: Signature): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(sig.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun parseDigestField(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        val hex = if (trimmed.startsWith("sha256:", ignoreCase = true)) {
            trimmed.substringAfter(":")
        } else {
            return null
        }
        return hex.takeIf { it.length == 64 && it.all { c -> c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F' } }
    }

    fun extractSha256FromReleaseNotes(changelog: String, apkName: String?): String? {
        if (changelog.isBlank()) return null
        val regex = Regex("""\b([a-fA-F0-9]{64})\s+\*?([^\s`]+)""")
        var fallbackMatch: String? = null
        for (match in regex.findAll(changelog)) {
            val hash = match.groupValues[1]
            val file = match.groupValues[2]
            if (apkName != null && file.equals(apkName, ignoreCase = true)) {
                return hash
            }
            if (file.endsWith(".apk", ignoreCase = true) && fallbackMatch == null) {
                fallbackMatch = hash
            }
        }
        return fallbackMatch
    }

    /**
     * Full SemVer 2.0 comparison including pre-release precedence:
     * - 1.0.0 > 1.0.0-rc.1 > 1.0.0-beta.2 > 1.0.0-beta.1 > 1.0.0-alpha
     * - Strips optional leading 'v' and build metadata ('+...').
     */
    fun isNewerVersion(remote: String, local: String): Boolean {
        val r = parseSemVer(remote) ?: return false
        val l = parseSemVer(local) ?: return false
        val coreLen = maxOf(r.core.size, l.core.size)
        for (i in 0 until coreLen) {
            val rv = r.core.getOrElse(i) { 0 }
            val lv = l.core.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        // Core versions equal: stable (no pre-release) > pre-release
        if (r.preRelease.isEmpty() && l.preRelease.isEmpty()) return false
        if (r.preRelease.isEmpty()) return true
        if (l.preRelease.isEmpty()) return false

        val preLen = maxOf(r.preRelease.size, l.preRelease.size)
        for (i in 0 until preLen) {
            val rp = r.preRelease.getOrNull(i)
            val lp = l.preRelease.getOrNull(i)
            if (rp == null) return false
            if (lp == null) return true
            if (rp == lp) continue
            val rn = rp.toIntOrNull()
            val ln = lp.toIntOrNull()
            return when {
                rn != null && ln != null -> rn > ln
                rn != null && ln == null -> false // numeric < non-numeric per SemVer 2.0
                rn == null && ln != null -> true
                else -> rp > lp
            }
        }
        return false
    }

    private data class SemVer(val core: List<Int>, val preRelease: List<String>)

    private fun parseSemVer(raw: String): SemVer? {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore("+")
        if (cleaned.isBlank()) return null
        val corePart = cleaned.substringBefore("-")
        val prePart = if ("-" in cleaned) cleaned.substringAfter("-") else ""
        val core = corePart.split(".").map { it.toIntOrNull() ?: return null }
        val pre = if (prePart.isBlank()) emptyList() else prePart.split(".")
        return SemVer(core, pre)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "APK"
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(java.util.Locale.US, "%.1f MB", mb)
    }

    fun loadDeveloperAvatar(context: Context): Bitmap? {
        val cacheFile = File(context.cacheDir, "obito_avatar.png")
        val now = System.currentTimeMillis()
        if (cacheFile.exists() && (now - cacheFile.lastModified()) < AVATAR_CACHE_MS) {
            BitmapFactory.decodeFile(cacheFile.absolutePath)?.let { return it }
        }
        var conn: HttpURLConnection? = null
        val fetched = runCatching {
            conn = (URL(AVATAR_URL).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("User-Agent", "Bandit-Android/${BuildConfig.VERSION_NAME}")
            }
            if (conn!!.responseCode in 200..299) {
                val bytes = conn!!.inputStream.use { it.readBytes() }
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                if (bmp != null) {
                    runCatching { cacheFile.writeBytes(bytes) }
                }
                bmp
            } else {
                null
            }
        }.getOrNull().also {
            conn?.disconnect()
        }
        return fetched ?: if (cacheFile.exists()) BitmapFactory.decodeFile(cacheFile.absolutePath) else null
    }
}
