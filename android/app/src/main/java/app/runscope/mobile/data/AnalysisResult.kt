package app.runscope.mobile.data

import org.json.JSONObject
import java.math.BigDecimal
import java.net.URI
import java.util.Locale

internal data class PhaseResult(
    val phase: Phase, val metric: String, val number: BigDecimal, val unit: String,
    val reference: String?, val rating: FormRating, val note: String,
    val frame: Int?, val timeMs: Long?, val imageRef: String?,
) {
    val display get() = number.toPlainString() + unit

    fun differenceFrom(older: PhaseResult): String {
        if (phase != older.phase || unit != older.unit || metric != older.metric) return "—"
        val change = number.subtract(older.number).stripTrailingZeros()
        val sign = if (change.signum() > 0) "+" else ""
        return sign + change.toPlainString() + if (unit == "%") "%p" else unit
    }
}

internal data class QualityGate(val status: String, val reason: String?)
internal data class Recommendation(
    val title: String, val description: String?, val url: String?,
    val phase: Phase? = null, val checks: List<String> = emptyList(),
)

internal enum class CadenceStatus { ESTIMATED, INSUFFICIENT, UNSTABLE }
internal data class AnalysisResult(
    val jobId: String?, val isDemo: Boolean, val label: String, val strides: Int,
    val fps: BigDecimal?, val cadenceSpm: BigDecimal?, val score: BigDecimal?,
    val qualityGate: QualityGate, val measurements: List<PhaseResult>,
    val recommendations: List<Recommendation>,
    val cadenceStatus: CadenceStatus? = null, val cadenceIntervals: Int? = null,
    val strideSummary: StrideSummary? = null,
    val illustratedExample: Boolean = false,
    val strideBook: StrideBook? = null,
) {
    val usesChecklist get() = !isDemo || illustratedExample
    val title get() = if (isDemo) "모의 분석 · $label" else label
}

private fun JSONObject.text(key: String): String =
    (get(key) as String).trim().also { require(it.isNotEmpty()) }

private fun JSONObject.optionalText(key: String) = if (isNull(key)) null else text(key)
private fun JSONObject.number(key: String): BigDecimal {
    val value = (get(key) as Number).toString().toBigDecimal()
    require(value.signum() >= 0 && value.scale() in -100..100)
    return value
}

private fun JSONObject.optionalNumber(key: String) = if (isNull(key)) null else number(key)

internal fun parseResult(json: String): AnalysisResult {
    val data = JSONObject(json)
    val version = data.number("schema").intValueExact()
    require(version == 1 || version == 2)
    val legacy = version == 1
    val source = if (legacy) "demo" else data.text("source")
    require(source == "demo" || source == "live")
    val gate = if (legacy) QualityGate("pass", null) else data.getJSONObject("quality_gate").run {
        QualityGate(text("status"), optionalText("reason"))
    }
    if (gate.status == "hold") {
        val code = AnalysisErrorCode.entries.find { it.name == gate.reason && it.recovery != Recovery.RETRY }
        throw AnalysisFailure(code ?: AnalysisErrorCode.LOW_VISIBILITY, gate.reason)
    }
    require(gate.status == "pass")
    val strides = data.number("strides").intValueExact()
    require(strides > 0)
    val phases = data.getJSONObject("phases")
    val measurements = Phase.entries.map { phase ->
        val row = phases.getJSONObject(phase.name.lowercase(Locale.ROOT))
        val template = if (legacy) SampleReports.form.scenes.first { it.phase == phase }.evidence as Evidence.Form else null
        val unit = if (legacy) (if (phase == Phase.LANDING) "%" else "°") else row.text("unit")
        require(unit == "%" || unit == "°")
        val number = row.number("value")
        require(number <= (if (unit == "%") 100 else 180).toBigDecimal())
        PhaseResult(phase, template?.metric ?: row.text("metric"), number, unit,
            if (legacy) template?.reference else row.optionalText("reference"),
            FormRating.valueOf(row.text("rating")), row.text("note"),
            row.optionalNumber("frame")?.intValueExact(), row.optionalNumber("time_ms")?.longValueExact(),
            row.optionalText("image_ref"))
    }
    val tips = if (data.isNull("recommendations")) emptyList() else data.getJSONArray("recommendations").run {
        List(length()) { i ->
            val tip = getJSONObject(i)
            val url = tip.optionalText("url")?.also {
                val uri = URI(it)
                require(uri.scheme == "https" && uri.host != null && uri.userInfo == null)
            }
            val phase = tip.optionalText("phase")?.let { name ->
                Phase.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
            }
            val checks = tip.optJSONArray("checks")?.let { names ->
                List(names.length()) { names.getString(it) }
            }.orEmpty()
            Recommendation(tip.text("title"), tip.optionalText("description"), url, phase, checks)
        }
    }
    val cadenceStatus = data.optionalText("cadence_status")?.let { name ->
        CadenceStatus.entries.firstOrNull { it.name.equals(name, ignoreCase = true) }
    }
    val cadence = data.optionalNumber("cadence_spm")?.also { require(it.signum() > 0) }
        ?.takeIf { cadenceStatus == null || cadenceStatus == CadenceStatus.ESTIMATED }
    val summary = readStrideSummary(data.optJSONObject("stride_summary"), strides)
    val score = data.optionalNumber("score")?.also { require(it <= 100.toBigDecimal()) }
    return AnalysisResult(if (legacy) null else data.text("job_id"), source == "demo",
        if (legacy) "예시 " + data.text("example") else data.text("label"), strides,
        data.optionalNumber("fps")?.also { require(it.signum() > 0) },
        cadence,
        score,
        gate, measurements, tips, cadenceStatus,
        data.optionalNumber("cadence_intervals")?.intValueExact()?.takeIf { cadence != null && it > 0 },
        summary, strideBook = readStrideBook(data.optJSONObject("stride_book"), strides, summary, score))
}
