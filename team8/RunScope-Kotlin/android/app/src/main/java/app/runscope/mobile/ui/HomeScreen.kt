package app.runscope.mobile.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.runscope.mobile.data.SampleReports

@Composable
internal fun HomeScreen(onExample: () -> Unit, onPrepare: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val compactHeight = maxHeight < 360.dp && maxWidth > maxHeight
        Page {
            if (compactHeight) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    ReportIntroduction(onExample, onPrepare, Modifier.weight(1f))
                    RunningCover(Modifier.weight(1f))
                }
            } else {
                RunningCover(Modifier.fillMaxWidth())
                Spacer(Modifier.height(20.dp))
                ReportIntroduction(onExample, onPrepare)
            }
        }
    }
}

@Composable
private fun RunningCover(modifier: Modifier) {
    val landing = SampleReports.form.scenes.first()
    val frame = painterResource((landing.image as app.runscope.mobile.data.SceneImage.Resource).resId)
    Row(modifier.lightPanel(), verticalAlignment = Alignment.CenterVertically) {
        Image(
            frame, contentDescription = "착지 시 정강이 기울기를 표시한 측면 장면",
            modifier = Modifier.weight(.43f).aspectRatio(frame.intrinsicSize.width / frame.intrinsicSize.height),
            contentScale = ContentScale.Fit,
        )
        Column(Modifier.weight(.57f).padding(16.dp)) {
            Text("예시 리포트", style = MaterialTheme.typography.labelMedium, color = Muted)
            Spacer(Modifier.height(6.dp))
            Text("${landing.phase.label} 순간", style = MaterialTheme.typography.titleLarge, color = Ink)
            Spacer(Modifier.height(6.dp))
            Text("발이 닿을 때 정강이가 얼마나 기울었는지 살펴봐요.",
                style = MaterialTheme.typography.bodyMedium, color = Muted)
        }
    }
}

@Composable
private fun ReportIntroduction(onExample: () -> Unit, onPrepare: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text("러닝 자세 리포트", color = Ink, style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(6.dp))
        Text("착지부터 회복까지 한 보폭을 네 장면으로 볼 수 있어요.",
            color = Muted, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(18.dp))
        ActionButton("영상 준비하기", onPrepare)
        TextButton(onClick = onExample) { Text("예시 리포트 보기") }
    }
}
