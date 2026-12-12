package app.runscope.mobile.data

import org.json.JSONObject
import java.io.File
import java.math.BigDecimal
import kotlin.math.roundToInt

internal data class StrideCheck(val title: String, val detail: String, val passed: Boolean?)

internal data class StrideFrame(
    val phase: Phase, val frame: Int, val ms: Long, val score: Int?, val checks: List<StrideCheck>,
)

internal data class Stride(
    val id: String, val side: String, val score: BigDecimal?, val frames: Map<Phase, StrideFrame>,
) {
    val label get() = "$id · " + if (side == "left") "왼발" else "오른발"
    fun imageKey(phase: Phase) = "$id-${phase.ordinal + 1}"
}

internal class StrideBook(val rows: List<Stride>, val best: Stride) {
    private val ranked = rows.filter { it.score != null }
    val lowest = ranked.minWith(compareBy<Stride> { it.score }.thenBy { it.frames.getValue(Phase.LANDING).ms })
    val sameScore get() = lowest.score!!.compareTo(best.score!!) == 0
    // A scored scene is usable even when another stage of this stride was occluded.
    val minima = Phase.entries.associateWith { phase ->
        rows.filter { it.frames[phase]?.score != null }
            .minWith(compareBy<Stride> { it.frames.getValue(phase).score }.thenBy { it.frames.getValue(phase).ms })
    }
    val extraKeys = rows.filterNot { it == best }.flatMap { s -> s.frames.keys.map(s::imageKey) }
}

private val strideId = Regex("T[0-9]{3,6}")

// Validate the extension independently. An old or damaged extension must not mask the main report.
internal fun readStrideBook(data: JSONObject?, detected: Int, summary: StrideSummary?, score: BigDecimal?): StrideBook? {
    if (data == null || summary == null || score == null) return null
    return runCatching {
        val raw = data.getJSONArray("rows")
        require(raw.length() == detected && detected in 1..150)
        val rows = List(detected) { i ->
            val row = raw.getJSONObject(i)
            val id = row.getString("id").also { require(strideId.matches(it)) }
            val side = row.getString("side").also { require(it == "left" || it == "right") }
            val scenes = row.getJSONArray("scenes")
            require(scenes.length() in 1..4)
            val frames = List(scenes.length()) { j ->
                val scene = scenes.getJSONObject(j)
                val phase = Phase.entries[scene.getInt("stage") - 1]
                val rawChecks = scene.getJSONArray("checks")
                require(rawChecks.length() == 3)
                val checks = List(3) { k ->
                    val c = rawChecks.getJSONObject(k)
                    val state = when (c.getString("state")) {
                        "pass" -> true
                        "review" -> false
                        "unknown" -> null
                        else -> error("Unknown verdict")
                    }
                    StrideCheck(c.getString("title"), c.getString("detail"), state)
                }
                require(checks.map { it.title }.toSet() == summary.reviews.filter { it.phase == phase }.map { it.title }.toSet())
                val value = if (scene.isNull("score")) null else scene.getInt("score")
                if (value != null) require(checks.none { it.passed == null } &&
                    value == (checks.count { it.passed == true } * 100.0 / 3).roundToInt())
                StrideFrame(phase, scene.getInt("frame").also { require(it > 0) },
                    scene.getLong("ms").also { require(it >= 0) }, value, checks)
            }.associateBy { it.phase }
            require(frames.size == scenes.length())
            val value = if (row.isNull("score")) null else row.get("score").toString().toBigDecimal()
            if (value != null) {
                val ordered = Phase.entries.map { frames.getValue(it) }
                require(ordered.all { it.score != null } && ordered.zipWithNext().all { (a,b) -> a.frame < b.frame })
                val hits = ordered.sumOf { f -> f.checks.count { it.passed == true } }
                require(value.toDouble() == (hits * 1000.0 / 12).roundToInt() / 10.0)
            }
            Stride(id, side, value, frames)
        }
        require(rows.distinctBy { it.id }.size == detected)
        val ranked = rows.filter { it.score != null }
        require(ranked.size == summary.eligible)
        for (review in summary.reviews) {
            val count = ranked.count { stride ->
                stride.frames.getValue(review.phase).checks.any { it.title == review.title && it.passed == false }
            }
            require(count == review.count)
        }
        val best = ranked.minWith(compareByDescending<Stride> { it.score }.thenBy { it.frames.getValue(Phase.LANDING).ms })
        require(best.id == data.getString("best_id") && best.score!!.compareTo(score) == 0)
        StrideBook(rows, best)
    }.getOrNull()
}

internal fun SavedReport.strideScene(stride: Stride, phase: Phase): Scene {
    val frame = stride.frames[phase]
    val image = when {
        frame == null -> SceneImage.Missing
        result.illustratedExample -> SceneImage.Diagram
        result.strideBook?.best == stride -> images[phase] ?: SceneImage.Missing
        directory != null -> SceneImage.LocalFile(File(directory, stride.imageKey(phase) + ".jpg").absolutePath)
        else -> SceneImage.Missing
    }
    val rating = when (frame?.score) {
        null -> FormRating.UNKNOWN
        100 -> FormRating.GOOD
        else -> FormRating.IMPROVE
    }
    return Scene(phase, image, Evidence.Form(rating, "장면 점수", frame?.score?.let { "${it}점" } ?: "판정 보류",
        "", hasColorLegend = false))
}
