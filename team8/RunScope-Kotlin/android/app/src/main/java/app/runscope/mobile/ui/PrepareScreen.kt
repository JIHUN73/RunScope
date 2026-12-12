package app.runscope.mobile.ui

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
import app.runscope.mobile.data.DemoControls
import app.runscope.mobile.data.WifiClient
import app.runscope.mobile.data.isAndroidStudioDevice
import kotlinx.coroutines.launch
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
                RunState.Reading -> {
                    SectionTitle("영상 정보 확인 중")
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 20.dp))
                    TextButton(onClick = model::cancel) { Text("취소") }
                }
                is RunState.Running -> {
                    Text(if (model.isDemo) "PC 서버 · 모의 분석" else "연결한 PC에서 처음 15초를 분석합니다. 기기 영상은 PC로 전송됩니다.", color = Muted)
                    SectionTitle(state.step.label)
                    val bar = Modifier.fillMaxWidth().padding(vertical = 20.dp)
                    if (state.fraction == null) LinearProgressIndicator(bar)
                    else {
                        LinearProgressIndicator(progress = { state.fraction }, modifier = bar)
                        Text("${(state.fraction * 100).toInt()}%", color = Muted)
                    }
                    if (state.step != Step.SAVE) TextButton(onClick = model::cancel) { Text("분석 취소") }
                }
                is RunState.Failed -> {
                    SectionTitle(if (video == null) "영상 확인 실패" else "$analysis 실패")
                    Text(state.code.message, Modifier.padding(vertical = 14.dp), color = Muted)
                    if (state.code.recovery == Recovery.GUIDE)
                        ActionButton("촬영 가이드 보기", onGuide)
                    if (demo != null && video != null && (scenario == Scenario.SERVER || scenario == Scenario.QUALITY)) {
                        TextButton(onClick = {
                            demo.scenario.value = Scenario.A
                            model.retry()
                        }) { Text("예시 A로 다시 시도") }
                    } else if (state.code.recovery == Recovery.RETRY) ActionButton("다시 시도", model::retry)
                    if (state.code.recovery == Recovery.PICK) {
                        ActionButton("다른 영상 선택", ::pick, Modifier.fillMaxWidth())
                    } else TextButton(onClick = ::pick) { Text("다른 영상 선택") }
                }
                is RunState.Done -> {
                    SectionTitle("$analysis 완료")
                    Text(if (model.isDemo) "예시 결과를 내 리포트에 저장했어요." else "분석 결과를 저장했어요.", Modifier.padding(vertical = 12.dp), color = Muted)
                    model.records?.find { it.id == state.id }?.let { saved ->
                        Column(Modifier.fillMaxWidth().lightPanel().padding(16.dp)) {
                            Text("${saved.result.label} · ${saved.result.strides}보폭",
                                style = MaterialTheme.typography.titleMedium)
                            RecordInfo(saved)
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                    ActionButton("저장한 리포트 보기", { onReport(state.id) }, Modifier.fillMaxWidth())
                    TextButton(onClick = ::pick) { Text("다른 영상 선택") }
                    TextButton(onClick = model::editConditions) { Text("조건 바꿔서 다시 분석") }
                    TextButton(onClick = model::clearSelection) { Text("영상 준비로 돌아가기") }
                }
                RunState.Empty -> {
                    Text("분석할 영상", style = MaterialTheme.typography.headlineMedium, color = Ink)
                    Text("러닝머신에서 달리는 모습을 옆에서 20~30초 촬영해 주세요.",
                        Modifier.padding(top = 6.dp, bottom = 16.dp), color = Muted,
                        style = MaterialTheme.typography.bodyMedium)
                    Button(onClick = ::pick, shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Glyph(R.drawable.ic_gallery, tint = LocalContentColor.current, size = 18.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("갤러리에서 영상 선택")
                    }
                    PcButton(model)
                    TextButton(onClick = onExample) { Text("예시 리포트 선택") }
                    Spacer(Modifier.height(18.dp))
                    SectionTitle("촬영 가이드")
                    GuideSteps()
                }
                RunState.Ready -> if (video != null) {
                    val pc = video.uri.scheme == "pcvideo"
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween) {
                        SectionTitle(if (pc) "PC 영상" else "영상 미리보기")
                        TextButton(onClick = ::pick) { Text("다른 영상 선택") }
                    }
                    if (pc) {
                        Text(video.name)
                        Text(video.length + " · " + video.resolution, color = Muted)
                        PcButton(model)
                    } else VideoPreview(video) { model.previewFailed(video) }
                    val validation = validateVideo(video, model.policy)
                    validation.hardErrors.forEach { Text(it.message, color = MaterialTheme.colorScheme.error) }
                    validation.softWarnings.forEach {
                        Text(it, Modifier.padding(top = 8.dp), color = Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    val speed = model.speed.replace(",", ".").toDoubleOrNull()
                    val validSpeed = speed != null && speed > 0 && speed <= 40
                    OutlinedTextField(value = model.speed, onValueChange = { model.speed = it.take(8) },
                        modifier = Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text("트레드밀 속도 (km/h)") },
                        supportingText = { Text("0 초과 40 이하 · 예: 9.5") },
                        isError = model.speed.isNotEmpty() && !validSpeed)
                    OutlinedTextField(value = model.memo, onValueChange = { model.memo = it.take(80) },
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp), singleLine = true,
                        label = { Text("촬영 조건 메모 (선택)") }, placeholder = { Text("예: 시속 9km, 경사 1%") })
                    if (demo != null && scenario != null) ScenarioSelector(scenario) { demo.scenario.value = it }
                    if (model.isDemo) Text(if (pc) "PC 원본은 그대로 유지됩니다. 분석 결과는 예시입니다." else "시작하면 선택한 영상이 연결된 내 PC에 전송됩니다. 결과와 이미지는 예시입니다.",
                        style = MaterialTheme.typography.bodySmall, color = Muted)
                    Spacer(Modifier.height(12.dp))
                    ActionButton("$analysis 시작", model::start, Modifier.fillMaxWidth(), enabled = validSpeed && validation.hardErrors.isEmpty())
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
    Guide(R.drawable.ic_clock, "같은 속도로 20~30초", "밝기가 고른 곳에서 촬영하세요."),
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

@Composable
private fun PcButton(model: RunViewModel) {
    if (!isAndroidStudioDevice()) return
    val client = model.client as? WifiClient ?: return
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text("PC에서 영상 선택")
    }
    if (!open) return
    val scope = rememberCoroutineScope()
    var videos by remember { mutableStateOf(emptyList<Pair<String,String>>()) }
    var message by remember { mutableStateOf("PC 영상 목록을 불러오는 중…") }
    var busy by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        try {
            videos = client.pcVideos()
            message = if (videos.isEmpty()) "PC에서 choose_video_folder.bat으로 MP4 또는 MOV 폴더를 지정하세요." else "분석할 파일을 선택하세요."
        } catch (_: Exception) {
            message = "PC에서 start_emulator.bat을 다시 실행한 후 목록을 열어 주세요."
        } finally { busy = false }
    }
    AlertDialog(onDismissRequest = { open = false }, title = { Text("PC 영상") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(message)
                videos.forEach { (id, name) ->
                    TextButton(enabled = !busy, onClick = {
                        busy = true
                        message = "영상 확인 중…"
                        scope.launch {
                            try {
                                val input = client.pcInfo(id)
                                open = false
                                model.usePC(input)
                            } catch (_: Exception) {
                                message = "영상 정보를 읽지 못했어요. 목록을 다시 열어 주세요."
                            } finally { busy = false }
                        }
                    }) { Text(name) }
                }
            }
        }, confirmButton = { TextButton(onClick = { open = false }) { Text("닫기") } })
}
