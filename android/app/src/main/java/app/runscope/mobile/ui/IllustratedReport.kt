package app.runscope.mobile.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import app.runscope.mobile.data.*

@Composable
internal fun rememberIllustration(): Pair<SampleReport, SavedReport> {
    val assets = LocalContext.current.assets
    return remember(assets) {
        val data = assets.open("illustrated_report.json").bufferedReader().use { parseResult(it.readText()) }
        check(data.isDemo && data.strideSummary != null)
        val record = SavedReport(0, 0, "", "", data.copy(illustratedExample = true, strideBook = illustratedBook(data)))
        val report = SampleReport("illustration", "러닝 리포트 예시",
            "가상 데이터로 만든 예시예요. 내 기록에 저장되지 않아요.",
            scenes = data.measurements.map {
                Scene(it.phase, SceneImage.Diagram, Evidence.Form(it.rating, it.metric, it.display, it.note))
            })
        report to record
    }
}
