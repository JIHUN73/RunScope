package app.runscope.mobile.ui

import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.FilterChip
import app.runscope.mobile.data.Transport
import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.LifecycleStartEffect
import app.runscope.mobile.RunViewModel
import app.runscope.mobile.RunState
import app.runscope.mobile.data.PcClient
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import app.runscope.mobile.data.displayNumber
import androidx.compose.ui.unit.dp
import app.runscope.mobile.data.SavedReport
import androidx.compose.ui.text.style.TextOverflow
import app.runscope.mobile.R

@Composable
internal fun PcStatus(client: PcClient, model: RunViewModel) {
    val wifi = client.transport == Transport.WIFI
    var showPair by remember { mutableStateOf(false) }
    val canSwitch = model.state !is RunState.Running && model.state !is RunState.Restoring
    var ready by remember(client.transport, client.address) { mutableStateOf<Boolean?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var active by remember { mutableStateOf(false) }
    LifecycleStartEffect(Unit) {
        active = true
        onStopOrDispose { active = false }
    }
    if (showPair && canSwitch) WifiDialog(client, onDismiss = { showPair = false; revision++ })
    LaunchedEffect(active, revision, client.transport, client.address) {
        if (active) {
            ready = null
            while (true) {
                val connected = client.available()
                if (connected && ready != true && !model.syncing && model.pending.jobs.isNotEmpty()) model.retryDeletes()
                ready = connected
                delay(10_000)
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().lightPanel().padding(horizontal = 16.dp, vertical = 8.dp)) {
        val stack = maxWidth < 260.dp * LocalDensity.current.fontScale
        Column {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Transport.entries.forEach { mode ->
                    FilterChip(selected = mode == client.transport, enabled = canSwitch, onClick = {
                        client.select(mode)
                        if (mode == Transport.WIFI && (client.address == null || (wifi && ready == false))) showPair = true
                    }, label = { Text(mode.label) })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).background(when (ready) {
                    true -> Color(0xFF398061)
                    false -> Color(0xFFAD712B)
                    null -> Muted
                }, CircleShape))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f).padding(vertical = 4.dp)) {
                    Text(when (ready) {
                        true -> "PC 연결됨 · ${client.label}"
                        false -> "PC 연결 필요"
                        null -> "PC 연결 확인 중"
                    }, style = MaterialTheme.typography.titleMedium, color = Ink)
                    Text(when {
                        wifi && ready == true -> "연결한 PC · ${client.address}"
                        wifi -> "같은 Wi-Fi에서 PC의 RunScope Wi-Fi를 실행하세요."
                        ready == false -> "USB를 연결하고 PC에서 RunScope USB를 실행하세요."
                        else -> "영상은 연결한 PC에서만 분석해요."
                    }, color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                if (!stack) TextButton(enabled = ready != null, onClick = { revision++ }) { Text("다시 확인") }
            }
            if (wifi) TextButton(enabled = canSwitch, onClick = { showPair = true }) {
                Text(if (ready==true) "Wi-Fi 연결 관리" else "연결 코드 입력")
            }
            if (stack) TextButton(enabled = ready != null, modifier = Modifier.align(Alignment.End),
                onClick = { revision++ }) { Text("다시 확인") }
        }
    }
}

@Composable
internal fun HomeScreen(model: RunViewModel, onPrepare: () -> Unit, onOpen: (Long) -> Unit, onExample: () -> Unit) {
    Page {
        StrideArt()
        Spacer(Modifier.height(22.dp))
        Text(if (model.isDemo) "러닝 자세 미리보기" else "러닝 자세 분석",
            color = Ink, style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(6.dp))
        Text(if (model.isDemo) "예시 리포트로 네 단계의 자세를 확인해 보세요."
            else "달리는 옆모습을 담은 영상으로 한 보폭을 네 단계로 나눠 살펴보세요.",
            color = Muted, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(16.dp))
        val label = when (model.state) {
            is RunState.Interrupted -> "중단된 분석 확인"
            is RunState.Running -> "분석 진행 상황 보기"
            is RunState.Ready -> "선택한 영상 확인"
            is RunState.Done -> "분석 결과 확인"
            else -> "영상 준비하기"
        }
        ActionButton(label, onPrepare, Modifier.fillMaxWidth())
        if (model.client is PcClient) {
            Spacer(Modifier.height(12.dp))
            PcStatus(model.client, model)
        }
        Spacer(Modifier.height(18.dp))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth < 262.dp * LocalDensity.current.fontScale) {
                Column {
                    Text("최근 리포트", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onExample) { Text("예시 리포트 보기") }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("최근 리포트", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onExample) { Text("예시 리포트 보기") }
                }
            }
        }
        val last = model.records?.firstOrNull()
        if (last != null) {
            RecordPreview(last) { onOpen(last.id) }
        } else if (model.storageError != null) {
            TextButton(onClick = model::reload) { Text("기록 다시 불러오기") }
        } else if (model.records == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            Text("분석을 마치면 가장 최근 기록이 여기에 표시돼요.",
                color = Muted, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun RecordPreview(record: SavedReport, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().lightPanel().clickable(onClick = onOpen).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(record.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            Text(record.timestamp, color = Muted, style = MaterialTheme.typography.bodySmall)
            val metrics = listOfNotNull(
                record.result.score?.let { (if (record.result.isDemo) "예시 " else "대표 ") + "${it.displayNumber()}점" },
                record.result.strideSummary?.let { "평균 ${it.average.displayNumber()}점" },
                record.result.cadenceSpm?.let { "${it.displayNumber()} spm" }
            )
            if (metrics.isNotEmpty()) Text(metrics.joinToString("  ·  "), Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        }
        Glyph(R.drawable.ic_chevron_right, tint = Muted, size = 16.dp)
    }
}
