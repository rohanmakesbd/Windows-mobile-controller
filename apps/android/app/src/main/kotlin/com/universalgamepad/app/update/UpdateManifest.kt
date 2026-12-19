package com.universalgamepad.app.update

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName
import kotlinx.serialization.json.Json

/**
 * Matches the `android-update.json` schema produced by `.github/workflows/release.yml`
 * (see task C in docs/AGENT_PROMPT.md and docs/release-process/).
 */
@Serializable
data class UpdateManifest(
    @SerialName("version_name") val versionName: String,
    @SerialName("version_code") val versionCode: Long,
    @SerialName("min_supported_version_code") val minSupportedVersionCode: Long,
    @SerialName("apk_url") val apkUrl: String,
    val sha256: String,
    @SerialName("package_name") val packageName: String,
    @SerialName("release_notes") val releaseNotes: String = "",
    @SerialName("published_at") val publishedAt: String = "",
    val mandatory: Boolean = false,
)

val updateManifestJson = Json { ignoreUnknownKeys = true }

fun parseUpdateManifest(raw: String): UpdateManifest =
    updateManifestJson.decodeFromString(UpdateManifest.serializer(), raw)

/**
 * True if [remote] is newer than [installed] and should be offered as an update.
 * Pure versionCode comparison: higher wins. (versionCode, not versionName, is the
 * source of truth for ordering — see release.yml's "versionCode derived
 * monotonically from the version" rule.)
 */
fun isNewerVersion(installedVersionCode: Long, remote: UpdateManifest): Boolean =
    remote.versionCode > installedVersionCode

/** True if the currently installed app is too old to keep running without updating. */
fun isBelowMinimumSupported(installedVersionCode: Long, remote: UpdateManifest): Boolean =
    installedVersionCode < remote.minSupportedVersionCode
