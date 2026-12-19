package com.universalgamepad.app.update

import java.io.File
import java.security.MessageDigest

/** Lowercase hex SHA-256 of [file]'s contents, streamed so large APKs don't blow up memory. */
fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            digest.update(buf, 0, n)
        }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
}

/** Constant-time-ish compare of two hex digests (case-insensitive). Exact timing safety doesn't
 * matter here (this isn't a secret comparison), but doing it carefully costs nothing. */
fun hexEquals(a: String, b: String): Boolean {
    if (a.length != b.length) return false
    var diff = 0
    for (i in a.indices) {
        diff = diff or (a[i].lowercaseChar().code xor b[i].lowercaseChar().code)
    }
    return diff == 0
}
