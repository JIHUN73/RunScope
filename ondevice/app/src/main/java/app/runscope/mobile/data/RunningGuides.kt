package app.runscope.mobile.data

import org.json.JSONObject
import java.math.BigDecimal
import java.util.Locale

internal enum class VideoKind(val label: String) {
    EXAMPLE("동작 예시"), DRILL("연습 예시"), SUPPLEMENT("보조 자료"), OVERVIEW("단계 설명")
}

internal data class GuideVideo(
    val title: String, val publisher: String, val url: String, val language: String,
    val kind: VideoKind, val focus: String,
) {
    val startLabel: String?
        get() {
            val seconds = url.substringAfter("&t=", "").removeSuffix("s").toIntOrNull() ?: return null
            return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}부터"
        }

    val primary get() = kind == VideoKind.EXAMPLE || kind == VideoKind.DRILL
}

internal data class Guide(
    val phase: Phase, val overview: GuideVideo, val cues: Map<String, String>,
    val byCheck: Map<String, List<GuideVideo>>,
) {
    fun videosFor(checks: List<String>): List<GuideVideo> {
        val selected = checks.distinct().filter { it in cues }
        if (selected.isEmpty()) return emptyList()
        val clips = selected.flatMap { byCheck[it].orEmpty() }
        // Preserve checklist order within each group. Different start times may show different movements.
        return (clips.filter { it.primary } + clips.filterNot { it.primary } + overview).distinctBy { it.url }
    }
}

internal data class Feedback(val guide: Guide, val checks: List<CheckItem>) {
    val phase get() = guide.phase
}

private val videoUrl = Regex("""https://www\.youtube\.com/watch\?v=[A-Za-z0-9_-]{11}(&t=\d+s)?""")

// Destinations are always resolved from the bundled catalog, including for saved reports.
private fun readVideo(entry: JSONObject): GuideVideo {
    val url = entry.getString("url")
    require(videoUrl.matches(url))
    return GuideVideo(entry.getString("title"), entry.getString("publisher"), url, entry.getString("language"),
        VideoKind.valueOf(entry.getString("kind").uppercase(Locale.ROOT)), entry.getString("focus"))
}

internal fun readGuides(json: String): Map<Phase, Guide> {
    val catalog = JSONObject(json)
    return Phase.entries.associateWith { phase ->
        val data = catalog.getJSONObject(phase.name.lowercase(Locale.ROOT))
        val cues = data.getJSONObject("cues")
        val messages = cues.keys().asSequence().associateWith { cues.getString(it) }
        val overview = readVideo(data.getJSONObject("overview"))
        require(overview.kind == VideoKind.OVERVIEW)
        val videos = data.getJSONObject("by_check")
        val byCheck = messages.keys.associateWith { name ->
            val entries = videos.getJSONArray(name)
            List(entries.length()) { index -> readVideo(entries.getJSONObject(index)) }
                .also { group ->
                    require(group.none { it.kind == VideoKind.OVERVIEW } && group.count { it.primary } <= 1)
                }
        }
        Guide(phase, overview, messages, byCheck)
    }
}

internal fun AnalysisResult.feedback(catalog: Map<Phase, Guide>): List<Feedback> {
    if (!usesChecklist || qualityGate.status != "pass") return emptyList()
    return measurements.mapNotNull { row ->
        if (row.rating != FormRating.IMPROVE) return@mapNotNull null
        val guide = catalog[row.phase] ?: return@mapNotNull null
        // Reports from v0.7 have verdicts but no per-phase recommendations.
        val assigned = recommendations.firstOrNull { it.phase == row.phase }
        val items = checklist(row.note).filter {
            !it.passed && it.title in guide.cues && (assigned == null || it.title in assigned.checks)
        }.distinctBy { it.title }
        if (items.isEmpty()) null else Feedback(guide, items)
    }.sortedByDescending { it.checks.size }.distinctBy { it.phase }
}

internal fun BigDecimal.displayNumber(): String = stripTrailingZeros().toPlainString()

internal fun AnalysisResult.cadenceDifference(older: AnalysisResult): String? {
    if (isDemo != older.isDemo || cadenceSpm == null || older.cadenceSpm == null) return null
    val change = cadenceSpm.subtract(older.cadenceSpm)
    return (if (change.signum() > 0) "+" else "") + change.displayNumber() + " spm"
}
