package app.runscope.mobile.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.runscope.mobile.data.*

@Composable
internal fun ScorePanel(record: SavedReport) {
    val result = record.result
    val score = result.score ?: return
    val hits = result.totalPassed
    val fontScale = LocalDensity.current.fontScale
    val ring: @Composable () -> Unit = {
        Box(contentAlignment = Alignment.Center) {
            var entered by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { entered = true }
            val ratio by animateFloatAsState(if (entered) score.toFloat()/100 else 0f, tween(600), label = "대표 점수")
            CircularProgressIndicator(progress = { ratio }, modifier = Modifier.size(92.dp),
                color = Color(0xFFB3D8D3), trackColor = Color(0xFF48606A), strokeWidth = 6.dp)
            Text(score.stripTrailingZeros().toPlainString(), fontWeight = FontWeight.Bold,
                fontSize = (21f / fontScale.coerceAtLeast(1f)).sp, maxLines = 1, color = Color.White)
        }
    }
    val description: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier) {
            Text("대표 보폭 점수", style = MaterialTheme.typography.labelLarge, color = Color(0xFFCCE0E4))
            Text(if (hits != null) "12개 중 ${hits}개 충족" else "100점 만점",
                style = MaterialTheme.typography.titleLarge, color = Color.White, modifier = Modifier.padding(vertical = 4.dp))
            Text(result.strideSummary?.let {
                "${it.eligible}개 보폭 중 최고점"
            } ?: "가장 많은 항목을 충족한 보폭", style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFDDEBEF))
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().background(Color(0xFF263F4D), panelShape).padding(16.dp)) {
        if (maxWidth < 110.dp + 152.dp * fontScale) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ring()
                description(Modifier.fillMaxWidth())
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                ring()
                description(Modifier.weight(1f))
            }
        }
    }
}

@Composable
internal fun ChecklistPanel(items: List<CheckItem>, value: String, feedback: Feedback?) {
    Column(Modifier.fillMaxWidth().lightPanel().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${items.count { it.passed }}/3 충족", style = MaterialTheme.typography.titleLarge,
                color = Ink, modifier = Modifier.weight(1f))
            Text(value, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
        }
        items.forEach { item ->
            val color = if (item.passed) Color(0xFF30634F) else Color(0xFF934C2B)
            HorizontalDivider(Modifier.padding(vertical = 13.dp), color = Line)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.title, modifier = Modifier.weight(1f).padding(end = 8.dp),
                    style = MaterialTheme.typography.titleMedium)
                Text(if (item.passed) "충족" else "확인 필요", color = color, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.background(color.copy(alpha = .09f), CircleShape).padding(horizontal = 9.dp, vertical = 4.dp))
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.weight(.38f)) {
                    Text("측정값", style = MaterialTheme.typography.labelMedium, color = Muted)
                    Text(item.measured, style = MaterialTheme.typography.bodyLarge, color = Ink)
                }
                Column(Modifier.weight(.62f)) {
                    Text("판정 기준", style = MaterialTheme.typography.labelMedium, color = Muted)
                    Text(item.rule, style = MaterialTheme.typography.bodyMedium, color = Ink)
                }
            }
            if (feedback != null && item in feedback.checks) {
                Text(feedback.guide.cues.getValue(item.title), Modifier.padding(top = 10.dp),
                    style = MaterialTheme.typography.bodyMedium, color = Ink)
            }
        }
        if (feedback != null) {
            HorizontalDivider(Modifier.padding(top = 14.dp), color = Line)
            GuideLinks(feedback.guide, feedback.checks.map { it.title })
        }
    }
}
