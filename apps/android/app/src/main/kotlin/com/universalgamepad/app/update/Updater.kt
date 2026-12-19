package com.universalgamepad.app.update

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

private const val GITHUB_API_LATEST_RELEASE =
    "https://api.github.com/repos/rohanmakesbd/Windows-mobile-controller/releases/latest"
private const val MANIFEST_ASSET_NAME = "android-update.json"

sealed class UpdateCheckResult {
    data class UpToDate(val installedVersionCode: Long) : UpdateCheckResult()
    data class UpdateAvailable(val manifest: UpdateManifest, val mandatory: Boolean) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

sealed class DownloadResult {
    data class Ready(val apkFile: File) : DownloadResult()
    data class Failed(val reason: String) : DownloadResult()
}

/**
 * Checks GitHub Releases for a newer build, downloads it, and verifies it
 * three separate ways before ever calling the system installer:
 *   1. SHA-256 of the downloaded bytes matches the manifest.
 *   2. The downloaded APK's package name matches this app's.
 *   3. The downloaded APK's signing certificate matches this app's installed
 *      signing certificate (so a same-named, differently-signed APK is
 *      rejected here with a clear message instead of a confusing OS error).
 * The user still confirms the actual install themselves — Android does not
 * allow silent installation, and this app does not try to work around that.
 */
class Updater(private val context: Context) {

    suspend fun checkForUpdate(): UpdateCheckResult = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try {
            val manifestUrl = findManifestAssetUrl() ?: return@withContext UpdateCheckResult.Error(
                "Could not find $MANIFEST_ASSET_NAME in the latest release"
            )
            val raw = httpGetString(manifestUrl)
            val manifest = parseUpdateManifest(raw)
            val installed = installedVersionCode()

            if (isBelowMinimumSupported(installed, manifest)) {
                return@withContext UpdateCheckResult.UpdateAvailable(manifest, mandatory = true)
            }
            if (isNewerVersion(installed, manifest)) {
                return@withContext UpdateCheckResult.UpdateAvailable(manifest, mandatory = manifest.mandatory)
            }
            UpdateCheckResult.UpToDate(installed)
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "unknown error while checking for updates")
        }
    }

    suspend fun downloadAndVerify(manifest: UpdateManifest): DownloadResult =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                val apkFile = File(dir, "update-${manifest.versionCode}.apk")
                httpDownloadFile(manifest.apkUrl, apkFile)

                val actualSha = sha256Hex(apkFile)
                if (!hexEquals(actualSha, manifest.sha256)) {
                    apkFile.delete()
                    return@withContext DownloadResult.Failed(
                        "Checksum mismatch — the download may be corrupted or tampered with. Not installing."
                    )
                }

                val pm = context.packageManager
                val archiveInfo = pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_META_DATA,
                ) ?: return@withContext DownloadResult.Failed("Downloaded file is not a valid APK")

                if (archiveInfo.packageName != manifest.packageName) {
                    apkFile.delete()
                    return@withContext DownloadResult.Failed(
                        "Package name mismatch (expected ${manifest.packageName}, got ${archiveInfo.packageName})"
                    )
                }

                val installedSigner = currentSigningCertSha256()
                val downloadedSigner = signingCertSha256Of(archiveInfo)
                if (installedSigner != null && downloadedSigner != null && installedSigner != downloadedSigner) {
                    apkFile.delete()
                    return@withContext DownloadResult.Failed(
                        "This update was signed with a different key than the app currently installed. Refusing to install."
                    )
                }

                DownloadResult.Ready(apkFile)
            } catch (e: Exception) {
                DownloadResult.Failed(e.message ?: "download failed")
            }
        }

    private fun installedVersionCode(): Long {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
    }

    private fun currentSigningCertSha256(): String? = try {
        val info = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_SIGNING_CERTIFICATES,
        )
        signingCertSha256Of(info)
    } catch (e: Exception) {
        null
    }

    private fun signingCertSha256Of(info: android.content.pm.PackageInfo): String? {
        val signingInfo = info.signingInfo ?: return null
        val signatures = if (signingInfo.hasMultipleSigners()) {
            signingInfo.apkContentsSigners
        } else {
            signingInfo.signingCertificateHistory
        }
        val first = signatures?.firstOrNull() ?: return null
        val digest = MessageDigest.getInstance("SHA-256").digest(first.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun findManifestAssetUrl(): String? {
        val raw = httpGetString(GITHUB_API_LATEST_RELEASE)
        // Minimal, dependency-free JSON scan for this one field — the release
        // payload is large and we only need one asset's browser_download_url.
        val assetBlockStart = raw.indexOf("\"name\":\"$MANIFEST_ASSET_NAME\"")
        if (assetBlockStart < 0) return null
        val urlKey = "\"browser_download_url\":\""
        val urlStart = raw.indexOf(urlKey, assetBlockStart)
        if (urlStart < 0) return null
        val from = urlStart + urlKey.length
        val to = raw.indexOf('"', from)
        if (to < 0) return null
        return raw.substring(from, to)
    }

    private fun httpGetString(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("User-Agent", "UniversalGamepad-Android-Updater")
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        try {
            if (conn.responseCode !in 200..299) throw java.io.IOException("HTTP ${conn.responseCode}")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun httpDownloadFile(url: String, dest: File) {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.instanceFollowRedirects = true
        conn.connectTimeout = 10_000
        conn.readTimeout = 30_000
        try {
            if (conn.responseCode !in 200..299) throw java.io.IOException("HTTP ${conn.responseCode}")
            conn.inputStream.use { input ->
                dest.outputStream().use { output -> input.copyTo(output) }
            }
        } finally {
            conn.disconnect()
        }
    }
}
