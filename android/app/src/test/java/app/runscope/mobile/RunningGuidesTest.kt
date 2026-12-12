package app.runscope.mobile

import app.runscope.mobile.data.*
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class RunningGuidesTest {
    private val template = File("src/main/assets/example_a.json").readText()
    private val catalog = readGuides(File("src/main/assets/running_guides.json").readText())

    private fun report(review: Map<Phase, Int> = emptyMap()): AnalysisResult {
        val base = parseResult(template)
        return base.copy(isDemo = false, measurements = base.measurements.map { row ->
            val count = review[row.phase] ?: 0
            val lines = catalog.getValue(row.phase).cues.keys.mapIndexed { i, name ->
                val state = if (i < count) "확인 필요" else "충족"
                "$state · $name (+1.0° · 비교 기준)"
            }
            row.copy(note = lines.joinToString("\n"),
                rating = if (count > 0) FormRating.IMPROVE else FormRating.GOOD)
        })
    }

    @Test fun startLabelUsesOnlyTheVideoTimestamp() {
        val clip = catalog.values.first().overview
        val base = clip.url.substringBefore("&t=")
        assertEquals("0:04부터", clip.copy(url = "$base&t=4s").startLabel)
        assertEquals("4:39부터", clip.copy(url = "$base&t=279s").startLabel)
        assertNull(clip.copy(url = base).startLabel)
    }

    @Test fun mapsEachVerdictAndKeepsOneCardPerPhase() {
        val data = report(Phase.entries.associateWith { 3 })
        val cards = data.feedback(catalog)
        assertEquals(4, cards.size)
        assertEquals(12, cards.sumOf { it.checks.size })
        assertEquals(4, cards.map { it.guide.overview.url }.toSet().size)
        assertTrue(cards.all { card -> card.checks.all { it.title in card.guide.cues && !it.passed } })
    }

    @Test fun everyCheckHasOneExampleBeforeOptionalExtrasAndOverview() {
        val links = mutableListOf<GuideVideo>()
        catalog.values.forEach { guide ->
            val names = guide.cues.keys.reversed()
            assertEquals(3, names.size)
            assertTrue(guide.videosFor(listOf("unknown")).isEmpty())
            names.forEach { name ->
                val videos = guide.videosFor(listOf(name, "unknown", name))
                assertEquals(guide.byCheck.getValue(name) + guide.overview, videos)
                assertEquals(VideoKind.OVERVIEW, videos.last().kind)
                assertEquals(1, videos.count { it.primary })
                assertTrue(videos.first().primary)
            }
            val all = guide.videosFor(names)
            assertEquals(names.map { guide.byCheck.getValue(it).first() }, all.take(3))
            assertEquals(all.size, all.distinctBy { it.url }.size)
            assertTrue(all.all { it.publisher.isNotBlank() && it.title.isNotBlank() && it.focus.isNotBlank() })
            links.addAll(all)
        }
        assertEquals(22, links.distinctBy { it.url.substringBefore("&") }.size)
        assertEquals(12, links.count { it.primary })
        assertEquals(1, links.count { it.kind == VideoKind.DRILL })
        assertEquals(4, links.count { it.kind == VideoKind.OVERVIEW })
    }

    @Test fun optionalVideosNeverReplaceAnAbsentExample() {
        val guide = catalog.getValue(Phase.LANDING)
        val names = guide.cues.keys.toList()
        val extra = guide.byCheck.values.flatten().first { !it.primary }
        val main = guide.byCheck.getValue(names.last()).first()
        val partial = guide.copy(byCheck = mapOf(names.first() to listOf(extra), names.last() to listOf(main, extra)))
        assertTrue(partial.videosFor(names.dropLast(1)).none { it.primary })
        assertEquals(listOf(main, extra, guide.overview), partial.videosFor(names))
        assertEquals(listOf(guide.overview), partial.videosFor(listOf(names[1])))
    }

    @Test fun onlyBundledYouTubeDestinationsAreAccepted() {
        val json = File("src/main/assets/running_guides.json").readText()
        val link = catalog.getValue(Phase.LANDING).byCheck.values.flatten().first().url
        assertThrows(IllegalArgumentException::class.java) { readGuides(json.replace(link, "https://example.org/watch")) }
    }

    @Test fun groupsInPriorityOrderAndOmitsPasses() {
        val reviews = mapOf(Phase.LANDING to 1, Phase.PROPULSION to 3, Phase.BRAKING to 1)
        val cards = report(reviews).feedback(catalog)
        assertEquals(listOf(Phase.PROPULSION, Phase.LANDING, Phase.BRAKING), cards.map { it.phase })
        assertEquals(listOf(3, 1, 1), cards.map { it.checks.size })
        assertEquals(12, report().totalPassed)
        assertTrue(report().feedback(catalog).isEmpty())
    }

    @Test fun neverCoachesDemoHeldUnknownOrUnstructuredResults() {
        val data = report(mapOf(Phase.RECOVERY to 1))
        assertTrue(data.copy(isDemo = true).feedback(catalog).isEmpty())
        assertTrue(data.copy(qualityGate = QualityGate("hold", "LOW_VISIBILITY")).feedback(catalog).isEmpty())
        assertTrue(data.copy(measurements = data.measurements.map { it.copy(rating = FormRating.UNKNOWN) })
            .feedback(catalog).isEmpty())
        assertTrue(data.copy(measurements = data.measurements.map { it.copy(note = "unrecognized") })
            .feedback(catalog).isEmpty())
    }

    @Test fun serverTargetsAreScopedAndCannotReplaceTheBundledLink() {
        val data = report(mapOf(Phase.BRAKING to 2))
        val rule = catalog.getValue(Phase.BRAKING)
        val name = rule.cues.keys.first()
        val tip = JSONObject().put("phase", "braking").put("title", rule.overview.title)
            .put("url", "https://example.org/other").put("checks", JSONArray().put(name))
        val parsed = parseResult(JSONObject(template).put("source","live")
            .put("recommendations", JSONArray().put(tip)).toString())
        val card = data.copy(recommendations = parsed.recommendations).feedback(catalog).single()
        assertEquals(rule.byCheck.getValue(name).first(), card.guide.videosFor(listOf(name)).first())
        assertEquals(name, card.checks.single().title)
    }

    @Test fun estimatesPersistWithFractionAndCompareWithoutRoundingErrors() {
        val raw = JSONObject(template).put("source","live").put("cadence_status", "estimated")
            .put("cadence_spm", 179.7).put("cadence_intervals", 33)
        val old = parseResult(raw.toString())
        val new = parseResult(raw.put("cadence_spm",160.8).toString())
        assertEquals(CadenceStatus.ESTIMATED, old.cadenceStatus)
        assertEquals(33, old.cadenceIntervals)
        assertEquals("-18.9 spm", new.cadenceDifference(old))
        assertEquals("+18.9 spm", old.cadenceDifference(new))
        assertEquals("0 spm", old.cadenceDifference(old))
    }

    @Test fun withheldAndLegacyCadencesAreNotTreatedAsZero() {
        val old = parseResult(template).copy(isDemo = false)
        val withheld = parseResult(JSONObject(template).put("source", "live")
            .put("cadence_spm", 170).put("cadence_status","unstable").put("cadence_intervals",0).toString())
        assertNull(old.cadenceStatus)
        assertNull(withheld.cadenceSpm)
        assertNull(withheld.cadenceIntervals)
        assertEquals(CadenceStatus.UNSTABLE, withheld.cadenceStatus)
        val new = old.copy(cadenceSpm = 170.toBigDecimal())
        assertNull(new.cadenceDifference(withheld))
        assertNull(old.cadenceDifference(new))
    }
}
