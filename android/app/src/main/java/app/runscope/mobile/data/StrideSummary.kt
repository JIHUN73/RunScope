package app.runscope.mobile.data

import java.math.BigDecimal
import kotlin.math.abs
import org.json.JSONObject

internal data class ReviewCount(val phase: Phase, val title: String, val count: Int)
internal data class StrideSummary(val eligible: Int, val average: BigDecimal, val reviews: List<ReviewCount>) {
    val repeated get() = reviews.filter { it.count >= 2 }
    val headline get() = repeated.firstOrNull()?.let { "${it.title} · ${eligible}개 중 ${it.count}개에서 확인 필요" }
}

// Aggregates are optional. A partial or inconsistent extension must not hide an older report.
internal fun readStrideSummary(data: JSONObject?, detected: Int): StrideSummary? {
    if (data == null) return null
    return runCatching {
        fun JSONObject.decimal(key: String) = (get(key) as Number).toString().toBigDecimal()
        val n = data.decimal("eligible").intValueExact()
        require(n in 1..detected)
        val score = data.decimal("average")
        require(score.signum() >= 0 && score <= 100.toBigDecimal() && score.scale() in 0..1)
        val items = data.getJSONArray("reviews")
        require(items.length() == 12)
        val rows = List(12) { i ->
            val row = items.getJSONObject(i)
            val phase = Phase.entries.first { it.name.equals(row.getString("phase"), ignoreCase = true) }
            val title = row.getString("title")
            val count = row.decimal("count").intValueExact()
            require(count in 0..n && title.isNotBlank())
            ReviewCount(phase, title, count)
        }
        require(Phase.entries.all { phase -> rows.filter { it.phase == phase }.map { it.title }.distinct().size == 3 })
        val expected = 100.0 * (1 - rows.sumOf { it.count.toLong() } / (n * 12.0))
        require(abs(expected - score.toDouble()) <= 0.050001)
        StrideSummary(n, score, rows.sortedByDescending { it.count })
    }.getOrNull()
}
