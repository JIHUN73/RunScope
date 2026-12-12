package app.runscope.mobile.data

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.SocketTimeoutException
import java.security.KeyStore
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManagerFactory

internal class WifiPair(cert: ByteArray, private val device: String) {
    private val pinned = CertificateFactory.getInstance("X.509")
        .generateCertificate(cert.inputStream()) as X509Certificate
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
        connection.setRequestProperty("X-RunScope-Key", device)
    }

    fun emulator(): ServerHttp = ServerHttp("https://10.0.2.2:8445", this).also {
        it.call("wifi-ready")
    }

    suspend fun discover(): ServerHttp {
        val until = System.nanoTime() + 15_000_000_000L
        DatagramSocket(38443).use { socket ->
            socket.soTimeout = 500
            val buffer = ByteArray(128)
            while (System.nanoTime() < until) {
                currentCoroutineContext().ensureActive()
                val packet = DatagramPacket(buffer, buffer.size)
                try { socket.receive(packet) } catch (_: SocketTimeoutException) { continue }
                if (String(buffer, 0, packet.length, Charsets.US_ASCII) != "RunScope/1:8443") continue
                val ip = packet.address as? Inet4Address ?: continue
                if (!ip.isSiteLocalAddress && !ip.isLoopbackAddress) continue
                val http = ServerHttp("https://${ip.hostAddress}:8443", this)
                try {
                    http.call("wifi-ready")
                    return http
                } catch (_: IOException) {
                    continue
                } catch (_: AnalysisFailure) {
                    continue
                }
            }
        }
        throw IOException("RunScope PC not found")
    }
}
