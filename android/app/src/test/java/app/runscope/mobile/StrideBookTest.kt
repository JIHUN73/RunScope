package app.runscope.mobile

import app.runscope.mobile.data.*
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class StrideBookTest {
    private val fixture = File("src/main/assets/illustrated_report.json").readText()
    private val data = parseResult(fixture)
    private val demo = illustratedBook(data)

    private fun encode(book: StrideBook): JSONObject {
        val rows = JSONArray()
        for (row in book.rows) {
            val scenes = JSONArray()
            for (frame in row.frames.values) {
                val items = JSONArray()
                for (c in frame.checks) {
                    val state = when (c.passed) { true -> "pass"; false -> "review"; null -> "unknown" }
                    items.put(JSONObject().put("title", c.title).put("detail", c.detail).put("state", state))
                }
                scenes.put(JSONObject().put("stage", frame.phase.ordinal + 1).put("frame", frame.frame)
                    .put("ms", frame.ms).put("score", frame.score ?: JSONObject.NULL).put("checks", items))
            }
            rows.put(JSONObject().put("id", row.id).put("side", row.side)
                .put("score", row.score ?: JSONObject.NULL).put("scenes", scenes))
        }
        return JSONObject().put("rows", rows).put("best_id", book.best.id)
    }

    @Test fun roundTripPreservesIncompleteSetsAndMatchesAllReviewCounts() {
        val raw = JSONObject(fixture).put("stride_book", encode(demo))
        val result = parseResult(raw.toString())
        val book = requireNotNull(result.strideBook)
        assertEquals(26, book.rows.size)
        assertEquals(24, book.rows.count { it.score != null })
        assertEquals(100, book.extraKeys.size)
        assertEquals("T001", book.best.id)
        assertEquals("T024", book.lowest.id)
        assertEquals("50", book.lowest.score!!.displayNumber())
        assertFalse(book.sameScore)
        for (review in result.strideSummary!!.reviews) {
            assertEquals(review.title, review.count, book.rows.count { row -> row.score != null &&
                row.frames.getValue(review.phase).checks.any { it.title == review.title && it.passed == false } })
        }
    }

    @Test fun tiesUseEarliestTimeAndPartialSetsOnlyCompeteForSinglePhase() {
        val first = demo.best
        val tied = demo.rows[1]
        val partial = demo.lowest.copy(score = null)
        val book = StrideBook(listOf(tied, first, partial), first)
        assertTrue(book.sameScore)
        assertEquals(first, book.lowest)
        assertEquals(partial, book.minima[Phase.LANDING])
        assertEquals(first, book.minima[Phase.RECOVERY])
        assertEquals(first, StrideBook(listOf(first), first).lowest)
    }

    @Test fun missingOrDamagedBookDoesNotHideLegacyReport() {
        assertNull(data.strideBook)
        for (damage in listOf("id", "score", "scenes")) {
            val encoded = encode(demo)
            encoded.getJSONArray("rows").getJSONObject(0).put(damage, "../bad")
            val result = parseResult(JSONObject(fixture).put("stride_book", encoded).toString())
            assertEquals(data, result)
        }
    }
}
