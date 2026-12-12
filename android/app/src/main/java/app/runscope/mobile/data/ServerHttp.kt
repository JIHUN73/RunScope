package app.runscope.mobile.data

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

internal class ServerHttp(
    private val pair: PcSession,
    private val host: String = "127.0.0.1",
    private val network: android.net.Network? = null,
) {
    init { require(if (network == null) host=="127.0.0.1" else privateIp(host)!=null) }
    val sessionId get() = pair.sessionId
    suspend fun verify() {
        check(org.json.JSONObject(call("wifi-ready")).getString("service")=="RunScope")
    }
    suspend fun call(path: String, method: String = "GET", body: ByteArray? = null,
                     file: File? = null, speed: Double? = null,
                     onUpload: suspend (Float) -> Unit = {}): String {
        val url = URL("https",host,if(network==null)18763 else 18764,"/api/v1/$path")
        val conn = (network?.openConnection(url,java.net.Proxy.NO_PROXY)
            ?: url.openConnection(java.net.Proxy.NO_PROXY)) as HttpURLConnection
        try {
            pair.secure(conn as javax.net.ssl.HttpsURLConnection)
            conn.requestMethod = method
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 2500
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
                    file.inputStream().use { writeVideo(it, out, file.length(), onUpload) }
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
                404 -> if (method == "DELETE") return "" else throw AnalysisFailure(
                    if (path.startsWith("analyses/")) AnalysisErrorCode.JOB_EXPIRED else AnalysisErrorCode.SERVER_ERROR)
                401 -> throw AnalysisFailure(AnalysisErrorCode.PC_NOT_FOUND)
                413 -> throw AnalysisFailure(AnalysisErrorCode.VIDEO_TOO_LARGE)
                422 -> throw AnalysisFailure(AnalysisErrorCode.VIDEO_CORRUPTED)
                !in 200..299 -> throw AnalysisFailure(AnalysisErrorCode.SERVER_ERROR)
            }
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally { conn.disconnect() }
    }
}

// Count payload bytes only. The client confirms completion after validating the server response.
internal suspend fun writeVideo(
    input: InputStream, output: OutputStream, length: Long, progress: suspend (Float) -> Unit,
) {
    if (length <= 0) throw AnalysisFailure(AnalysisErrorCode.VIDEO_CORRUPTED)
    val buffer = ByteArray(64 * 1024)
    var sent = 0L
    var last = 0
    progress(0f)
    while (sent < length) {
        currentCoroutineContext().ensureActive()
        val count = input.read(buffer, 0, minOf(buffer.size.toLong(), length - sent).toInt())
        if (count <= 0) throw AnalysisFailure(AnalysisErrorCode.VIDEO_CORRUPTED)
        output.write(buffer, 0, count)
        sent += count
        val percent = (sent * 100 / length).coerceAtMost(99).toInt()
        if (percent > last) {
            progress(percent / 100f)
            last = percent
        }
    }
    currentCoroutineContext().ensureActive()
}
