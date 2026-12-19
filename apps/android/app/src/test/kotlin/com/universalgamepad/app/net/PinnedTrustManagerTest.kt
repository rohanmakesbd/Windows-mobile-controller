package com.universalgamepad.app.net

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/**
 * Uses a fixed, throwaway self-signed test certificate (generated once with
 * `openssl req -x509 ...`, not a secret, never used for anything real) so
 * the test exercises the real X509Certificate parsing + SHA-256 path instead
 * of a mock.
 */
class PinnedTrustManagerTest {

    // CN=ug-agent-test.local, self-signed, valid 100 years. Its DER SHA-256 is
    // the constant below — recomputed independently, not just copy-pasted from
    // the same tool, so the test still catches a logic bug in sha256HexOf.
    private val testCertPem = """
        -----BEGIN CERTIFICATE-----
        MIIDHzCCAgegAwIBAgIULbhOR9f41kwmNtqDe3DDFccor5EwDQYJKoZIhvcNAQEL
        BQAwHjEcMBoGA1UEAwwTdWctYWdlbnQtdGVzdC5sb2NhbDAgFw0yNjEyMTkwNjEx
        NDBaGA8yMTI2MTEyNTA2MTE0MFowHjEcMBoGA1UEAwwTdWctYWdlbnQtdGVzdC5s
        b2NhbDCCASIwDQYJKoZIhvcNAQEBBQADggEPADCCAQoCggEBAKL10ZKOB50DLQwp
        SR28v4lR7mvxUR0B0t8FDzbFZgSmtuQTlxjuufzKbSp9kTb5qeb/UVwPEKGAMfSW
        NE0LTU2hm2acmNWjekWD3r/Gije75tQ0HH23kA128JspH1+EQa0KWjce+zjhOZt3
        Ri+zXXpcuyi+rQQ7lmQFcthX6kK/70T9mNoxbMyqjXb+l2cwnlocX5bXEmzXQ7MB
        mGuGkp+h4+MeQEP4e1FO3XSOJq3Zu6/J/3npIZOvzs7PM24jN+h7iT28d3Mw6DPR
        CRK1EabCTUledN0XBfnHU2Ti1S/CaGpCyBJWfkqhH4WjPQWph0Y3xIJaViYcWqUo
        ymJAG5sCAwEAAaNTMFEwHQYDVR0OBBYEFLYwo8RBKTAWQET53U6cDdMeqt8hMB8G
        A1UdIwQYMBaAFLYwo8RBKTAWQET53U6cDdMeqt8hMA8GA1UdEwEB/wQFMAMBAf8w
        DQYJKoZIhvcNAQELBQADggEBAAJ3WxMiQFK2ohvKqa7JaQo3Spk4PZp1225E9MDM
        BnMhE+BotaAcFj4vf/bxMKThFxLNX0REbaX9kJT3/cGFJmQROvARnsNX1myG3Lhw
        o8WUozyTg5jM1KexHB6srb+EItpFJJLkZQZw1iIjoanDKZzn5zuBRBsXUtJ4+vfi
        KPJ6/Pwas/E0732bwAqR8K2Z+CFXaYCfzuoknBWcsm+3X8i4AE3rTf61aA8hG2Ks
        Nw/XMYyXM/k70USbnEbegAM3Ti1DJsFKQr8+06IwmpyAAG1WZIerXqUAt1n9F6xZ
        UELg3NvndCg5QFzRrkZj/kWZUtrZYOrgKddwMV8tLvSjJgo=
        -----END CERTIFICATE-----
    """.trimIndent()

    private val knownGoodFingerprint = "d753dc30f731927c083f2488e91f02f58b1d020c8ad1651d36c0b9efe4e3e737"

    private fun parseCert(): X509Certificate {
        val factory = CertificateFactory.getInstance("X.509")
        return factory.generateCertificate(
            ByteArrayInputStream(testCertPem.toByteArray(Charsets.US_ASCII))
        ) as X509Certificate
    }

    @Test
    fun `sha256HexOf matches the independently computed fingerprint`() {
        val cert = parseCert()
        assertEquals(knownGoodFingerprint, sha256HexOf(cert.encoded))
    }

    @Test
    fun `accepts the certificate whose fingerprint matches`() {
        val cert = parseCert()
        val tm = PinnedTrustManager(knownGoodFingerprint)
        // Must not throw.
        tm.checkServerTrusted(arrayOf(cert), "RSA")
    }

    @Test
    fun `accepts a fingerprint pinned in a different case`() {
        val cert = parseCert()
        val tm = PinnedTrustManager(knownGoodFingerprint.uppercase())
        tm.checkServerTrusted(arrayOf(cert), "RSA")
    }

    @Test(expected = CertificateException::class)
    fun `rejects a certificate whose fingerprint does not match`() {
        val cert = parseCert()
        val tm = PinnedTrustManager("0000000000000000000000000000000000000000000000000000000000000000")
        tm.checkServerTrusted(arrayOf(cert), "RSA")
    }

    @Test(expected = CertificateException::class)
    fun `rejects an empty certificate chain`() {
        val tm = PinnedTrustManager(knownGoodFingerprint)
        tm.checkServerTrusted(arrayOf(), "RSA")
    }

    @Test(expected = CertificateException::class)
    fun `never trusts a client certificate`() {
        val cert = parseCert()
        val tm = PinnedTrustManager(knownGoodFingerprint)
        tm.checkClientTrusted(arrayOf(cert), "RSA")
    }
}
