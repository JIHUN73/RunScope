package app.runscope.mobile.data

import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory

internal class PcSession(cert: ByteArray, private val token: String) {
    private val pinned = CertificateFactory.getInstance("X.509")
        .generateCertificate(cert.inputStream()) as X509Certificate
    val sessionId = java.security.MessageDigest.getInstance("SHA-256").digest(pinned.encoded)
        .joinToString("") { "%02x".format(java.util.Locale.ROOT,it) }
    private val factory = SSLContext.getInstance("TLS").apply {
        val store = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null, null)
            setCertificateEntry("pc", pinned)
        }
        val trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
        trust.init(store)
        init(null, trust.trustManagers, null)
    }.socketFactory

    fun secure(connection: HttpsURLConnection) {
        pinned.checkValidity()
        connection.sslSocketFactory = factory
        connection.setHostnameVerifier { _, session -> session.peerCertificates.first() == pinned }
        connection.setRequestProperty("X-RunScope-Key", token)
    }

}
