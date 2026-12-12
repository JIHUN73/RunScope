package app.runscope.mobile.data

import java.util.Calendar

internal enum class RecordOrder(val label: String) {
    RECENT("최신순"), FIRST("오래된순"), SCORE("점수 높은순"), NAME("이름순")
}

internal enum class RecordPeriod(val label: String, val days: Int) {
    ALL("전체 기간", 0), WEEK("최근 7일", 7), MONTH("최근 30일", 30)
}

internal fun filterRecords(records: List<SavedReport>, query: String, period: RecordPeriod,
                           order: RecordOrder, now: Long = System.currentTimeMillis()): List<SavedReport> {
    val since = if (period.days == 0) Long.MIN_VALUE else Calendar.getInstance().run {
        timeInMillis = now
        add(Calendar.DAY_OF_YEAR, 1 - period.days)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        timeInMillis
    }
    val text = query.trim()
    val matching = records.filter { record ->
        record.date >= since && (text.isEmpty() || listOf(record.name, record.memo, record.timestamp)
            .any { it.contains(text, ignoreCase = true) })
    }
    val recent = compareByDescending<SavedReport> { it.date }.thenByDescending { it.id }
    return matching.sortedWith(when (order) {
        RecordOrder.RECENT -> recent
        RecordOrder.FIRST -> recent.reversed()
        RecordOrder.SCORE -> compareByDescending<SavedReport> { it.result.score }.then(recent)
        RecordOrder.NAME -> compareBy<SavedReport> { it.name.lowercase() }.then(recent)
    })
}

// v0.6 stores the immutable treadmill speed at the start of the local memo.
internal val SavedReport.speedLabel: String?
    get() = if (result.isDemo) null else memo.substringBefore(" · ").takeIf {
        it.endsWith(" km/h") && parseSpeed(it.removeSuffix(" km/h")) != null
    }
internal val SavedReport.editableMemo: String
    get() = if (speedLabel == null) memo else memo.substringAfter(" · ", "")

internal data class CheckItem(val title: String, val measured: String, val rule: String, val passed: Boolean)

// Accept only a complete server checklist. Other schemas and old free text stay readable as-is.
internal fun checklist(note: String, reviewFirst: Boolean = true): List<CheckItem> {
    val rows = note.trim().lines()
    if (rows.size != 3) return emptyList()
    return rows.map { row ->
        val passed = when (row.substringBefore(" · ")) {
            "충족" -> true
            "확인 필요" -> false
            else -> return emptyList()
        }
        val body = row.substringAfter(" · ", "")
        val title = body.substringBeforeLast(" (", "")
        val detail = body.substringAfterLast(" (", "").removeSuffix(")")
        val value = detail.substringBefore(" · ", "")
        val rule = detail.substringAfter(" · ", "")
        if (title.isBlank() || value.isBlank() || rule.isBlank() || !body.endsWith(")")) return emptyList()
        // Earlier servers rounded nonzero displacements to signed zero before display.
        val measured = when {
            passed && value == "+0.0%" && rule.endsWith("> 0") -> "0% ~ +0.05% 사이"
            passed && value == "-0.0%" && rule.endsWith("< 0") -> "-0.05% ~ 0% 사이"
            !passed && value == "+8.0°" && rule == "수직에서 8° 이하" -> "8° 초과"
            !passed && value == "+40.0°" && rule == "최대 굽힘 40° 이상" -> "40° 미만"
            else -> value
        }
        CheckItem(title, measured, rule, passed)
    }.let { if (reviewFirst) it.sortedBy { item -> item.passed } else it }
}

internal val AnalysisResult.totalPassed: Int?
    get() {
        if (!usesChecklist || measurements.size != 4) return null
        val rows = measurements.flatMap { checklist(it.note) }
        return if (rows.size == 12) rows.count { it.passed } else null
    }
