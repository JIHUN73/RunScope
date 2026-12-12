package app.runscope.mobile.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.runscope.mobile.R
import app.runscope.mobile.data.SampleReport
import app.runscope.mobile.data.SampleReports

@Composable
internal fun Glyph(
    @DrawableRes id: Int,
    description: String? = null,
    tint: Color = Ink,
    size: Dp = 22.dp,
) {
    Icon(painterResource(id), description, Modifier.size(size), tint = tint)
}

@Composable
internal fun Page(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 640.dp).fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 26.dp),
            content = content,
        )
    }
}

@Composable
internal fun SectionTitle(title: String) {
    Text(title, Modifier.semantics { heading() }, color = Ink, style = MaterialTheme.typography.titleLarge)
}

@Composable
internal fun PhaseReportList(selectedId: String?, onOpen: (SampleReport) -> Unit) {
    Text("단계별 장면", Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium, color = Ink)
    SampleReports.phaseReports.forEachIndexed { index, report ->
        ReportRow(report, selected = report.id == selectedId) { onOpen(report) }
        if (index < SampleReports.phaseReports.lastIndex) HorizontalDivider(color = Line)
    }
}

@Composable
internal fun ReportRow(report: SampleReport, selected: Boolean = false, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onOpen).padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ScenePicture(report.scenes[1], Modifier.size(width = 53.dp, height = 56.dp)
            .clip(RoundedCornerShape(10.dp)), thumbnail = true)
        Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
            Text(report.title, style = MaterialTheme.typography.titleMedium, color = Ink)
            Spacer(Modifier.height(3.dp))
            Text(report.subtitle, style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        if (selected) {
            Text("선택됨", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
        } else {
            Glyph(R.drawable.ic_chevron_right, tint = Muted, size = 17.dp)
        }
        Spacer(Modifier.width(5.dp))
    }
}

@Composable
internal fun ActionButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(
        onClick = onClick, enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Spacer(Modifier.width(10.dp))
        Glyph(R.drawable.ic_arrow_right, tint = LocalContentColor.current, size = 18.dp)
    }
}

internal val panelShape = RoundedCornerShape(18.dp)

internal fun Modifier.lightPanel(): Modifier =
    clip(panelShape).background(Color.White).border(1.dp, Line, panelShape)
