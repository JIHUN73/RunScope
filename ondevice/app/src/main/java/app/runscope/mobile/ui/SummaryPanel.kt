package app.runscope.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.runscope.mobile.R
import app.runscope.mobile.data.*
import kotlin.math.roundToInt

@Composable
internal fun SummaryPanel(summary: StrideSummary, showAverage: Boolean) {
    var open by rememberSaveable { mutableStateOf(false) }
    val repeated = summary.repeated
    val assets = LocalContext.current.assets
    val catalog = remember(assets) {
        assets.open("running_guides.json").bufferedReader().use { readGuides(it.readText()) }
    }
    Spacer(Modifier.height(10.dp))
    Column(Modifier.fillMaxWidth().lightPanel()) {
        Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { open = !open }.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("전체 보폭 분석", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (showAverage) {
                    Text("평균 ${summary.average.displayNumber()}점", color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleMedium)
                } else {
                    Text(if (open) "접기" else "상세 보기", style = MaterialTheme.typography.bodySmall, color = Muted)
                }
                Spacer(Modifier.width(8.dp))
                Box(Modifier.rotate(if (open) 180f else 0f)) { Glyph(R.drawable.ic_down, tint = Muted, size = 17.dp) }
            }
            Text(summary.headline ?: "판독한 ${summary.eligible}개 보폭에서 반복된 항목이 없어요.",
                Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
            if (showAverage) Text(if (open) "상세 분석 접기" else "상세 분석 보기",
                Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        if (open) {
            HorizontalDivider(color = Line)
            Column(Modifier.padding(16.dp)) {
                Text("${summary.eligible}개 보폭 중 ‘확인 필요’ 횟수",
                    style = MaterialTheme.typography.bodyMedium, color = Muted)
                summary.reviews.forEach { row ->
                    val ratio = row.count.toFloat() / summary.eligible
                    Column(Modifier.padding(top = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val label = if (row.title.startsWith(row.phase.label)) row.title
                                else "${row.phase.label} · ${row.title}"
                            Text(label, Modifier.weight(1f).padding(end = 8.dp),
                                style = MaterialTheme.typography.labelLarge)
                            Text("${row.count}회 · ${(ratio * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary)
                        }
                        LinearProgressIndicator(progress = { ratio }, modifier = Modifier.fillMaxWidth()
                            .padding(top = 6.dp).height(4.dp), trackColor = Mist)
                    }
                }
                repeated.distinctBy { it.phase }.forEach { row ->
                    val guide = catalog[row.phase] ?: return@forEach
                    HorizontalDivider(Modifier.padding(top = 20.dp, bottom = 12.dp), color = Line)
                    Text("${row.phase.label} 참고 영상", style = MaterialTheme.typography.titleMedium)
                    val checks = repeated.filter { it.phase == row.phase }.map { it.title }
                    GuideLinks(guide, checks)
                }
            }
        }
    }
}
