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
import app.runscope.mobile.data.SavedReport

@Composable
internal fun HistoryScreen(
    model: RunViewModel,
    onPrepare: () -> Unit,
    onOpen: (Long) -> Unit,
    onCompare: (Long, Long) -> Unit,
) {
    val reports = model.records.orEmpty()
    var comparing by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf(listOf<Long>()) }
    var deleteId by rememberSaveable { mutableStateOf<Long?>(null) }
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
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        SectionTitle("저장한 기록 ${reports.size}건")
                        TextButton(onClick = {
                            comparing = !comparing
                            selected = emptyList()
                        }, enabled = reports.size >= 2 || comparing) {
                            Text(if (comparing) "비교 취소" else "기록 비교")
                        }
                    }
                    if (comparing) {
                        Text("같은 조건의 기록 두 건을 선택하세요. 모의 결과와 실제 결과는 따로 비교해요.",
                            color = Muted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            items(reports, key = { it.id }) { report ->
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
                        Text(report.result.title, Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium)
                        if (!comparing) TextButton(onClick = { deleteId = report.id }) { Text("삭제") }
                    }
                    RecordInfo(report)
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
                    "\n서버의 분석 자료도 삭제를 요청해요. 연결이 끊겨도 기기에서는 먼저 삭제돼요."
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
        Text("%p는 두 비율의 차이예요. 측정 항목이나 단위가 다르면 차이를 표시하지 않아요.",
            color = Muted, style = MaterialTheme.typography.bodySmall)
    }
}
