package com.universalgamepad.app.net

/**
 * QR payload: `ugp://<host>:<port>?fp=<sha256 hex of server cert>&tok=<token>&name=<pc name>`
 * Mirrors Rust's `PairingInfo` in crates/protocol/src/lib.rs exactly.
 */
data class PairingInfo(
    val host: String,
    val port: Int,
    val fingerprint: String,
    val token: String,
    val name: String,
) {
    fun toUri(): String =
        "ugp://$host:$port?fp=$fingerprint&tok=$token&name=${pctEncode(name)}"

    companion object {
        fun parse(uri: String): PairingInfo? {
            val rest = uri.removePrefix("ugp://")
            if (rest == uri) return null // no "ugp://" prefix
            val qIdx = rest.indexOf('?')
            if (qIdx < 0) return null
            val hostPort = rest.substring(0, qIdx)
            val query = rest.substring(qIdx + 1)
            val colonIdx = hostPort.lastIndexOf(':')
            if (colonIdx < 0) return null
            val host = hostPort.substring(0, colonIdx)
            val port = hostPort.substring(colonIdx + 1).toIntOrNull() ?: return null

            var fp: String? = null
            var tok: String? = null
            var name = ""
            for (kv in query.split('&')) {
                val eqIdx = kv.indexOf('=')
                if (eqIdx < 0) return null
                val k = kv.substring(0, eqIdx)
                val v = kv.substring(eqIdx + 1)
                when (k) {
                    "fp" -> fp = v
                    "tok" -> tok = v
                    "name" -> name = pctDecode(v)
                }
            }
            val fingerprint = fp ?: return null
            val token = tok ?: return null
            return PairingInfo(host, port, fingerprint, token, name)
        }
    }
}

/** Byte-for-byte mirror of Rust's `pct_encode`: keeps [A-Za-z0-9-_.~], escapes everything else. */
private fun pctEncode(s: String): String {
    val out = StringBuilder()
    for (b in s.toByteArray(Charsets.UTF_8)) {
        val u = b.toInt() and 0xFF
        val c = u.toChar()
        if ((c in 'a'..'z') || (c in 'A'..'Z') || (c in '0'..'9') || c == '-' || c == '_' || c == '.' || c == '~') {
            out.append(c)
        } else {
            out.append('%')
            out.append(String.format("%02X", u))
        }
    }
    return out.toString()
}

/** Mirror of Rust's `pct_decode`: invalid %-escapes are passed through literally. */
private fun pctDecode(s: String): String {
    val bytes = s.toByteArray(Charsets.UTF_8)
    val out = java.io.ByteArrayOutputStream()
    var i = 0
    while (i < bytes.size) {
        if (bytes[i] == '%'.code.toByte() && i + 2 < bytes.size) {
            val hex = String(bytes, i + 1, 2, Charsets.US_ASCII)
            val v = hex.toIntOrNull(16)
            if (v != null) {
                out.write(v)
                i += 3
                continue
            }
        }
        out.write(bytes[i].toInt())
        i += 1
    }
    return out.toByteArray().toString(Charsets.UTF_8)
}
