package com.universalgamepad.app.update

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Matches the `android-update.json` schema produced by `.github/workflows/release.yml`
 * (see task C in docs/AGENT_PROMPT.md and docs/release-process/). The property
 * names are the JSON keys, so renaming one breaks updates for installed apps.
 */
@Serializable
data class UpdateManifest(
    val versionName: String,
    val versionCode: Long,
    val minSupportedVersionCode: Long,
    val apkUrl: String,
    val sha256: String,
    val packageName: String,
    val releaseNotes: String = "",
    val publishedAt: String = "",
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
