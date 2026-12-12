package app.runscope.mobile

import app.runscope.mobile.data.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class AnalysisTest {
    private val legacy = requireNotNull(javaClass.getResource("/legacy.json")).readText()
    private val a = File("src/main/assets/example_a.json").readText()
    private val b = File("src/main/assets/example_b.json").readText()

    @Test fun legacyResult() {
        val result = parseResult(legacy)
        assertTrue(result.isDemo)
        assertNull(result.jobId)
        assertEquals("예시 A", result.label)
        assertEquals(parseResult(a).measurements, result.measurements)
    }

    @Test fun bundledExamples() {
        for (source in listOf(a, b)) {
            val result = parseResult(source)
            assertEquals(4, result.measurements.size)
            assertNull(result.cadenceSpm)
            assertNull(result.score)
            assertTrue(result.recommendations.isEmpty())
            assertEquals("pass", result.qualityGate.status)
        }
    }

    @Test fun liveResultWithOptionalFields() {
        val json = JSONObject(a).put("source", "live").put("job_id", "test-1")
            .put("label", "테스트").put("score", 90).put("cadence_spm", 165)
            .put("recommendations", JSONArray().put(JSONObject().put("title", "테스트 자료")
                .put("description", "설명").put("url", "https://example.org/test")))
        json.getJSONObject("phases").getJSONObject("landing")
            .put("frame", 6).put("time_ms", 200).put("image_ref", "landing.webp")
        val result = parseResult(json.toString())
        assertFalse(result.isDemo)
        assertEquals(90.toBigDecimal(), result.score)
        assertEquals(165.toBigDecimal(), result.cadenceSpm)
        assertEquals("테스트 자료", result.recommendations.single().title)
        assertEquals(200L, result.measurements.first().timeMs)
        assertEquals(6, result.measurements.first().frame)
        assertEquals("landing.webp", result.measurements.first().imageRef)
    }

    @Test fun invalidMetadata() {
        for ((key, value) in listOf("schema" to 3, "schema" to 1.5, "strides" to -1,
            "score" to 101, "cadence_spm" to -1, "fps" to 0, "source" to "unknown")) {
            assertThrows(Exception::class.java) { parseResult(JSONObject(a).put(key, value).toString()) }
        }
    }

    @Test fun invalidMeasurements() {
        for ((key, value) in listOf("value" to -1, "value" to 101, "note" to "  ",
            "rating" to "INVALID", "frame" to -1, "time_ms" to -1, "unit" to "invalid")) {
            val json = JSONObject(a)
            json.getJSONObject("phases").getJSONObject("landing").put(key, value)
            assertThrows(Exception::class.java) { parseResult(json.toString()) }
        }
        val json = JSONObject(b)
        json.getJSONObject("phases").getJSONObject("braking").put("value", 181)
        assertThrows(Exception::class.java) { parseResult(json.toString()) }
    }

    @Test fun heldAnalysisDoesNotBecomeReport() {
        val json = JSONObject(a)
        json.getJSONObject("quality_gate").put("status", "hold").put("reason", "FEET_OCCLUDED")
        val error = assertThrows(AnalysisFailure::class.java) { parseResult(json.toString()) }
        assertEquals(AnalysisErrorCode.FEET_OCCLUDED, error.code)
    }

    @Test fun differenceUsesPercentagePointsAndAngles() {
        val older = parseResult(legacy).measurements
        val newer = parseResult(b).measurements
        assertEquals(listOf("+11%p", "-3.4°", "+0.7°", "+1.6°"),
            newer.zip(older).map { (next, prev) -> next.differenceFrom(prev) })
        assertEquals("0°", older[1].differenceFrom(older[1]))
        assertEquals("—", newer[1].differenceFrom(older[0]))
    }

    @Test fun warningsDoNotBlock() {
        val policy = VideoPolicy()
        val warning = validateVideo(9_999, Long.MAX_VALUE, policy)
        assertTrue(warning.softWarnings.isNotEmpty())
        assertTrue(warning.hardErrors.isEmpty())
        for (ms in listOf(10_000L, 15_000L)) assertTrue(validateVideo(ms, null, policy).softWarnings.isEmpty())
    }

    @Test fun configuredLimitsBlockOnlyOutsideBoundaries() {
        val policy = VideoPolicy(minDurationMs = 1000, maxDurationMs = 60000, maxBytes = 1024)
        assertTrue(validateVideo(1000, 1024, policy).hardErrors.isEmpty())
        assertTrue(validateVideo(60000, 1024, policy).hardErrors.isEmpty())
        assertEquals(listOf(AnalysisErrorCode.VIDEO_TOO_SHORT), validateVideo(999, null, policy).hardErrors)
        assertEquals(listOf(AnalysisErrorCode.VIDEO_TOO_LONG, AnalysisErrorCode.VIDEO_TOO_LARGE),
            validateVideo(60001, 1025, policy).hardErrors)
    }

    @Test fun errorsHaveLocalizedActions() {
        AnalysisErrorCode.entries.forEach { assertTrue(it.message.contains(Regex("[가-힣]"))) }
        assertEquals(Recovery.GUIDE, AnalysisErrorCode.FEET_OCCLUDED.recovery)
        assertEquals(Recovery.GUIDE, AnalysisErrorCode.LOW_VISIBILITY.recovery)
        assertEquals(Recovery.RETRY, AnalysisErrorCode.ANALYSIS_FAILED.recovery)
        assertEquals(Recovery.RETRY, AnalysisErrorCode.ANALYSIS_FAILED.recovery)
        assertEquals(Recovery.PICK, AnalysisErrorCode.VIDEO_CORRUPTED.recovery)
    }

    @Test fun badRowsAreIsolated() {
        val rows = sequenceOf(legacy, "{", b, "{}", a).mapIndexed { index, raw ->
            HistoryRow(index.toLong(), 0, "test", "memo", raw)
        }
        val loaded = loadRows(rows)
        assertEquals(2, loaded.corruptedCount)
        assertEquals(listOf(0L, 2L, 4L), loaded.reports.map { it.id })
    }

    @Test fun liveHoldReasonIsPreserved() {
        for (code in listOf(AnalysisErrorCode.VIDEO_TOO_SHORT, AnalysisErrorCode.VIDEO_FPS_TOO_LOW,
            AnalysisErrorCode.LOW_VISIBILITY, AnalysisErrorCode.NO_VALID_STRIDE, AnalysisErrorCode.NO_RUNNER_DETECTED)) {
            val failure = assertThrows(AnalysisFailure::class.java) {
                parseResult("""{"schema":2,"source":"live","quality_gate":{"status":"hold","reason":"${code.name}"}}""")
            }
            assertEquals(code, failure.code)
        }
    }

    @Test fun speedAndVideoLimits() {
        listOf("0", "-1", "40.1", "NaN", "Infinity", "").forEach { assertNull(parseSpeed(it)) }
        assertEquals(9.5, parseSpeed("9,5")!!, 0.0)
        assertEquals(40.0, parseSpeed("40")!!, 0.0)
        assertTrue(validateVideo(3000, 50L*1024*1024, devicePolicy).hardErrors.isEmpty())
        assertEquals(listOf(AnalysisErrorCode.VIDEO_TOO_SHORT, AnalysisErrorCode.VIDEO_TOO_LARGE),
            validateVideo(2999, 50L*1024*1024+1, devicePolicy).hardErrors)
    }
}
