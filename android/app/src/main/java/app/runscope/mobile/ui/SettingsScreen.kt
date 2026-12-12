package app.runscope.mobile.ui

import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.runscope.mobile.BuildConfig
import app.runscope.mobile.R
import app.runscope.mobile.RunState
import app.runscope.mobile.RunViewModel
import app.runscope.mobile.data.PcClient

@Composable
internal fun WelcomeScreen(demo: Boolean, finish: () -> Unit) {
    BackHandler(onBack = finish)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().weight(1f, fill = false)
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
            Spacer(Modifier.height(18.dp))
            Text("RunScope", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(20.dp))
            StrideArt()
            Spacer(Modifier.height(24.dp))
            Text("한 보폭씩 살펴보세요", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(16.dp))
            val steps = if (demo) listOf(
                "영상 준비" to "전신과 양발이 보이는 측면 영상을 선택하세요.",
                "모의 분석" to "영상은 기기에 남아요. 미리 준비한 장면과 수치로 앱을 체험할 수 있어요.",
                "리포트 비교" to "저장한 기록 두 건을 선택해 단계별 차이를 살펴보세요."
            ) else listOf(
                "PC와 연결" to "Windows PC나 Mac에서 RunScope Wi-Fi 또는 USB 실행기를 열고 앱에서 같은 연결 방식을 선택하세요.",
                "러닝 영상 선택" to "전신과 양발이 보이는 측면 영상을 고르고 트레드밀 속도를 입력하세요.",
                "네 장면 확인" to "분석을 시작하면 원본 영상과 속도가 연결된 PC로 전송돼요. 리포트는 이 기기에 저장돼요."
            )
            steps.forEachIndexed { index, (title, detail) ->
                Row(Modifier.padding(vertical = 9.dp)) {
                    Text("0${index+1}", Modifier.width(38.dp), color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.titleMedium, fontFamily = mono)
                    Column {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        Text(detail, Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodyMedium, color = Muted)
                    }
                }
            }
        }
        ActionButton("시작하기", finish, Modifier.widthIn(max = 640.dp).fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp))
    }
}

