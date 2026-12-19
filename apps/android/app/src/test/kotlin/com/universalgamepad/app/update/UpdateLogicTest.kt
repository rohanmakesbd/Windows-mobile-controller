package com.universalgamepad.app.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

class UpdateLogicTest {

    @Test
    fun `sha256Hex matches a known vector for empty input`() {
        // SHA-256 of the empty byte string is a well-known constant.
        val tmp = File.createTempFile("ug-empty", ".bin")
        tmp.deleteOnExit()
        assertEquals(
            "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855",
            sha256Hex(tmp)
        )
    }

    @Test
    fun `sha256Hex matches MessageDigest for real content`() {
        val tmp = File.createTempFile("ug-content", ".bin")
        tmp.deleteOnExit()
        val bytes = "universal gamepad test payload".toByteArray()
        tmp.writeBytes(bytes)
        val expected = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
        assertEquals(expected, sha256Hex(tmp))
    }

    @Test
    fun `hexEquals is case insensitive and length-safe`() {
        assertTrue(hexEquals("AbCd", "abcd"))
        assertFalse(hexEquals("abcd", "abce"))
        assertFalse(hexEquals("abc", "abcd"))
    }

    private fun manifest(versionCode: Long, minSupported: Long = 1) = UpdateManifest(
        versionName = "0.$versionCode.0",
        versionCode = versionCode,
        minSupportedVersionCode = minSupported,
        apkUrl = "https://example.invalid/app.apk",
        sha256 = "deadbeef",
        packageName = "com.universalgamepad.app",
    )

    @Test
    fun `isNewerVersion compares versionCode not versionName`() {
        assertTrue(isNewerVersion(installedVersionCode = 5, remote = manifest(6)))
        assertFalse(isNewerVersion(installedVersionCode = 6, remote = manifest(6)))
        assertFalse(isNewerVersion(installedVersionCode = 7, remote = manifest(6)))
    }

    @Test
    fun `isBelowMinimumSupported flags a too-old install`() {
        assertTrue(isBelowMinimumSupported(installedVersionCode = 3, remote = manifest(10, minSupported = 5)))
        assertFalse(isBelowMinimumSupported(installedVersionCode = 5, remote = manifest(10, minSupported = 5)))
    }

    @Test
    fun `update manifest json round trips with the schema release yml produces`() {
        val json = """
            {
              "version_name": "0.2.0",
              "version_code": 200,
              "min_supported_version_code": 100,
              "apk_url": "https://github.com/rohanmakesbd/Windows-mobile-controller/releases/download/v0.2.0/UniversalGamepad-Android-universal.apk",
              "sha256": "abc123",
              "package_name": "com.universalgamepad.app",
              "release_notes": "Bug fixes",
              "published_at": "2026-12-19T00:00:00Z",
              "mandatory": false
            }
        """.trimIndent()
        val m = parseUpdateManifest(json)
        assertEquals(200L, m.versionCode)
        assertEquals("com.universalgamepad.app", m.packageName)
        assertFalse(m.mandatory)
    }
}
