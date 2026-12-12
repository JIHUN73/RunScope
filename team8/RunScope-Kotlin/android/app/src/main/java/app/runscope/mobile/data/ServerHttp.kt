package app.runscope.mobile.data

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

internal class ServerHttp(private val base: String, private val pair: WifiPair) {
    fun call(path: String, method: String = "GET", body: ByteArray? = null,
                     file: File? = null, speed: Double? = null): String {
        val conn = URL("$base/api/v1/$path").openConnection(java.net.Proxy.NO_PROXY) as HttpURLConnection
        try {
            pair.secure(conn as javax.net.ssl.HttpsURLConnection)
            conn.requestMethod = method
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 5000
            conn.readTimeout = 15000
            if (file != null) {
                val b = UUID.randomUUID().toString()
                val start = ("--$b\r\nContent-Disposition: form-data; name=\"speed_kmh\"\r\n\r\n$speed\r\n" +
                    "--$b\r\nContent-Disposition: form-data; name=\"video\"; filename=\"run.mp4\"\r\n" +
                    "Content-Type: video/mp4\r\n\r\n").toByteArray()
                val end = "\r\n--$b--\r\n".toByteArray()
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$b")
                conn.setFixedLengthStreamingMode(file.length() + start.size + end.size)
                conn.outputStream.use { out ->
                    out.write(start)
                    file.inputStream().use { it.copyTo(out) }
                    out.write(end)
                }
            } else if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setFixedLengthStreamingMode(body.size)
                conn.outputStream.use { it.write(body) }
            }
            when (conn.responseCode) {
                204 -> return ""
                413 -> throw AnalysisFailure(AnalysisErrorCode.VIDEO_TOO_LARGE)
                422 -> throw AnalysisFailure(AnalysisErrorCode.VIDEO_CORRUPTED)
                !in 200..299 -> throw AnalysisFailure(AnalysisErrorCode.SERVER_ERROR)
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally { conn.disconnect() }
    }
}