@Composable
internal fun SettingsScreen(model: RunViewModel, onGuide: () -> Unit, onIntro: () -> Unit) {
    val context = LocalContext.current
    var confirmCount by rememberSaveable { mutableIntStateOf(0) }
    val count = model.records.orEmpty().size + model.corruptedCount
    val busy = model.state is RunState.Running || model.state is RunState.Interrupted ||
        model.state is RunState.Restoring || model.modifying
    LaunchedEffect(count) { model.measureStorage() }
    Page {
        SectionTitle(if (model.isDemo) "모의 분석" else "PC 연결")
        Spacer(Modifier.height(12.dp))
        if (model.client is PcClient) {
            PcStatus(model.client, model)
            Disclosure("Wi-Fi 연결", "같은 공유기에 연결한 뒤 PC에서 RunScope Wi-Fi를 실행하세요. 5분 안에 12자 연결 코드를 입력하세요. 자동 검색이 안 되면 실행기에 나온 PC 주소도 입력하세요. PC 실행기를 다시 열면 새 코드가 필요해요.")
            Disclosure("USB 연결", "데이터 전송용 USB 케이블과 휴대폰의 USB 디버깅 허용 상태를 확인하세요. PC에서 RunScope USB 실행기를 다시 시작한 후 ‘다시 확인’을 누르세요. Wi-Fi 연결은 필요하지 않아요.")
        } else {
            Text("내장된 예시를 사용해요. 영상을 다른 기기로 보내지 않아요.", color = Muted)
        }
        Spacer(Modifier.height(20.dp))
        SectionTitle("사용 안내")
        SettingLink("처음 사용 안내", onIntro)
        SettingLink("촬영 가이드", onGuide)
        Disclosure("점수와 관절선 읽기", "최고·최저는 네 단계가 모두 판독된 보폭끼리 비교해요. 단계별 최저는 다른 단계가 보류된 보폭도 포함해요. 동점이면 먼저 나온 장면을 골라요. 네 장면마다 세 항목을 확인하며 총 12개 중 충족한 비율이 대표 점수예요.\n\n관절선은 세 항목을 모두 충족하면 초록, 일부만 충족하면 노랑, 모두 미충족이면 빨강이에요. 평균은 완전히 판독된 보폭만 집계해요. 전체 보폭 분석에서 항목별 확인 필요 비율을 볼 수 있어요. 두 번 이상 나온 항목에는 참고 영상을 연결해요. 측정 결과는 의학적 진단에 사용할 수 없어요.")
        if (!model.isDemo) {
            Disclosure("케이던스와 맞춤 피드백", "케이던스는 양발을 합한 분당 걸음 수(spm)예요. 처음 15초 이내의 구간에서 같은 발의 연속 착지 간격을 모아 추정해요. 간격이 불규칙하거나 유효한 구간이 적으면 케이던스만 보류해요.\n\n맞춤 피드백은 대표 보폭에서 확인이 필요한 항목을 장면별로 묶어 보여줘요. 설명은 이 기기에서 읽을 수 있어요. 동영상을 열면 YouTube로 이동하며 촬영 영상, 측정값, 메모는 전달하지 않아요.")
        }
        Disclosure("러닝 용어", "착지  발이 벨트에 처음 닿는 순간\n제동  착지 후 무게를 받아내는 구간\n추진  발로 벨트를 밀어내는 구간\n회복  발을 떼고 다음 착지를 준비하는 구간\n\n한 보폭은 같은 발이 연속으로 두 번 착지하는 사이의 움직임이에요. fps는 영상의 초당 프레임 수예요.")
        Disclosure("개인정보와 영상 처리", if (model.isDemo) "선택한 영상은 미리보기에만 사용해요. 예시 결과와 메모는 이 앱 안에 저장해요."
            else "분석 시 오디오와 메타데이터를 포함할 수 있는 원본 파일과 속도를 선택한 연결 방식으로 PC에 보내요. 파일명은 전송용 이름으로 바꾸고 메모는 휴대폰에만 저장해요. 리포트에는 검출한 보폭별 장면 사진도 저장돼요. 리포트를 삭제하면 해당 사진도 함께 삭제돼요.\n\nPC는 분석 후 임시 영상을 지우고 앱은 리포트를 저장한 뒤 서버 자료 삭제를 요청해요. 앱이 종료되면 다음 실행에서 전송용 임시 파일을 정리해요. 전송이 끝난 분석은 작업 번호와 파일명, 입력 조건을 기기에 저장해 같은 세션에서 이어받을 수 있어요. 중단된 작업의 임시 자료는 서버 세션 종료 시 정리돼요. 갤러리 원본은 그대로 남아요.")
        Spacer(Modifier.height(22.dp))
        SectionTitle("기기 저장 공간")
        Column(Modifier.padding(top = 12.dp).fillMaxWidth().lightPanel().padding(16.dp)) {
            Text("리포트 ${count}건", style = MaterialTheme.typography.titleMedium)
            val bytes = model.storageBytes
            Text("기록 DB와 장면 이미지  " + (bytes?.let { Formatter.formatFileSize(context, it) } ?: "확인 중"),
                style = MaterialTheme.typography.bodyMedium, color = Muted)
            if (model.corruptedCount > 0) Text("읽을 수 없는 기록 ${model.corruptedCount}건 포함", color = Muted)
            if (model.pending.images > 0 || model.pending.jobs.isNotEmpty()) {
                TextButton(enabled = !model.syncing, onClick = model::retryDeletes) { Text("삭제 대기 자료 정리") }
            }
            if (model.state is RunState.Interrupted) Text("영상 준비에서 중단된 분석을 먼저 이어받거나 삭제해 주세요.", color = Muted)
            TextButton(enabled = count > 0 && !busy, onClick = { confirmCount = count },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("모든 기록 삭제") }
            model.storageError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        Text("RunScope  ·  v${BuildConfig.VERSION_NAME}",
            Modifier.padding(vertical = 24.dp), style = MaterialTheme.typography.bodySmall, color = Muted)
    }
    if (confirmCount > 0) AlertDialog(onDismissRequest = { confirmCount = 0 },
        title = { Text("기록 ${confirmCount}건을 모두 삭제할까요?") },
        text = { Text("저장한 리포트, 메모와 장면 이미지가 모두 삭제돼요. 되돌릴 수 없어요. 갤러리 원본은 유지돼요.") },
        confirmButton = { TextButton(enabled = !busy && count == confirmCount,
            onClick = { model.deleteAll(confirmCount); confirmCount = 0 }) { Text("전체 삭제", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { confirmCount = 0 }) { Text("취소") } })
}

@Composable
private fun SettingLink(title: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 54.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Glyph(R.drawable.ic_chevron_right, tint = Muted, size = 18.dp)
    }
    HorizontalDivider(color = Line)
}

@Composable
private fun Disclosure(title: String, text: String) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable { open = !open }) {
        Row(Modifier.heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            Text(if (open) "접기" else "보기", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
        }
        androidx.compose.animation.AnimatedVisibility(open) {
            Text(text, Modifier.padding(bottom = 16.dp), color = Muted, style = MaterialTheme.typography.bodyMedium)
        }
    }
    HorizontalDivider(color = Line)
}
