package app.runscope.mobile.data

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import org.json.JSONObject

internal enum class Transport(val label: String) { USB("USB"), WIFI("Wi-Fi") }
internal class PcClient(private val context: Context) : AnalysisClient {
    override val isDemo = false

    private val wifi = WifiPair(context)
    private val prefs = context.getSharedPreferences("pc-session",Context.MODE_PRIVATE)
    var transport by mutableStateOf(if (prefs.getBoolean("wireless",false)) Transport.WIFI else Transport.USB)
        private set
    var address by mutableStateOf(wifi.address())
        private set
    val label get() = transport.label

    fun select(mode: Transport) {
        // A process restart must never route the next upload to the previous transport.
        prefs.edit(commit = true) { putBoolean("wireless", mode == Transport.WIFI) }
        transport = mode
    }

    suspend fun pair(code: String, manual: String) {
        try { wifi.pair(code,manual) }
        finally { address = wifi.address() }
        select(Transport.WIFI)
    }

    fun forgetWifi() {
        wifi.forget()
        address = null
    }

    private fun connect(mode: Transport = transport): ServerHttp {
        if (mode==Transport.WIFI) return wifi.connect()
        val pair = File(context.noBackupFilesDir, "usb-session")
        val lines = pair.readText().split('\n', limit = 2)
        require(lines.size == 2 && lines[0].matches(Regex("[a-zA-Z0-9_-]{24,128}")))
        return ServerHttp(PcSession(lines[1].toByteArray(), lines[0]))
    }

    suspend fun available() = withContext(Dispatchers.IO) {
        try {
            connect().verify()
            true
        } catch (e: CancellationException) { throw e } catch (_: Exception) { false }
    }

    override suspend fun deleteRemote(jobId: String) = withContext(Dispatchers.IO) {
        require(jobId.matches(Regex("[a-f0-9]{32}")))
        val owner = prefs.getString("owner-$jobId",null)
        if (owner==null && transport!=Transport.USB) return@withContext RemoteDeleteResult.PENDING
        val http = connect()
        if (owner!=null && owner!=http.sessionId) return@withContext RemoteDeleteResult.PENDING
        http.call("analyses/$jobId", "DELETE")
        prefs.edit { remove("owner-$jobId") }
        RemoteDeleteResult.DELETED
    }

