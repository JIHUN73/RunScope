package app.runscope.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.runscope.mobile.R
import app.runscope.mobile.data.*

private enum class ViewMode(val label: String) {
    COMPARE("최고·최저"), BROWSE("보폭별"), MINIMUM("단계별 최저")
}

@Composable
private fun availableTextWidth(): Float = with(LocalDensity.current) {
    LocalWindowInfo.current.containerSize.width.toDp().value.coerceAtMost(640f) / fontScale
}

@Composable
internal fun StrideScores(record: SavedReport, book: StrideBook, initialPhase: Int) {
    val summary = requireNotNull(record.result.strideSummary)
    var open by rememberSaveable { mutableStateOf(false) }
    val compact = availableTextWidth() < 290
    Column(Modifier.fillMaxWidth().clip(panelShape).background(Color(0xFF263F4D))
        .clickable(role = Role.Button, onClickLabel = "보폭 비교 및 탐색") { open = true }) {
        Row(Modifier.fillMaxWidth().padding(vertical = 17.dp), verticalAlignment = Alignment.CenterVertically) {
            val values = listOf("최고점" to book.best.score!!, "평균" to summary.average, "최저점" to book.lowest.score!!)
            values.forEachIndexed { i, (label, score) ->
                if (i != 0) Box(Modifier.width(1.dp).height(36.dp).background(Color.White.copy(alpha = .19f)))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, style = MaterialTheme.typography.labelLarge, color = Color(0xFFCCE0E4))
                    Text(score.displayNumber(), color = Color.White, style = MaterialTheme.typography.headlineMedium,
                        fontSize = if (LocalDensity.current.fontScale > 1.35f) 19.sp else 26.sp)
                }
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = Color.White.copy(alpha = .2f))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("보폭 비교 및 탐색", Modifier.weight(1f), color = Color.White, style = MaterialTheme.typography.labelLarge)
            if (record.result.illustratedExample && !compact) {
                Text("판독 ${summary.eligible}개", style = MaterialTheme.typography.bodySmall, color = Color(0xFFCCE0E4))
            }
            Spacer(Modifier.width(6.dp))
            Glyph(R.drawable.ic_chevron_right, tint = Color.White, size = 16.dp)
        }
    }
    if (open) StrideExplorer(record, book, initialPhase) { open = false }
}

@Composable
private fun Selector(labels: List<String>, active: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().background(Mist, RoundedCornerShape(13.dp)).padding(3.dp).selectableGroup(),
        verticalAlignment = Alignment.CenterVertically) {
        labels.forEachIndexed { i, label ->
            val selected = i == active
            val weight = if (labels.size == 3) listOf(1f, .83f, 1.22f)[i] else 1f
            Box(Modifier.weight(weight).clip(RoundedCornerShape(10.dp))
                .background(if (selected) Color.White else Color.Transparent)
                .selectable(selected, role = Role.Tab) { onChange(i) }
                .heightIn(min = 44.dp).padding(vertical = 7.dp), contentAlignment = Alignment.Center) {
                Text(label, color = if (selected) MaterialTheme.colorScheme.primary else Muted,
                    style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
            }
        }
    }
}

