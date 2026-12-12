package app.runscope.mobile

import app.runscope.mobile.data.*
import java.io.File
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class StrideSummaryTest {
    private val fixture = File("src/main/assets/illustrated_report.json").readText()

    @Test fun readOnlyIllustrationHasMatchingChecksAndAverages() {
        val original = parseResult(fixture)
        val example = original.copy(illustratedExample = true)
        assertTrue(original.isDemo)
        assertFalse(original.usesChecklist)
        assertEquals(10, example.totalPassed)
        val stats = requireNotNull(example.strideSummary)
        assertEquals(24, stats.eligible)
        assertEquals("80.6", stats.average.displayNumber())
        assertEquals(17, stats.repeated.first().count)
        assertTrue(stats.repeated.all { it.count >= 2 })
        val catalog = readGuides(File("src/main/assets/running_guides.json").readText())
        assertTrue(stats.repeated.all { it.title in catalog.getValue(it.phase).byCheck })
        assertEquals(listOf(Phase.BRAKING, Phase.RECOVERY), example.feedback(catalog).map { it.phase })
        assertTrue(stats.reviews.all { it.title in catalog.getValue(it.phase).cues })
    }

    @Test fun aggregateDoesNotChangeSelectionOrInventMissingInformation() {
        val original = JSONObject(fixture)
        val summary = original.getJSONObject("stride_summary")
        for (bad in listOf(JSONObject(summary.toString()).put("average", 100),
            JSONObject(summary.toString()).put("eligible", 30),
            JSONObject(summary.toString()).also { it.getJSONArray("reviews").getJSONObject(0).put("count", -1) },
            JSONObject(summary.toString()).also { it.getJSONArray("reviews").remove(1) }, null)) {
            val parsed = parseResult(original.put("stride_summary",bad as Any?).toString())
            assertNull(parsed.strideSummary)
            assertEquals("83.3", parsed.score?.displayNumber())
            assertEquals(4, parsed.measurements.size)
        }
    }

    @Test fun nearZeroLegacyLabelsAgreeWithDecision() {
        val rows = checklist("충족 · A (+0.0% · 변화 > 0)\n충족 · B (-0.0% · 변화 < 0)\n확인 필요 · C (+40.0° · 최대 굽힘 40° 이상)")
        assertEquals(3, rows.size)
        assertEquals("40° 미만", rows.first().measured)
        assertTrue(rows[1].measured.contains("+0.05%"))
        assertTrue(rows[2].measured.contains("-0.05%"))
    }
}