    private suspend fun upload(
        http: ServerHttp, request: AnalysisRequest, progress: suspend (Float) -> Unit,
    ): String {
        val temp = File.createTempFile("usb-", ".tmp", context.cacheDir)
        try {
            val input = context.contentResolver.openInputStream(request.video.uri)
                ?: throw AnalysisFailure(AnalysisErrorCode.VIDEO_CORRUPTED)
            input.use { src ->
                temp.outputStream().use { dest ->
                    val buf = ByteArray(65536)
                    var size = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = src.read(buf)
                        if (n < 0) break
                        size += n
                        if (size > 50L * 1024 * 1024) throw AnalysisFailure(AnalysisErrorCode.VIDEO_TOO_LARGE)
                        dest.write(buf, 0, n)
                    }
                }
            }
            currentCoroutineContext().ensureActive()
            val raw = http.call("videos", "POST", file = temp, speed = requireNotNull(request.speedKmh), onUpload = progress)
            return JSONObject(raw).getString("video_id").also { require(it.matches(Regex("[a-f0-9]{32}"))) }
        } finally { temp.delete() }
    }

    override suspend fun analyze(request: AnalysisRequest, onProgress: (Step, Float?) -> Unit) =
        runAnalysis(request, null, onProgress, null)

    // With a durable checkpoint, the database owns cleanup after a successful local commit.
    suspend fun tracked(request: AnalysisRequest?, resumeId: String?, onProgress: (Step, Float?) -> Unit,
                        onAccepted: suspend (String) -> Unit) =
        runAnalysis(request, resumeId, onProgress, onAccepted)

    private suspend fun runAnalysis(request: AnalysisRequest?, resumeId: String?,
                                    onProgress: (Step, Float?) -> Unit,
                                    onAccepted: (suspend (String) -> Unit)?): AnalysisPayload {
        require((request == null) != (resumeId == null))
        if (resumeId != null) require(resumeId.matches(Regex("[a-f0-9]{32}")))
        onProgress(Step.DISCOVER, null)
        val http = try {
            val mode = transport
            withContext(Dispatchers.IO) {
                val http = connect(mode)
                if (resumeId!=null) {
                    val owner = prefs.getString("owner-$resumeId",null)
                    if (owner==null && mode!=Transport.USB || owner!=null && owner!=http.sessionId)
                        throw AnalysisFailure(AnalysisErrorCode.SESSION_CHANGED)
                }
                http.verify()
                http
            }
        } catch (e: CancellationException) { throw e } catch (e: AnalysisFailure) { throw e } catch (_: Exception) {
            throw AnalysisFailure(AnalysisErrorCode.PC_NOT_FOUND)
        }
        var job = resumeId
        var tracked = resumeId != null
        var cleared = false
        try {
            if (request != null) {
                onProgress(Step.UPLOAD, null)
                val caller = currentCoroutineContext().minusKey(Job)
                withContext(Dispatchers.IO) {
                    val key = upload(http, request) { fraction ->
                        withContext(caller) { onProgress(Step.UPLOAD, fraction) }
                    }
                    job = key
                    if (onAccepted != null) withContext(NonCancellable) {
                        val owner = prefs.edit().putString("owner-$key", http.sessionId)
                        if (!owner.commit())
                            throw AnalysisFailure(AnalysisErrorCode.STORAGE_ERROR)
                        onAccepted(key)
                        tracked = true
                    }
                }
                onProgress(Step.UPLOAD, 1f)
            }
            val id = requireNotNull(job)
            currentCoroutineContext().ensureActive()
            val path = "analyses/$id"
            onProgress(Step.ANALYZE, null)
            suspend fun enqueue() = withContext(Dispatchers.IO) {
                http.call("analyses", "POST", JSONObject().put("video_id", id).toString().toByteArray())
            }
            if (resumeId == null) enqueue()
            repeat(1500) { attempt ->
                if (resumeId == null || attempt > 0) delay(450)
                val state = withContext(Dispatchers.IO) { JSONObject(http.call("$path/status")) }
                when (state.getString("status")) {
                    "UPLOADED" -> enqueue()
                    "QUEUED", "PROCESSING" -> Unit
                    "REUPLOAD_REQUIRED", "CANCELLED" -> throw AnalysisFailure(AnalysisErrorCode.JOB_EXPIRED)
                    "FAILED" -> throw AnalysisFailure(AnalysisErrorCode.ANALYSIS_FAILED)
                    "COMPLETED" -> return withContext(Dispatchers.IO) {
                        val data = JSONObject(http.call("$path/result?include_strides=true"))
                        val images = data.remove("images") as? JSONObject
                        val extra = data.remove("stride_images") as? JSONObject
                        val raw = data.toString()
                        val result = parseResult(raw)
                        require(result.jobId == id && !result.isDemo)
                        val frames = Phase.entries.associateWith { phase ->
                            Base64.decode(requireNotNull(images).getString(phase.name.lowercase()), Base64.DEFAULT)
                        }
                        val strideImages = result.strideBook?.extraKeys.orEmpty().associateWith { key ->
                            currentCoroutineContext().ensureActive()
                            Base64.decode(requireNotNull(extra).getString(key), Base64.DEFAULT)
                        }
                        if (!tracked) cleared = runCatching { http.call(path, "DELETE") }.isSuccess
                        AnalysisPayload(raw, result, frames, remoteCleared = cleared, strideImages = strideImages)
                    }
                    else -> throw AnalysisFailure(AnalysisErrorCode.SERVER_ERROR)
                }
            }
            throw AnalysisFailure(AnalysisErrorCode.SERVER_ERROR)
        } catch (e: IOException) {
            currentCoroutineContext().ensureActive()
            throw AnalysisFailure(AnalysisErrorCode.NETWORK_ERROR)
        } finally {
            if (!tracked && !cleared) job?.let { id ->
                withContext(NonCancellable + Dispatchers.IO) {
                    runCatching { http.call("analyses/$id", "DELETE"); prefs.edit { remove("owner-$id") } }
                }
            }
        }
    }
}
