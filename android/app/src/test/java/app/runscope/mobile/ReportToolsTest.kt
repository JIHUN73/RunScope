package app.runscope.mobile

import app.runscope.mobile.data.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ReportToolsTest {
    private val result = parseResult(File("src/main/assets/example_a.json").readText())
    private val live = result.copy(isDemo = false)
    private val record = SavedReport(1, 1000L, "B", "9.5 km/h · 저녁", live)

    @Test fun preservesOriginalSpeed() {
        assertEquals("9.5 km/h", record.speedLabel)
        assertEquals("저녁", record.editableMemo)
        assertEquals("", record.copy(memo = "9.5 km/h").editableMemo)
        assertEquals("9.5 km/h · 저녁", record.copy(result = result).editableMemo)
        assertNull(record.copy(memo = "기록").speedLabel)
    }

    @Test fun checklistPreservesServerDecisionAndRule() {
        val rows = checklist("충족 · 전방 (+0.0% · 변화 > 0)\n확인 필요 · 굽힘 (+23.3° · 최대 굽힘 40° 이상)\n충족 · 골반 (-1.0% · 변화 < 0)")
        assertEquals(3, rows.size)
        assertFalse(rows.first().passed)
        assertEquals("최대 굽힘 40° 이상",rows.first().rule)
        assertEquals("+23.3°", rows.first().measured)
        assertEquals(2, rows.count { it.passed })
        assertTrue(checklist("다른 형식의 측정값").isEmpty())
        assertNull(result.totalPassed)
    }

    @Test fun searchPeriodOrderAndMissingScores() {
        val latest = record.copy(id = 2L, date = 35L*86400000, name = "A", memo = "아침", result = live.copy(score = null))
        val records = listOf(record.copy(result = live.copy(score = 74.toBigDecimal())), latest)
        fun ids(text: String = "", period: RecordPeriod = RecordPeriod.ALL, order: RecordOrder = RecordOrder.RECENT) =
            filterRecords(records,text,period,order,latest.date).map { it.id }
        assertEquals(listOf(2L,1L), ids())
        assertEquals(listOf(1L), ids(" 저녁 "))
        assertEquals(listOf(2L), ids("a"))
        assertEquals(listOf(2L), ids(period = RecordPeriod.MONTH))
        assertEquals(listOf(1L,2L), ids(order = RecordOrder.SCORE))
        assertEquals(listOf(1L,2L), ids(order = RecordOrder.FIRST))
        assertEquals(listOf(2L,1L), ids(order = RecordOrder.NAME))
    }
}