@Composable
private fun StrideExplorer(record: SavedReport, book: StrideBook, initialPhase: Int, onClose: () -> Unit) {
    var mode by rememberSaveable { mutableStateOf(ViewMode.COMPARE) }
    var index by rememberSaveable { mutableIntStateOf(book.rows.indexOf(book.best)) }
    var stage by rememberSaveable { mutableIntStateOf(initialPhase) }
    var zoomId by rememberSaveable { mutableStateOf<String?>(null) }
    val phase = Phase.entries[stage]
    val summary = requireNotNull(record.result.strideSummary)
    val resources = LocalContext.current.assets
    val guides = remember(resources) {
        resources.open("running_guides.json").bufferedReader().use { readGuides(it.readText()) }
    }
    val selected = when (mode) {
        ViewMode.COMPARE -> if (book.sameScore) listOf(book.best) else listOf(book.best, book.lowest)
        ViewMode.BROWSE -> listOf(book.rows[index])
        ViewMode.MINIMUM -> listOf(book.minima.getValue(phase))
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.safeDrawingPadding().fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(start = 20.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(if (record.result.illustratedExample) "보폭 탐색 · 예시" else "보폭 탐색",
                        Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    IconButton(onClick = onClose) { Glyph(R.drawable.ic_close, "보폭 탐색 닫기") }
                }
                Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 16.dp)) {
                    Selector(ViewMode.entries.map { it.label }, mode.ordinal) { mode = ViewMode.entries[it] }
                    Spacer(Modifier.height(8.dp))
                    Selector(Phase.entries.map { it.label }, stage) { stage = it }
                }
                key(mode, stage, index) {
                    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().weight(1f)
                        .verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        when (mode) {
                            ViewMode.BROWSE -> BrowseControls(book, index) { index = it }
                            ViewMode.MINIMUM -> Hint("단계마다 최저점이 나온 보폭이 다를 수 있어요.")
                            ViewMode.COMPARE -> if (book.sameScore) Hint(if (summary.eligible == 1)
                                "판독 가능한 보폭이 한 개예요." else "판독한 보폭의 총점이 모두 같아 첫 보폭을 보여줘요.")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            selected.forEachIndexed { i, stride ->
                                val title = when {
                                    selected.size == 2 -> if (i == 0) "최고 보폭" else "최저 보폭"
                                    mode == ViewMode.MINIMUM -> "${phase.label} 최저"
                                    else -> "보폭 점수"
                                }
                                StridePicture(Modifier.weight(1f), record, stride, phase, title, selected.size == 2,
                                    mode == ViewMode.MINIMUM) { zoomId = stride.id }
                            }
                        }
                        if (selected.size == 2 && selected.first().side != selected.last().side) {
                            Hint("두 보폭의 발이 달라요. 같은 발의 변화로 해석하기 어려워요.")
                        }
                        PhaseCaution(phase)
                        SceneChecks(selected, phase, summary, guides.getValue(phase))
                        Hint("점수는 체크 항목 충족률이에요. 한 장면만으로 자세나 부상 위험을 판단할 수 없어요.")
                    }
                }
            }
        }
    }
    val enlarged = book.rows.find { it.id == zoomId }
    if (enlarged != null) {
        val scenes = Phase.entries.map { record.strideScene(enlarged, it) }
        val report = SampleReport(enlarged.id, enlarged.label, "", scenes = scenes)
        ExpandedScene(report, scenes[stage], {
            stage = it
            if (mode == ViewMode.MINIMUM) zoomId = book.minima.getValue(Phase.entries[it]).id
        }) { zoomId = null }
    }
}

@Composable
private fun BrowseControls(book: StrideBook, index: Int, select: (Int) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        TextButton({ select(index - 1) }, enabled = index > 0) { Text("이전") }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            TextButton({ menu = true }) {
                Text("${index + 1} / ${book.rows.size}", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(6.dp))
                Glyph(R.drawable.ic_down, "보폭 선택", MaterialTheme.colorScheme.primary, 16.dp)
            }
            DropdownMenu(menu, { menu = false }, modifier = Modifier.heightIn(max = 340.dp)) {
                book.rows.forEachIndexed { i, s ->
                    DropdownMenuItem(text = {
                        Text(s.label + "   " + (s.score?.let { "${it.displayNumber()}점" } ?: "보류"),
                            color = if (index == i) MaterialTheme.colorScheme.primary else Ink)
                    }, onClick = { menu = false; select(i) })
                }
            }
        }
        TextButton({ select(index + 1) }, enabled = index < book.rows.lastIndex) { Text("다음") }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = Muted, style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun PhaseCaution(phase: Phase) {
    when (phase) {
        Phase.LANDING -> Hint("착지 직전 뒤꿈치가 이미 멈췄다면 높이 변화가 작게 나올 수 있어요.")
        Phase.RECOVERY -> Hint("회복 점수는 발이 지면에서 떨어지는 시점의 추정 오차에 영향을 받아요.")
        else -> Unit
    }
}

