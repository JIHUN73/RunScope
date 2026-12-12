package app.runscope.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.runscope.mobile.R
import app.runscope.mobile.data.*

@Composable
internal fun rememberFeedback(result: AnalysisResult?): List<Feedback> {
    if (result == null || !result.usesChecklist) return emptyList()
    val assets = LocalContext.current.assets
    val catalog = remember(assets) {
        assets.open("running_guides.json").bufferedReader().use { readGuides(it.readText()) }
    }
    return remember(result, catalog) { result.feedback(catalog) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReportInsights(result: AnalysisResult, feedback: List<Feedback>, onPhase: (Phase) -> Unit) {
    val hasCadence = result.cadenceSpm != null || result.cadenceStatus != null
    if (!hasCadence && feedback.isEmpty()) {
        result.strideSummary?.let { SummaryPanel(it, showAverage = result.strideBook == null) }
        return
    }
    var showAll by rememberSaveable { mutableStateOf(false) }
    Spacer(Modifier.height(10.dp))
    Column(Modifier.fillMaxWidth().lightPanel()) {
        if (hasCadence) CadencePanel(result)
        if (hasCadence && feedback.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Line)
        }
        if (feedback.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { showAll = true }
                .heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text("맞춤 피드백", Modifier.weight(1.22f), style = MaterialTheme.typography.titleMedium)
                Text(feedback.joinToString(" · ") { it.phase.label }, Modifier.weight(1.23f), textAlign = TextAlign.End,
                    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.width(8.dp))
                Glyph(R.drawable.ic_chevron_right, tint = Muted, size = 17.dp)
            }
        }
    }
    result.strideSummary?.let { SummaryPanel(it, showAverage = result.strideBook == null) }
    if (showAll && feedback.isNotEmpty()) {
        ModalBottomSheet(onDismissRequest = { showAll = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 22.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("맞춤 피드백", Modifier.weight(1f), style = MaterialTheme.typography.headlineMedium)
                    IconButton(onClick = { showAll = false }) { Glyph(R.drawable.ic_close, "피드백 닫기") }
                }
                feedback.forEach { card ->
                    Spacer(Modifier.height(14.dp))
                    Column(Modifier.fillMaxWidth().lightPanel().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val heading = card.checks.singleOrNull()?.feedbackHeading() ?: card.phase.label
                            Text(heading, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            TextButton(onClick = { showAll = false; onPhase(card.phase) }) {
                                Text("장면 보기")
                                Glyph(R.drawable.ic_chevron_right, tint = LocalContentColor.current, size = 16.dp)
                            }
                        }
                        card.checks.forEach { item ->
                            if (card.checks.size > 1) {
                                Text(item.title, style = MaterialTheme.typography.titleMedium)
                            }
                            Text("측정 ${item.measured}  /  ${item.rule}", Modifier.padding(top = 3.dp),
                                style = MaterialTheme.typography.bodySmall, color = Muted)
                            Text(card.guide.cues.getValue(item.title), Modifier.padding(top = 6.dp, bottom = 12.dp),
                                style = MaterialTheme.typography.bodyMedium, color = Ink)
                        }
                        HorizontalDivider(color = Line)
                        GuideLinks(card.guide, card.checks.map { it.title })
                    }
                }
                Text("동작을 억지로 바꾸지 마세요.",
                    Modifier.padding(top = 14.dp), color = Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

// The full checklist name remains the key for saved results and video selection.
private fun CheckItem.feedbackHeading(): String = when (title) {
    "정강이가 수직에 가까움" -> "착지 때 정강이 기울기"
    "착지 순간 무릎이 골반 앞에 위치" -> "착지 때 무릎 위치"
    "직전 프레임보다 뒤꿈치가 낮아짐" -> "착지 때 뒤꿈치 높이"
    "착지보다 골반이 낮아짐" -> "제동 중 골반 높이"
    "착지보다 무릎이 발목 앞으로 이동" -> "제동 중 무릎 이동"
    "발목이 골반 뒤에 위치" -> "추진 중 발목 위치"
    "제동 장면보다 무릎이 펴짐" -> "추진 중 무릎 펴기"
    "뒤꿈치가 발끝보다 높이 위치" -> "추진 중 뒤꿈치 높이"
    "회복 시작보다 발목이 앞으로 이동" -> "회복 중 발목 이동"
    "회복 시작보다 무릎이 앞으로 이동" -> "회복 중 무릎 이동"
    "회복 시작보다 뒤꿈치가 올라감" -> "회복 중 뒤꿈치 높이"
    else -> title
}

@Composable
private fun CadencePanel(result: AnalysisResult) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val value = result.cadenceSpm
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { expanded = !expanded }.padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("케이던스", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(value?.let { "${it.displayNumber()} spm" } ?: "측정 보류",
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.rotate(if (expanded) 180f else 0f)) { Glyph(R.drawable.ic_down, tint = Muted, size = 17.dp) }
        }
        val note = when {
            value != null -> "분당 걸음 수 추정치"
            result.cadenceStatus == CadenceStatus.UNSTABLE -> "착지 간격이 일정하지 않아 수치를 표시하지 않았어요."
            else -> "양발의 착지 간격을 충분히 확인하지 못했어요."
        }
        Text(note, Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodySmall, color = Muted)
        if (expanded) {
            val intervals = result.cadenceIntervals?.let { "착지 간격 ${it}개" } ?: "착지 간격"
            Text(if (value == null) "양발이 계속 보이도록 옆에서 일정한 속도로 10~15초간 촬영해 보세요."
                else "같은 발이 다시 닿을 때까지 두 걸음으로 세요. ${intervals}의 평균으로 분당 걸음 수를 추정해요. 대표 보폭 점수에는 반영되지 않아요.",
                Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyMedium, color = Ink)
        }
    }
}

@Composable
internal fun GuideLinks(guide: Guide, checks: List<String>) {
    val videos = remember(guide, checks) { guide.videosFor(checks) }
    if (videos.isEmpty()) return
    var expanded by rememberSaveable(guide.phase, checks) { mutableStateOf(false) }
    val visible = if (expanded) videos else videos.filter { it.primary }
    visible.forEach { video -> key(video.url) { VideoLink(video) } }
    TextButton(onClick = { expanded = !expanded }) {
        Text(if (expanded) "관련 영상 접기" else "관련 영상 더보기")
        Box(Modifier.rotate(if (expanded) 180f else 0f)) {
            Glyph(R.drawable.ic_down, tint = LocalContentColor.current, size = 16.dp)
        }
    }
}

@Composable
private fun VideoLink(guide: GuideVideo) {
    val handler = LocalUriHandler.current
    var confirm by rememberSaveable(guide.url) { mutableStateOf(false) }
    var failed by remember(guide.url) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { confirm = true }.padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(36.dp).background(Mist, CircleShape), contentAlignment = Alignment.Center) {
            Glyph(R.drawable.ic_play, tint = MaterialTheme.colorScheme.primary, size = 18.dp)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(guide.title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            val descriptor = when (guide.kind) {
                VideoKind.EXAMPLE -> guide.language
                VideoKind.DRILL -> "연습"
                VideoKind.SUPPLEMENT -> if (guide.language == "영어") "영어 보조 영상" else "보조 영상"
                VideoKind.OVERVIEW -> "${guide.language} 단계 설명"
            }
            Text(listOfNotNull(guide.publisher, descriptor, guide.startLabel).joinToString(" · "), Modifier.padding(top = 3.dp),
                style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Glyph(R.drawable.ic_chevron_right, tint = Muted, size = 16.dp)
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, containerColor = Color.White,
        title = { Text("YouTube에서 열까요?") },
        text = { Text("${guide.title}\n${guide.publisher} · ${guide.kind.label} · ${guide.language}\n\n${guide.focus}\n\n외부 앱이나 브라우저에서 열려요. 촬영 영상과 분석 결과는 링크에 포함되지 않아요.") },
        confirmButton = {
            TextButton(onClick = {
                confirm = false
                failed = runCatching { handler.openUri(guide.url) }.isFailure
            }) { Text("영상 열기") }
        },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("취소") } })
    if (failed) Text("영상을 열 수 없어요. 브라우저나 YouTube 앱을 확인해 주세요.",
        color = Muted, style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun CompareCadence(older: AnalysisResult, newer: AnalysisResult) {
    if (listOf(older, newer).all { it.cadenceStatus == null && it.cadenceSpm == null }) return
    val change = newer.cadenceDifference(older)
    Column(Modifier.fillMaxWidth().lightPanel().padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("케이던스", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            if (change != null) Text(change, color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.titleMedium)
        }
        fun value(result: AnalysisResult) = result.cadenceSpm?.let { "${it.displayNumber()} spm" }
            ?: if (result.cadenceStatus == null) "기록 없음" else "측정 보류"
        Text("${value(older)}  →  ${value(newer)}", Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodyLarge)
        Text(if (change == null) "두 기록에 모두 측정값이 있을 때 차이를 표시해요." else "분석 구간의 분당 걸음 수 변화예요.",
            Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = Muted)
    }
    Spacer(Modifier.height(12.dp))
}
