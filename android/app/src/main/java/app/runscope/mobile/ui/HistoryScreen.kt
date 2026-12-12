package app.runscope.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.runscope.mobile.RunViewModel
import app.runscope.mobile.data.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import app.runscope.mobile.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HistoryScreen(
    model: RunViewModel,
    onPrepare: () -> Unit,
    onOpen: (Long) -> Unit,
    onCompare: (Long, Long) -> Unit,
) {
    val reports = model.records.orEmpty()
    var editId by rememberSaveable { mutableStateOf<Long?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var order by rememberSaveable { mutableStateOf(RecordOrder.RECENT) }
    var period by rememberSaveable { mutableStateOf(RecordPeriod.ALL) }
    val visible = remember(reports, query, order, period) { filterRecords(reports, query, period, order) }
    reports.find { it.id == editId }?.let { RecordEditor(model, it) { editId = null } }
    var comparing by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(listOf<Long>()) }
    var deleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    BackHandler(enabled = comparing) { comparing = false; selected = emptyList() }
    LaunchedEffect(visible) {
        selected = selected.filter { id -> visible.any { it.id == id } }
        if (reports.size < 2) comparing = false
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(Modifier.widthIn(max = 640.dp).fillMaxWidth(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp,
                bottom = if (comparing) 88.dp else 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val pending = model.pending
            if (pending.images > 0 || pending.jobs.isNotEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().lightPanel().padding(14.dp)) {
                        if (pending.images > 0) Text("기기에 남은 이미지 폴더 ${pending.images}건을 정리해야 해요.")
                        if (pending.jobs.isNotEmpty()) {
                            Text("서버 삭제 대기 ${pending.jobs.size}건")
                            Text(when {
                                model.isDemo -> "실제 서버에 연결하면 삭제를 다시 요청해요."
                                model.syncing -> "서버에서 삭제 여부를 확인하고 있어요."
                                else -> "서버에 분석 자료가 남아 있을 수 있어요. 연결을 확인해 주세요."
                            }, style = MaterialTheme.typography.bodySmall, color = Muted)
                        }
                        if (pending.images > 0 || !model.isDemo) {
                            TextButton(onClick = model::retryDeletes, enabled = !model.syncing) { Text("삭제 다시 시도") }
                        }
                    }
                }
            }
            if (model.corruptedCount > 0) {
                item { Text("읽을 수 없는 이전 기록 ${model.corruptedCount}건을 제외했어요.",
                    color = Muted, style = MaterialTheme.typography.bodySmall) }
            }
            if (model.storageError != null) {
                item {
                    Text(model.storageError.orEmpty())
                    TextButton(onClick = model::reload) { Text("다시 불러오기") }
                }
            } else if (model.records == null) {
                item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            } else if (reports.isEmpty()) {
                item {
                    SectionTitle("아직 분석 기록이 없어요")
                    Text(if (model.isDemo) "모의 분석을 완료하면 이 기기에 예시 결과가 저장돼요." else "분석한 결과가 이 기기에 저장돼요.",
                        Modifier.padding(vertical = 12.dp), color = Muted)
                    ActionButton("영상 준비하기", onPrepare)
                }
            }
            if (reports.isNotEmpty()) {
                item {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Box(Modifier.align(Alignment.CenterVertically)) { SectionTitle("저장한 기록 ${reports.size}건") }
                        TextButton(onClick = {
                            comparing = !comparing
                            selected = emptyList()
                        }, enabled = visible.size >= 2 || comparing) {
                            Text(if (comparing) "비교 취소" else "기록 비교")
                        }
                    }
                    if (!comparing) {
                        OutlinedTextField(query, { query = it.take(100) }, modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text("이름, 메모, 날짜 검색") }, singleLine = true,
                            shape = panelShape, trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                                Glyph(R.drawable.ic_close, "검색어 지우기")
                            } })
                        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            ChoiceMenu(period, RecordPeriod.entries, { it.label }) { period = it }
                            ChoiceMenu(order, RecordOrder.entries, { it.label }) { order = it }
                        }
                    }
                    if (visible.isEmpty()) {
                        Text("조건에 맞는 기록이 없어요.", color = Muted)
                        TextButton(onClick = { query = ""; period = RecordPeriod.ALL }) { Text("검색 조건 초기화") }
                    }
                    if (comparing) {
                        Text("비슷한 속도와 촬영 조건의 기록 두 건을 선택하세요.",
                            color = Muted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            items(visible, key = { it.id }) { report ->
                val checked = report.id in selected
                val first = reports.find { it.id == selected.firstOrNull() }
                val enabled = !comparing || checked || (selected.size < 2 &&
                    (first == null || first.result.isDemo == report.result.isDemo))
                Column(Modifier.fillMaxWidth().lightPanel().clickable(enabled = enabled) {
                    if (!comparing) onOpen(report.id)
                    else if (checked) selected = selected - report.id
                    else if (selected.size < 2) selected = selected + report.id
                }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (comparing) {
                            Checkbox(checked, onCheckedChange = null, enabled = enabled)
                            Spacer(Modifier.width(12.dp))
                        }
                        Text(report.name, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium)
                        report.result.score?.let { Text((if (report.result.isDemo) "" else "대표 ") + "${it.displayNumber()}점", color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleMedium) }
                    }
                    Text(report.timestamp, color = Muted, style = MaterialTheme.typography.bodySmall)
                    Text(report.asReport().subtitle, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
                    listOfNotNull(report.result.strideSummary?.let { "평균 ${it.average.displayNumber()}점" },
                        report.result.cadenceSpm?.let { "${it.displayNumber()} spm" }).takeIf { it.isNotEmpty() }?.let {
                        Text(it.joinToString("  ·  "), Modifier.padding(top = 3.dp), color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelLarge)
                    }
                    if (report.memo.isNotBlank()) Text(report.memo, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        color = Muted, style = MaterialTheme.typography.bodyMedium)
                    if (!comparing) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { editId = report.id }) { Text("편집") }
                        TextButton(onClick = { deleteId = report.id }) { Text("삭제", color = Muted) }
                        Spacer(Modifier.weight(1f))
                        Glyph(R.drawable.ic_chevron_right, "리포트 열기", Muted, 18.dp)
                    }
                }
            }
        }
        if (comparing && selected.size == 2) {
            Button(onClick = { onCompare(selected.min(), selected.max()) },
                modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp).heightIn(min = 48.dp)) {
                Text("선택한 두 기록 비교")
            }
        }
    }
    reports.find { it.id == deleteId }?.let { report ->
        AlertDialog(onDismissRequest = { deleteId = null },
            title = { Text("저장한 기록을 삭제할까요?") },
            text = {
                val remote = if (report.result.isDemo) "" else
                    "\n이 기기에 저장된 장면과 측정값도 삭제돼요."
                Text("${report.name}\n${report.timestamp}\n\n갤러리 원본 영상은 유지돼요.$remote")
            },
            confirmButton = {
                TextButton(onClick = {
                    deleteId = null
                    model.delete(report.id)
                }) { Text("기록 삭제") }
            },
            dismissButton = { TextButton(onClick = { deleteId = null }) { Text("취소") } })
    }
}

