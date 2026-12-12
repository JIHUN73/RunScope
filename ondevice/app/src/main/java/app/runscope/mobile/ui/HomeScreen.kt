package app.runscope.mobile.ui

import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.LifecycleStartEffect
import app.runscope.mobile.RunViewModel
import app.runscope.mobile.RunState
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
            is RunState.Running -> "분석 진행 상황 보기"
            is RunState.Ready -> "선택한 영상 확인"
            is RunState.Done -> "분석 결과 확인"
            else -> "영상 준비하기"
        }
        ActionButton(label, onPrepare, Modifier.fillMaxWidth())
        Text("이 기기에서 분석 · 원본 영상은 전송되지 않아요", Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.bodySmall, color = Muted)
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