@Composable
private fun StridePicture(modifier: Modifier, record: SavedReport, stride: Stride, phase: Phase,
                          title: String, paired: Boolean, minimum: Boolean, onZoom: () -> Unit) {
    val frame = stride.frames[phase]
    val scene = record.strideScene(stride, phase)
    val compact = paired && availableTextWidth() < 325
    val gap = if (compact) "\n" else "  "
    Column(modifier.lightPanel().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(if (minimum) title else title + gap + (stride.score?.let { "${it.displayNumber()}점" } ?: "보류"),
            style = MaterialTheme.typography.labelLarge, color = Ink)
        Hint(stride.label)
        Box(Modifier.fillMaxWidth().heightIn(max = 274.dp).aspectRatio(if (paired) .82f else 1.4f)
            .clip(RoundedCornerShape(11.dp)).background(Night)
            .clickable(enabled = frame != null, role = Role.Button, onClickLabel = "${stride.label} ${phase.label} 확대", onClick = onZoom)) {
            if (frame == null) Text("장면 없음", Modifier.align(Alignment.Center), color = Color.White)
            else {
                ScenePicture(scene, Modifier.fillMaxSize())
                Box(Modifier.align(Alignment.TopEnd).background(Night.copy(alpha = .75f), RoundedCornerShape(9.dp)).padding(6.dp)) {
                    Glyph(R.drawable.ic_expand, tint = Color.White, size = 16.dp)
                }
            }
        }
        Text(phase.label + gap + (frame?.score?.let { "${it}점" } ?: "판정 보류"),
            style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        if (frame != null) Hint("F${frame.frame}" + (if (compact) "\n" else " · ") + formatSeconds(frame.ms))
    }
}

@Composable
private fun SceneChecks(strides: List<Stride>, phase: Phase, summary: StrideSummary, guide: Guide) {
    val frames = strides.mapNotNull { it.frames[phase] }
    if (frames.isEmpty()) return
    val checks = frames.first().checks.map { it.title }
    val review = checks.filter { title -> frames.any { f -> f.checks.any { it.title == title && it.passed == false } } }
    Column(Modifier.fillMaxWidth().lightPanel().padding(horizontal = 14.dp)) {
        checks.forEachIndexed { i, title ->
            if (i > 0) HorizontalDivider(color = Line)
            Column(Modifier.padding(vertical = 13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, color = Ink, style = MaterialTheme.typography.labelLarge)
                val values = frames.map { frame -> frame.checks.first { it.title == title } }
                val rule = values.firstNotNullOfOrNull { it.detail.substringAfter(" · ", "").ifBlank { null } }
                if (rule != null) Hint(rule)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    values.forEachIndexed { column, c ->
                        val color = when (c.passed) { true -> Color(0xFF30634F); false -> Color(0xFF934C2B); null -> Muted }
                        val status = when (c.passed) { true -> "충족"; false -> "확인 필요"; null -> "판정 보류" }
                        Column(Modifier.weight(1f)) {
                            if (frames.size > 1) Hint(strides[column].id)
                            if (c.passed == null) Hint(c.detail)
                            Text(if (c.passed == null) status else c.detail.substringBefore(" · ") + "  " + status,
                                style = MaterialTheme.typography.labelLarge, color = color)
                        }
                    }
                }
                if (title in review) {
                    val count = summary.reviews.first { it.phase == phase && it.title == title }.count
                    Hint("전체 판독 ${summary.eligible}개 중 ${count}회 확인 필요")
                    guide.cues[title]?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Ink) }
                }
            }
        }
        if (review.isNotEmpty()) {
            HorizontalDivider(color = Line)
            GuideLinks(guide, review)
        }
    }
}
