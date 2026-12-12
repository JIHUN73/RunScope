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
                "기기 내 분석" to "인터넷 연결 없이 휴대폰에서 직접 분석해요.",
                "러닝 영상 선택" to "전신과 양발이 보이는 측면 영상을 고르고 트레드밀 속도를 입력하세요.",
                "네 장면 확인" to "착지부터 회복까지 자세와 점수를 확인하고 보폭을 비교하세요."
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
    val busy = model.state is RunState.Running ||
        model.state is RunState.Restoring || model.modifying
    LaunchedEffect(count) { model.measureStorage() }
    Page {
        SectionTitle("기기 내 분석")
        Text("영상 분석과 기록 확인은 오프라인에서 가능해요. 추천 동영상을 열 때는 인터넷 연결이 필요해요.",
            Modifier.padding(top = 10.dp, bottom = 20.dp), color = Muted)
        SectionTitle("사용 안내")
        SettingLink("처음 사용 안내", onIntro)
        SettingLink("촬영 가이드", onGuide)
        Disclosure("점수와 관절선 읽기", "최고·최저는 네 단계가 모두 판독된 보폭끼리 비교해요. 단계별 최저는 다른 단계가 보류된 보폭도 포함해요. 동점이면 먼저 나온 장면을 골라요. 네 장면마다 세 항목을 확인하며 총 12개 중 충족한 비율이 대표 점수예요.\n\n관절선은 세 항목을 모두 충족하면 초록, 일부만 충족하면 노랑, 모두 미충족이면 빨강이에요. 평균은 완전히 판독된 보폭만 집계해요. 전체 보폭 분석에서 항목별 확인 필요 비율을 볼 수 있어요. 두 번 이상 나온 항목에는 참고 영상을 연결해요. 측정 결과는 의학적 진단에 사용할 수 없어요.")
        if (!model.isDemo) {
            Disclosure("케이던스와 맞춤 피드백", "케이던스는 양발을 합한 분당 걸음 수(spm)예요. 처음 15초 이내의 구간에서 같은 발의 연속 착지 간격을 모아 추정해요. 간격이 불규칙하거나 유효한 구간이 적으면 케이던스만 보류해요.\n\n맞춤 피드백은 대표 보폭에서 확인이 필요한 항목을 장면별로 묶어 보여줘요. 설명은 이 기기에서 읽을 수 있어요. 동영상을 열면 YouTube로 이동하며 촬영 영상, 측정값, 메모는 전달하지 않아요.")
        }
        Disclosure("러닝 용어", "착지  발이 벨트에 처음 닿는 순간\n제동  착지 후 무게를 받아내는 구간\n추진  발로 벨트를 밀어내는 구간\n회복  발을 떼고 다음 착지를 준비하는 구간\n\n한 보폭은 같은 발이 연속으로 두 번 착지하는 사이의 움직임이에요. fps는 영상의 초당 프레임 수예요.")
        Disclosure("개인정보와 영상 처리", "선택한 영상의 처음 15초까지 휴대폰에서 처리해요. 원본 영상과 속도는 전송하지 않아요. 리포트와 보폭별 사진, 메모는 이 앱 안에 저장하며 기록을 삭제해도 갤러리 원본은 유지돼요.")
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
            TextButton(enabled = count > 0 && !busy, onClick = { confirmCount = count },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text("모든 기록 삭제") }
            model.storageError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        Text("RunScope Local  ·  v${BuildConfig.VERSION_NAME}",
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
