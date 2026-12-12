package app.runscope.mobile.data

import kotlin.math.roundToInt

// Only the built-in illustration uses these fictional measurements. Each row lists
// the review items (in checklist order) for one stride in illustrated_report.json.
internal fun illustratedBook(data: AnalysisResult): StrideBook {
    require(data.isDemo && data.jobId == "illustration")
    val reviews = listOf(
        listOf(3, 11), listOf(0, 6), listOf(3, 11), listOf(3, 4), listOf(3, 7), listOf(0, 4),
        listOf(3, 9, 11), listOf(3, 7), listOf(0, 9), listOf(2, 3, 11), listOf(0, 3, 8),
        listOf(0, 6), listOf(3, 11), listOf(3, 8, 9), listOf(3, 7), listOf(0, 11),
        listOf(3, 4), listOf(3, 7), listOf(0, 4), listOf(3, 11), listOf(3, 7), listOf(0, 6),
        listOf(3, 11), listOf(0, 2, 3, 4, 6, 11)
    )
    val other = listOf("+12.7°", "-1.5%", "+0.4%", "+42.0°", "+0.5%", "-1.0%",
        "+2.7%", "-2.4°", "-0.5%", "-2.1%", "-1.3%", "+3.8%")
    val template = data.measurements.flatMap { checklist(it.note, reviewFirst = false) }
    val rows = List(data.strides) { index ->
        val review = reviews.getOrNull(index)
        val frames = Phase.entries.associateWith { phase ->
            val stage = phase.ordinal
            val checks = List(3) { offset ->
                val key = stage * 3 + offset
                val item = template[key]
                val passed = when {
                    review == null && stage == index % 4 && offset == 2 -> null
                    review == null -> item.passed
                    else -> key !in review
                }
                val value = if (passed == item.passed) item.measured else other[key]
                StrideCheck(item.title, if (passed == null) "관절 위치 확인 불가" else "$value · ${item.rule}", passed)
            }
            val frame = 1 + (index * 60 / 172.5 * 30).roundToInt() + listOf(0, 2, 5, 14)[stage]
            val points = if (checks.any { it.passed == null }) null else (100.0 * checks.count { it.passed == true } / 3).roundToInt()
            StrideFrame(phase, frame, ((frame - 1) * 1000.0 / 30).roundToInt().toLong(), points, checks)
        }
        val score = review?.let { ((12 - it.size) * 1000.0 / 12).roundToInt().toBigDecimal().movePointLeft(1) }
        Stride("T" + (index + 1).toString().padStart(3, '0'), if (index % 2 == 0) "left" else "right", score, frames)
    }
    return StrideBook(rows, rows.first())
}
