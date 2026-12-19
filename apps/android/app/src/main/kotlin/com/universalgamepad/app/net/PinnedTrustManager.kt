package com.universalgamepad.app.net

import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * Trusts exactly one certificate: the one whose SHA-256 fingerprint equals
 * [expectedFingerprintHex] (the `fp=` value from the pairing QR code). This is
 * trust-on-first-scan pinning (mirrors crates/windows-agent/src/tls.rs's
 * `PinnedVerifier`) — there is no CA, so the normal system trust store is
 * never consulted; a self-signed server cert is expected and fine.
 *
 * [expectedFingerprintHex] is matched case-insensitively, exactly like the
 * Rust side lowercases it before comparing.
 */
class PinnedTrustManager(private val expectedFingerprintHex: String) : X509TrustManager {

    private val expectedLower = expectedFingerprintHex.lowercase()

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        // This is a client-only connection; the agent never asks the phone for a client cert.
        throw CertificateException("client certificates are not used by this app")
    }

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        val cert = chain?.firstOrNull()
            ?: throw CertificateException("no server certificate presented")
        val actual = sha256HexOf(cert.encoded)
        if (!constantTimeEquals(actual, expectedLower)) {
            throw CertificateException(
                "certificate fingerprint mismatch: expected $expectedLower, got $actual"
            )
        }
        // Fingerprint matches exactly what the QR code / saved pairing said: trusted.
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()

    companion object {
        /** Builds an SSLContext that trusts only the certificate pinned by [fingerprintHex]. */
        fun sslContextFor(fingerprintHex: String): SSLContext {
            val tm = PinnedTrustManager(fingerprintHex)
            val ctx = SSLContext.getInstance("TLS")
            ctx.init(null, arrayOf<TrustManager>(tm), null)
            return ctx
        }
    }
}

fun sha256HexOf(bytes: ByteArray): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
    return digest.joinToString("") { "%02x".format(it) }
}

/** Avoids a short-circuiting == on secret-ish data, same spirit as the Rust `ct_eq` helper. */
fun constantTimeEquals(a: String, b: String): Boolean {
    if (a.length != b.length) return false
    var diff = 0
    for (i in a.indices) {
        diff = diff or (a[i].code xor b[i].code)
    }
    return diff == 0
}
