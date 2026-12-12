package app.runscope.mobile.ui

import android.os.SystemClock
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import app.runscope.mobile.RunState
import app.runscope.mobile.RunViewModel
import app.runscope.mobile.data.Scenario
import app.runscope.mobile.data.PcClient
import app.runscope.mobile.data.parseSpeed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import app.runscope.mobile.data.DemoControls
import app.runscope.mobile.data.Step
import app.runscope.mobile.data.Recovery
import app.runscope.mobile.data.validateVideo
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.runscope.mobile.R

@Composable
internal fun PrepareScreen(model: RunViewModel, onGuide: () -> Unit, onExample: () -> Unit, onReport: (Long) -> Unit) {
    val demo = if (model.isDemo) model.client as? DemoControls else null
    val scenario = demo?.scenario?.collectAsState()?.value
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { uri ->
        if (uri != null) {
            demo?.scenario?.value = Scenario.A
            model.select(uri)
        }
    }
    fun pick() = picker.launch(PickVisualMediaRequest(PickVisualMedia.VideoOnly))
    val video = model.video
    val state = model.state
    val analysis = if (model.isDemo) "모의 분석" else "분석"
    key(state::class, video?.uri) {
        Page {
            when (state) {
                RunState.Restoring -> {
                    SectionTitle("분석 기록 확인 중")
                    if (model.storageError == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 20.dp))
                    else {
                        Text(model.storageError.orEmpty())
                        TextButton(onClick = model::reload) { Text("다시 불러오기") }
                    }
                }
                is RunState.Interrupted -> {
                    SectionTitle("중단된 분석이 있어요")
                    Text(state.job.name, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
                    Text(state.reason?.message ?: "이전에 보낸 영상의 분석 상태를 확인할 수 있어요.",
                        Modifier.padding(vertical = 12.dp), color = Muted)
                    Text("PC 실행기를 종료하지 않았다면 영상을 다시 보내지 않고 결과를 받아요. 세션이 끝났거나 결과가 만료됐다면 새로 분석해 주세요.",
                        style = MaterialTheme.typography.bodyMedium, color = Muted)
                    Spacer(Modifier.height(16.dp))
                    if (model.client is PcClient) PcStatus(model.client, model)
                    Spacer(Modifier.height(16.dp))
                    ActionButton("분석 이어받기", model::resumeAnalysis, Modifier.fillMaxWidth())
                    var discard by rememberSaveable { mutableStateOf(false) }
                    TextButton(onClick = { discard = true }) { Text("중단된 분석 삭제") }
                    if (discard) AlertDialog(onDismissRequest = { discard = false },
                        title = { Text("이 분석을 삭제할까요?") },
                        text = { Text("분석을 종료하고 PC에 남은 자료도 삭제 요청해요. 갤러리의 원본은 유지돼요.") },
                        confirmButton = { TextButton(onClick = { discard = false; model.cancel() }) { Text("삭제") } },
                        dismissButton = { TextButton(onClick = { discard = false }) { Text("취소") } })
                }
                RunState.Reading -> {
                    SectionTitle("영상 정보 확인 중")
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 20.dp))
                    TextButton(onClick = model::cancel) { Text("취소") }
                }
                is RunState.Running -> {
                    Spacer(Modifier.height(12.dp))
                    StrideArt()
                    Spacer(Modifier.height(20.dp))
                    val steps = if (model.isDemo) listOf(Step.UPLOAD, Step.ANALYZE, Step.SAVE) else Step.entries
                    val current = steps.indexOf(state.step)
                    Text("${current + 1} / ${steps.size} 단계", color = Muted, style = MaterialTheme.typography.labelMedium)
                    val stageTitle = when {
                        state.step != Step.UPLOAD -> state.step.label
                        model.isDemo -> "영상 확인 중"
                        state.fraction == null -> "영상 전송 준비 중"
                        else -> "${(model.client as? PcClient)?.label}로 영상 전송 중"
                    }
                    androidx.compose.animation.Crossfade(stageTitle, label = "진행 단계") { SectionTitle(it) }
                    Text(if (model.isDemo) "모의 분석 · 영상은 전송되지 않아요." else "분석이 끝날 때까지 PC 연결을 유지해 주세요.",
                        Modifier.padding(top = 6.dp), color = Muted)
                    val bar = Modifier.fillMaxWidth().padding(vertical = 20.dp)
                    if (state.fraction == null) LinearProgressIndicator(bar)
                    else {
                        LinearProgressIndicator(progress = { state.fraction }, modifier = bar)
                        Text("${(state.fraction * 100).roundToInt()}%", color = Muted)
                    }
                    state.analysisStartedMs?.let { started ->
                        val seconds by produceState(0L, started) {
                            while (true) {
                                val elapsed = (SystemClock.elapsedRealtime() - started).coerceAtLeast(0L)
                                value = elapsed / 1000
                                delay(1000 - elapsed % 1000)
                            }
                        }
                        Text("전송 완료 100%  ·  분석 경과 ${seconds}초", color = Muted,
                            style = MaterialTheme.typography.bodyMedium)
                    }
                    if (state.step != Step.SAVE) TextButton(onClick = model::cancel) { Text("분석 취소") }
                }
                is RunState.Failed -> {
                    SectionTitle(when {
                        video == null -> "영상을 확인해 주세요"
                        state.code.recovery != Recovery.RETRY -> "분석을 보류했어요"
                        else -> "$analysis 중단"
                    })
                    Text(state.code.message, Modifier.padding(vertical = 14.dp), color = Muted)
                    if (model.client is PcClient && state.code.recovery == Recovery.RETRY) PcStatus(model.client, model)
                    if (state.code.recovery == Recovery.GUIDE)
                        ActionButton("촬영 가이드 보기", onGuide)
                    if (demo != null && video != null && (scenario == Scenario.SERVER || scenario == Scenario.QUALITY)) {
                        TextButton(onClick = {
                            demo.scenario.value = Scenario.A
                            model.retry()
                        }) { Text("예시 A로 다시 시도") }
                    } else if (state.code.recovery == Recovery.RETRY && video != null) ActionButton("다시 시도", model::retry)
                    if (state.code.recovery == Recovery.PICK || video == null) {
                        ActionButton("다른 영상 선택", ::pick, Modifier.fillMaxWidth())
                    } else TextButton(onClick = ::pick) { Text("다른 영상 선택") }
                }
                is RunState.Done -> {
                    SectionTitle("$analysis 완료")
                    Text(if (model.isDemo) "예시 결과를 내 리포트에 저장했어요." else "분석 결과를 저장했어요.", Modifier.padding(vertical = 12.dp), color = Muted)
                    ActionButton("저장한 리포트 보기", { onReport(state.id) }, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(14.dp))
                    model.records?.find { it.id == state.id }?.let { saved ->
                        if (!model.isDemo) {
                            ScorePanel(saved)
                            val detail = saved.result.strideSummary?.headline ?: saved.result.measurements
                                .filter { it.rating == app.runscope.mobile.data.FormRating.IMPROVE }
                                .joinToString(" · ") { it.phase.label }.takeIf { it.isNotBlank() }?.let { "$it 확인 필요" }
                            detail?.let { Text(it, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium) }
                            Spacer(Modifier.height(12.dp))
                        }
                        Column(Modifier.fillMaxWidth().lightPanel().padding(16.dp)) {
                            Text(saved.asReport().subtitle,
                                style = MaterialTheme.typography.titleMedium)
                            RecordInfo(saved)
                            saved.result.cadenceSpm?.let { cadence ->
                                Text("케이던스 ${cadence.stripTrailingZeros().toPlainString()} spm",
                                    Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                    TextButton(onClick = ::pick) { Text("다른 영상 선택") }
                    if (video != null) TextButton(onClick = model::editConditions) { Text("조건 바꿔서 다시 분석") }
                    TextButton(onClick = model::clearSelection) { Text("영상 준비로 돌아가기") }
                }
                RunState.Empty -> {
                    Text("분석할 영상", style = MaterialTheme.typography.headlineMedium, color = Ink)
                    Text("러닝머신에서 달리는 옆모습이 담긴 영상을 선택하세요.",
                        Modifier.padding(top = 6.dp, bottom = 16.dp), color = Muted,
                        style = MaterialTheme.typography.bodyMedium)
                    if (model.client is PcClient) {
                        PcStatus(model.client, model)
                        Spacer(Modifier.height(16.dp))
                    }
                    Button(onClick = ::pick, shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Glyph(R.drawable.ic_gallery, tint = LocalContentColor.current, size = 18.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("갤러리에서 영상 선택")
                    }
                    TextButton(onClick = onExample) { Text("예시 리포트 선택") }
                    Spacer(Modifier.height(18.dp))
                    SectionTitle("촬영 가이드")
                    GuideSteps()
                }
                RunState.Ready -> if (video != null) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        SectionTitle("영상 미리보기")
                        TextButton(onClick = ::pick) { Text("다른 영상 선택") }
                    }
                    VideoPreview(video) { model.previewFailed(video) }
                    if (model.client is PcClient) PcStatus(model.client, model)
                    val validation = validateVideo(video, model.policy)
                    validation.hardErrors.forEach { Text(it.message, color = MaterialTheme.colorScheme.error) }
                    validation.softWarnings.forEach {
                        Text(it, Modifier.padding(top = 8.dp), color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    val validSpeed = model.isDemo || parseSpeed(model.speed) != null
                    if (!model.isDemo) {
                        OutlinedTextField(value = model.speed, onValueChange = { model.speed = it.take(8) },
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp), singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = androidx.compose.ui.text.input.ImeAction.Next),
                            label = { Text("트레드밀 속도 (km/h)") },
                            supportingText = { Text("0 초과 40 이하 · 예시 9.5") },
                            isError = model.speed.isNotEmpty() && !validSpeed)
                    }
                    val focus = androidx.compose.ui.platform.LocalFocusManager.current
                    OutlinedTextField(value = model.memo, onValueChange = { model.memo = it.take(80) },
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp), singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { focus.clearFocus() }),
                        label = { Text("촬영 조건 메모 (선택)") }, placeholder = { Text("예: 시속 9km, 경사 1%") })
                    if (demo != null && scenario != null) ScenarioSelector(scenario) { demo.scenario.value = it }
                    if (model.isDemo) Text("영상은 전송되지 않아요. 리포트에는 미리 준비한 장면과 수치가 표시돼요.",
                        style = MaterialTheme.typography.bodySmall, color = Muted)
                    Spacer(Modifier.height(12.dp))
                    if (!model.isDemo) {
                        Text("시작하면 선택한 영상과 속도가 ${(model.client as? PcClient)?.label}로 PC에 전송돼요. 처음 15초까지 분석해요. 보폭별 사진은 기기에 저장하고 메모는 전송하지 않아요.",
                            style = MaterialTheme.typography.bodySmall, color = Muted)
                        Spacer(Modifier.height(12.dp))
                    }
                    ActionButton("$analysis 시작", { focus.clearFocus(); model.start() }, Modifier.fillMaxWidth(), enabled = validSpeed && validation.hardErrors.isEmpty())
                    TextButton(onClick = model::clearSelection,
                        modifier = Modifier.align(Alignment.CenterHorizontally)) { Text("선택 해제") }
                }
            }
        }
    }
}

