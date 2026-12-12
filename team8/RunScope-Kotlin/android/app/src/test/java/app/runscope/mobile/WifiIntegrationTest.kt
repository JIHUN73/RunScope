package app.runscope.mobile

import app.runscope.mobile.data.AnalysisErrorCode
import app.runscope.mobile.data.AnalysisFailure
import app.runscope.mobile.data.WifiPair
import app.runscope.mobile.data.parseResult
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.UUID

class WifiIntegrationTest {
    // The bundled 10 fps clip fails the frame-rate check before the duration check.
    private fun checkSyntheticResult(json: String, id: String) {
        val data = JSONObject(json)
        require(data.getInt("schema") == 2 && data.getString("source") == "live")
        require(data.getString("job_id") == id)
        require(data.getJSONObject("quality_gate").getString("status") == "hold")
        require(!data.has("images") && !data.has("score"))
        val failure = assertThrows(AnalysisFailure::class.java) { parseResult(json) }
        assertEquals(AnalysisErrorCode.VIDEO_FPS_TOO_LOW, failure.code)
    }

    private fun response() = JSONObject().put("schema", 2).put("source", "live").put("job_id", "a")
        .put("quality_gate", JSONObject().put("status", "hold").put("reason", "VIDEO_FPS_TOO_LOW"))

    @Test fun lowFrameRateIsReported() {
        checkSyntheticResult(response().toString(), "a")
    }

    @Test fun rejectsDemoAndUnrelatedJobs() {
        assertThrows(IllegalArgumentException::class.java) {
            checkSyntheticResult(response().put("source", "demo").toString(), "a")
        }
        assertThrows(IllegalArgumentException::class.java) {
            checkSyntheticResult(response().toString(), "b")
        }
    }

    @Test fun roundTrip() {
        assumeTrue(System.getenv("RUNSCOPE_WIFI_TEST") == "1")
        val clip = File("src/androidTest/assets/synthetic.mp4")
        check(clip.isFile)
        val base = System.getenv("LOCALAPPDATA") ?: "${System.getProperty("user.home")}/Library/Application Support"
        val cert = File(System.getenv("RUNSCOPE_PAIR_CERT") ?: "$base/RunScopeTeam/pair/server.crt")
        val device = UUID.fromString(requireNotNull(System.getenv("TEST_DEVICE"))).toString()
        val http = runBlocking { WifiPair(cert.readBytes(), device).discover() }
        val data = http.call("videos", "POST", file = clip, speed = 9.5)
        val id = JSONObject(data).getString("video_id")
        require(id.matches(Regex("[0-9a-f]{32}")))
        val path = "analyses/$id"
        try {
            val request = JSONObject().put("video_id", id).toString().toByteArray()
            val job = JSONObject(http.call("analyses", "POST", request))
            assertEquals(id, job.getString("job_id"))
            val deadline = System.nanoTime() + 120_000_000_000L
            while (System.nanoTime() < deadline) {
                when (val status = JSONObject(http.call("$path/status")).getString("status")) {
                    "COMPLETED" -> return checkSyntheticResult(http.call("$path/result"), id)
                    "QUEUED", "PROCESSING" -> Thread.sleep(500)
                    else -> error("Unexpected analysis status: $status")
                }
            }
            error("Timed out waiting for analysis")
        } finally {
            http.call(path, "DELETE")
        }
    }
}