@Composable
internal fun RecordInfo(record: SavedReport) {
    Text(record.name, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
    Text(record.timestamp, color = Muted, style = MaterialTheme.typography.bodySmall)
    if (record.memo.isNotBlank()) {
        Text(record.memo, Modifier.padding(top = 6.dp), color = Ink, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun CompareScreen(older: SavedReport, newer: SavedReport) {
    Page {
        SectionTitle(if (older.result.isDemo) "모의 분석 결과 비교" else "분석 결과 비교")
        Text(if (older.result.isDemo) "두 예시의 측정값을 저장 순서대로 비교해요." else "두 기록을 저장 순서대로 비교해요.",
            Modifier.padding(vertical = 12.dp), color = Muted, style = MaterialTheme.typography.bodyMedium)
        listOf(older, newer).forEachIndexed { index, record ->
            Column(Modifier.fillMaxWidth().lightPanel().padding(14.dp)) {
                val order = if (index == 0) "이전" else "이후"
                Text("$order · ${record.result.label}", style = MaterialTheme.typography.titleMedium)
                RecordInfo(record)
            }
            Spacer(Modifier.height(12.dp))
        }
        if (!older.result.isDemo && older.result.score != null && newer.result.score != null) {
            val delta = newer.result.score.subtract(older.result.score).stripTrailingZeros()
            Text("대표 보폭 점수", style = MaterialTheme.typography.titleMedium)
            Text("${older.result.score} → ${newer.result.score}점  (${if (delta.signum() > 0) "+" else ""}${delta.toPlainString()}점)",
                style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            val sides = listOf(older, newer).map { it.result.label.substringBefore(" ") }
            if (sides.toSet() == setOf("왼발", "오른발")) {
                Text("대표 보폭의 발이 서로 달라요. 같은 발의 변화로 해석하기 어려워요.",
                    color = Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
            }
            if (older.speedLabel == null || older.speedLabel != newer.speedLabel) Text("두 기록의 트레드밀 속도가 다르거나 확인되지 않아요.", color = Muted)
            Spacer(Modifier.height(12.dp))
        }
        val firstSummary = older.result.strideSummary
        val secondSummary = newer.result.strideSummary
        if (firstSummary != null && secondSummary != null) {
            Text("전체 보폭 평균", style = MaterialTheme.typography.titleMedium)
            Text("${firstSummary.average.displayNumber()}점 (${firstSummary.eligible}개)  →  ${secondSummary.average.displayNumber()}점 (${secondSummary.eligible}개)",
                Modifier.padding(top = 4.dp, bottom = 12.dp), style = MaterialTheme.typography.bodyLarge)
        }
        CompareCadence(older.result, newer.result)
        if (!older.result.isDemo) ComparePictures(older, newer)
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
            listOf("단계", "이전", "이후", "차이").forEach {
                Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = Muted)
            }
        }
        older.result.measurements.zip(newer.result.measurements).forEach { (first, second) ->
            HorizontalDivider(color = Line)
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                listOf(first.phase.label, first.display, second.display, second.differenceFrom(first)).forEach {
                    Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        if (!older.result.isDemo) {
            Spacer(Modifier.height(12.dp))
            Text("단계별 충족률", style = MaterialTheme.typography.titleMedium)
            Text("위 · 이전 기록      아래 · 이후 기록", color = Muted, style = MaterialTheme.typography.bodySmall)
            older.result.measurements.zip(newer.result.measurements).forEach { (a,b) ->
                if (a.unit == "%" && b.unit == "%" && a.metric == b.metric) {
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(a.phase.label, Modifier.width(56.dp), style = MaterialTheme.typography.labelLarge)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            for ((row, color) in listOf(a to Color(0xFF91A9B2), b to MaterialTheme.colorScheme.primary)) {
                                Box(Modifier.fillMaxWidth().height(7.dp).background(Mist, panelShape)) {
                                    Box(Modifier.fillMaxWidth(row.number.toFloat()/100f).fillMaxHeight().background(color, panelShape))
                                }
                            }
                        }
                    }
                }
            }
        }
        Text("%p는 두 비율의 차이예요. 측정 항목이나 단위가 다르면 차이를 표시하지 않아요.",
            color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}


@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComparePictures(older: SavedReport, newer: SavedReport) {
    val reports = remember(older, newer) { listOf(older.asReport(), newer.asReport()) }
    var stage by rememberSaveable { mutableIntStateOf(0) }
    var enlarged by rememberSaveable { mutableIntStateOf(-1) }
    Column(Modifier.fillMaxWidth().lightPanel().padding(12.dp)) {
        Text("장면 비교", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Phase.entries.forEachIndexed { index, phase ->
                FilterChip(selected = stage == index, onClick = { stage = index }, label = { Text(phase.label) })
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            reports.forEachIndexed { index, report ->
                val scene = report.scenes[stage]
                val time = if (index == 0) "이전" else "이후"
                val side = report.title.substringBefore(" ").takeIf { it in listOf("왼발", "오른발") }
                Column(Modifier.weight(1f)) {
                    Text(listOfNotNull(time, side).joinToString(" · "), Modifier.fillMaxWidth().padding(bottom = 6.dp),
                        style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
                    Box(Modifier.fillMaxWidth().aspectRatio(0.65f).clip(panelShape).background(Night)
                        .clickable(enabled = scene.image !is SceneImage.Missing, role = Role.Button,
                            onClickLabel = "$time ${scene.phase.label} 확대") { enlarged = index }) {
                        ScenePicture(scene, Modifier.fillMaxSize())
                        if (scene.image !is SceneImage.Missing) {
                            Box(Modifier.align(Alignment.TopEnd).padding(6.dp).background(Night.copy(alpha = .75f), panelShape).padding(5.dp)) {
                                Glyph(R.drawable.ic_expand, tint = Color.White, size = 15.dp)
                            }
                        }
                    }
                }
            }
        }
        Text("양쪽에 같은 단계를 표시해요. 장면을 누르면 확대돼요.",
            Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodySmall, color = Muted)
    }
    if (enlarged in reports.indices) {
        val prefix = if (enlarged == 0) "이전" else "이후"
        val chosen = reports[enlarged]
        ExpandedScene(chosen.copy(title = "$prefix · ${chosen.title}"), chosen.scenes[stage],
            onSelect = { stage = it }, onClose = { enlarged = -1 })
    }
    Spacer(Modifier.height(12.dp))
}