@Composable
private fun ScenarioSelector(selected: Scenario, select: (Scenario) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically) {
        Text("모의 분석 설정", style = MaterialTheme.typography.labelLarge)
        Box {
            TextButton(onClick = { open = true }) {
                Text(selected.label)
                Glyph(R.drawable.ic_down, tint = LocalContentColor.current, size = 16.dp)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                Scenario.entries.forEach { option ->
                    DropdownMenuItem(text = { Text(option.label) }, onClick = {
                        select(option)
                        open = false
                    })
                }
            }
        }
    }
}

private data class Guide(val icon: Int, val title: String, val detail: String)
private val guides = listOf(
    Guide(R.drawable.ic_video, "카메라는 러닝머신 옆에", "달리는 방향과 직각이 되도록 고정하세요."),
    Guide(R.drawable.ic_focus, "머리부터 발끝까지", "난간이 무릎이나 발을 가리지 않게 하세요."),
    Guide(R.drawable.ic_clock, "같은 속도로 10~15초 권장", "3초 이상 · 20fps 이상 · 최대 50MiB\nMP4 또는 MOV의 처음 15초까지 분석해요."),
)

@Composable
private fun GuideSteps() {
    guides.forEachIndexed { i, guide ->
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(Mist), contentAlignment = Alignment.Center) {
                Glyph(guide.icon, tint = MaterialTheme.colorScheme.primary, size = 20.dp)
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f)) {
                Text(guide.title, style = MaterialTheme.typography.titleMedium, color = Ink)
                Spacer(Modifier.height(3.dp))
                Text(guide.detail, style = MaterialTheme.typography.bodySmall, color = Muted)
            }
        }
        if (i < guides.lastIndex) HorizontalDivider(color = Line)
    }
}

@Composable
internal fun GuideSheet(onClose: () -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        .padding(start = 22.dp, end = 22.dp, bottom = 18.dp)) {
        SectionTitle("촬영 가이드")
        Spacer(Modifier.height(10.dp))
        GuideSteps()
        Spacer(Modifier.height(14.dp))
        Button(onClick = onClose, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp)) { Text("확인") }
    }
}
