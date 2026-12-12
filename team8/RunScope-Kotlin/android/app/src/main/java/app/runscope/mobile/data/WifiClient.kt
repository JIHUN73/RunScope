package app.runscope.mobile.data

import android.content.Context
import androidx.core.content.edit
import androidx.core.net.toUri
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.io.IOException

internal fun isAndroidStudioDevice(): Boolean = run {
    android.os.Build.HARDWARE in setOf("goldfish", "ranchu") || android.os.Build.PRODUCT.startsWith("sdk_gphone") ||
        android.os.Build.MODEL.contains("Android SDK built for") || android.os.Build.FINGERPRINT.startsWith("google/sdk_gphone")
}

internal class WifiClient(private val context: Context) : AnalysisClient {
    override val isDemo = false

    private val pair by lazy {
        val prefs = context.getSharedPreferences("wifi", Context.MODE_PRIVATE)
        val device = prefs.getString("identity", null) ?: java.util.UUID.randomUUID().toString().also { identity ->
            prefs.edit { putString("identity", identity) }
        }
        WifiPair(context.assets.open("pc.crt").use { it.readBytes() }, device)
    }

    suspend fun pcVideos() = withContext(Dispatchers.IO) {
        check(isAndroidStudioDevice())
        val rows = JSONObject(pair.emulator().call("pc-videos")).getJSONArray("videos")
        List(rows.length()) { index ->
            val row = rows.getJSONObject(index)
            row.getString("id") to row.getString("name")
        }
    }

    suspend fun pcInfo(id: String): VideoInfo = withContext(Dispatchers.IO) {
        check(isAndroidStudioDevice() && id.matches(Regex("[a-f0-9]{64}")))
        val row = JSONObject(pair.emulator().call("pc-videos/$id"))
        VideoInfo("pcvideo://local/$id".toUri(),row.getString("name"),
            row.getLong("duration"),row.getInt("width"),row.getInt("height"),
            row.optDouble("fps").takeIf { it.isFinite() },row.getLong("size"))
    }

    override suspend fun deleteRemote(jobId: String): RemoteDeleteResult = withContext(Dispatchers.IO) {
        if (!jobId.matches(Regex("[0-9a-f]{32}"))) return@withContext RemoteDeleteResult.PENDING
        val http = if (isAndroidStudioDevice()) pair.emulator() else pair.discover()
        http.call("analyses/$jobId", "DELETE")
        RemoteDeleteResult.DELETED
    }

    override suspend fun analyze(request: AnalysisRequest, onProgress: (Step, Float?) -> Unit): AnalysisPayload {
        onProgress(Step.DISCOVER, null)
        val http = try {
            withContext(Dispatchers.IO) {
                if (isAndroidStudioDevice()) return@withContext pair.emulator()
                val wifi = context.applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)
                val lock = wifi?.createMulticastLock("RunScope.discovery")
                try {
                    runCatching { lock?.acquire() }
                    pair.discover()
                } finally {
                    if (lock?.isHeld == true) lock.release()
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            throw AnalysisFailure(AnalysisErrorCode.PC_NOT_FOUND)
        }
        var job: String? = null
        var completed = false
        try {
            onProgress(Step.UPLOAD, null)
            withContext(Dispatchers.IO) {
                if (request.video.uri.scheme == "pcvideo") {
                    check(isAndroidStudioDevice())
                    val data = JSONObject().put("speed_kmh", requireNotNull(request.speedKmh))
                    val raw = http.call("pc-videos/"+request.video.uri.lastPathSegment,"POST",data.toString().toByteArray())
                    job = JSONObject(raw).getString("video_id")
                    return@withContext
                }
                val temp = File.createTempFile("run-", ".tmp", context.cacheDir)
                try {
                    val input = context.contentResolver.openInputStream(request.video.uri)
                        ?: throw AnalysisFailure(AnalysisErrorCode.VIDEO_CORRUPTED)
                    input.use { src ->
                        temp.outputStream().use { dest ->
                            val buf = ByteArray(65536)
                            var size = 0
                            while (true) {
                                ensureActive()
                                val n = src.read(buf)
                                if (n < 0) break
                                size += n
                                if (size > 50*1024*1024) throw AnalysisFailure(AnalysisErrorCode.VIDEO_TOO_LARGE)
                                dest.write(buf, 0, n)
                            }
                        }
                    }
                    val id = JSONObject(http.call("videos","POST",file=temp,speed=requireNotNull(request.speedKmh))).getString("video_id")
                    require(id.matches(Regex("[a-f0-9]{32}")))
                    job = id
                } finally { temp.delete() }
            }
            val id = requireNotNull(job)
            val url = "analyses/$id"
            onProgress(Step.ANALYZE, null)
            withContext(Dispatchers.IO) {
                http.call("analyses","POST",JSONObject().put("video_id",id).toString().toByteArray())
            }
            repeat(1800) {
                delay(400)
                val state = withContext(Dispatchers.IO) { JSONObject(http.call("$url/status")) }
                when (state.getString("status")) {
                    "QUEUED","PROCESSING" -> onProgress(Step.ANALYZE,null)
                    "COMPLETED" -> {
                        completed = true
                        return withContext(Dispatchers.IO) {
                            val data = JSONObject(http.call("$url/result"))
                            val images = data.remove("images") as? JSONObject
                            val raw = data.toString()
                            val result = parseResult(raw)
                            require(result.jobId == id && !result.isDemo)
                            val frames = Phase.entries.associateWith { phase ->
                                android.util.Base64.decode(requireNotNull(images).getString(phase.name.lowercase()), android.util.Base64.DEFAULT)
                            }
                            AnalysisPayload(raw, result, frames)
                        }
                    }
                    "FAILED" -> throw AnalysisFailure(AnalysisErrorCode.ANALYSIS_FAILED)
                    else -> throw AnalysisFailure(AnalysisErrorCode.SERVER_ERROR)
                }
            }
            throw AnalysisFailure(AnalysisErrorCode.SERVER_ERROR)
        } catch (e: IOException) {
            throw AnalysisFailure(AnalysisErrorCode.NETWORK_ERROR)
        } finally {
            job?.let { id ->
                withContext(NonCancellable + Dispatchers.IO) {
                    if (!completed) runCatching { http.call("analyses/$id/cancel","POST",ByteArray(0)) }
                    runCatching { http.call("analyses/$id","DELETE") }
                }
            }
        }
    }
}

