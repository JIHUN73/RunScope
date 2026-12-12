package app.runscope.mobile.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import java.util.Locale
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalUriHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.runscope.mobile.R
import app.runscope.mobile.data.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SampleReportScreen(report: SampleReport, record: SavedReport? = null): Unit = key(report.id) {
    val cache = remember { PictureCache() }
    CompositionLocalProvider(LocalPictures provides cache) {
        ReportContent(report, record)
    }
}

@Composable
private fun ReportContent(report: SampleReport, record: SavedReport?) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val scene = report.scenes[index]
    val feedback = rememberFeedback(record?.result)
    val selectedFeedback = feedback.find { it.phase == scene.phase }
    Page {
        val showAll = record?.result?.let { it.strideBook != null && !it.isDemo } == true
        Text(if (showAll) "러닝 동작 분석" else report.title, style = MaterialTheme.typography.headlineMedium, color = Ink)
        Spacer(Modifier.height(4.dp))
        Text(report.subtitle, style = MaterialTheme.typography.bodyMedium, color = Muted)
        if (record != null) {
            Spacer(Modifier.height(10.dp))
            val result = record.result
            if (!result.illustratedExample) RecordInfo(record)
            if (result.usesChecklist) {
                Spacer(Modifier.height(12.dp))
                val book = result.strideBook
                if (book == null) ScorePanel(record) else StrideScores(record, book, index)
            } else result.score?.let { Text("종합 점수 $it / 100", style = MaterialTheme.typography.titleMedium) }
            ReportInsights(result, feedback) { phase ->
                val destination = report.scenes.indexOfFirst { it.phase == phase }
                if (destination >= 0) {
                    index = destination
                    expanded = true
                }
            }
            if (!result.usesChecklist) Text("장면과 수치는 미리 준비한 예시예요.", style = MaterialTheme.typography.bodySmall, color = Muted)
        }
        Spacer(Modifier.height(16.dp))
        record?.result?.strideBook?.let { book ->
            Text("대표 보폭 · ${book.best.label}", style = MaterialTheme.typography.titleMedium, color = Ink)
            record.result.totalPassed?.let {
                Text("12개 중 ${it}개 충족", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(10.dp))
        }
        PhasePicker(report.scenes, index) { index = it }
        Spacer(Modifier.height(14.dp))
        SceneViewer(report.strideLabel, scene, onExpand = { expanded = true })
        if (record?.result?.usesChecklist == true) {
            Text("장면별 관절선", style = MaterialTheme.typography.labelLarge, color = Ink,
                modifier = Modifier.padding(top = 12.dp))
            FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                listOf("100% 초록" to 0xFF3A7955, "일부 충족 노랑" to 0xFFBE8B16, "0% 빨강" to 0xFFBA5249).forEach { (label, tint) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp).background(Color(tint), CircleShape))
                        Spacer(Modifier.width(5.dp))
                        Text(label, style = MaterialTheme.typography.bodySmall, color = Ink)
                    }
                }
            }
        }
        when (val evidence = scene.evidence) {
            is Evidence.Form -> {
                Spacer(Modifier.height(18.dp))
                if (record?.result?.usesChecklist == true) PhaseCaution(scene.phase)
                FormPanel(scene.phase, evidence, record?.result?.usesChecklist != true, selectedFeedback)
                record?.result?.measurements?.get(index)?.let { item ->
                    val timing = listOfNotNull(item.frame?.let { "프레임 $it" },
                        item.timeMs?.let { "영상 시점 ${formatSeconds(it)}" })
                    if (timing.isNotEmpty()) Text(timing.joinToString(" · "), Modifier.padding(top = 8.dp), color = Muted)
                }
            }
            is Evidence.Timing -> {
                LineLegend(evidence, Modifier.padding(top = 6.dp, bottom = 10.dp))
                TimingPanel(evidence)
            }
        }
        record?.result?.recommendations?.filter { it.phase == null && it.checks.isEmpty() }?.forEach { tip ->
            Spacer(Modifier.height(16.dp))
            SectionTitle(tip.title)
            tip.description?.let { Text(it, color = Muted) }
            tip.url?.let { url ->
                val handler = LocalUriHandler.current
                var failed by remember(url) { mutableStateOf(false) }
                TextButton(onClick = { failed = runCatching { handler.openUri(url) }.isFailure }) {
                    Text("추천 자료 열기")
                }
                if (failed) Text("링크를 열 수 없어요.", color = Muted)
            }
        }
        Text("본 결과는 참고용 자세 분석이며 의학적 진단이나 부상 위험 판정이 아닙니다.",
            Modifier.padding(top = 20.dp, bottom = 12.dp), style = MaterialTheme.typography.bodySmall, color = Muted)
    }
    if (expanded) ExpandedScene(report, scene, { index = it }, onClose = { expanded = false })
}

private val neutralFrame = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

private val Scene.frameFilter: ColorFilter?
    get() = if ((evidence as? Evidence.Form)?.illustrative == true) neutralFrame else null

@Composable
private fun SceneViewer(stride: String?, scene: Scene, onExpand: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().heightIn(min = 256.dp, max = 398.dp).aspectRatio(1.05f).clip(panelShape)
            .background(Night)
            .clickable(role = Role.Button, onClickLabel = "대표 장면 확대", onClick = onExpand),
    ) {
        ScenePicture(scene, Modifier.fillMaxSize())
        if (stride != null) {
            Box(Modifier.align(Alignment.TopStart).padding(10.dp)) { FrameLabel(stride) }
        }
        Box(Modifier.align(Alignment.TopEnd).padding(8.dp).size(34.dp)
            .background(Night.copy(alpha = 0.82f), CircleShape), contentAlignment = Alignment.Center) {
            Glyph(R.drawable.ic_expand, tint = Color.White, size = 17.dp)
        }
        (scene.evidence as? Evidence.Timing)?.let { timing ->
            Box(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
                FrameLabel(timing.timecode, numeric = true)
            }
        }
    }
}

@Composable
private fun LineLegend(evidence: Evidence, modifier: Modifier = Modifier, color: Color = Muted) {
    val text = when (evidence) {
        is Evidence.Timing -> "관절선 색으로 동작 단계를 구분해요."
        is Evidence.Form -> if (evidence.metric == "장면 점수") evidence.value
            else if (!evidence.hasColorLegend) evidence.rating.label
            else "${evidence.rating.label} · ${evidence.rating.lineColorName} 관절선"
    }
    Text(text, modifier, color = color, style = if (evidence is Evidence.Form)
        MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodySmall)
}

@Composable
private fun FrameLabel(text: String, numeric: Boolean = false) {
    Text(text, Modifier.background(Night.copy(alpha = 0.86f), RoundedCornerShape(6.dp))
        .padding(horizontal = 8.dp, vertical = 4.dp), color = Color.White,
        style = MaterialTheme.typography.labelSmall, fontFamily = if (numeric) mono else null)
}

@Composable
private fun PhasePicker(scenes: List<Scene>, index: Int, onSelect: (Int) -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    Column(Modifier.fillMaxWidth().selectableGroup(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        for (row in scenes.withIndex().chunked(if (scale > 1.2f) 2 else 4)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                for ((i, scene) in row) {
                    val selected = i == index
                    val shape = RoundedCornerShape(10.dp)
                    Column(
                        Modifier.weight(1f).clip(shape).background(if (selected) Mist else Color.White)
                            .border(if (selected) 2.dp else 1.dp, if (selected) primary else Line, shape)
                            .selectable(selected, role = Role.Tab, onClick = { onSelect(i) }).padding(4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        ScenePicture(scene, Modifier.fillMaxWidth().height(45.dp).clip(RoundedCornerShape(6.dp)),
                            thumbnail = true)
                        Text(scene.phase.label, Modifier.padding(vertical = 3.dp),
                            color = if (selected) primary else Muted, style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                        (scene.evidence as? Evidence.Form)?.let { form ->
                            val checks = if (form.illustrative) emptyList() else checklist(form.note)
                            Text(if (checks.isEmpty()) form.rating.label else "${checks.count { it.passed }}/3 충족", color = form.rating.textColor, textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

private val FormRating.textColor: Color
    get() = when (this) {
        FormRating.GOOD -> Color(0xFF395D49)
        FormRating.IMPROVE -> Color(0xFF844A38)
        FormRating.UNKNOWN -> Muted
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FormPanel(phase: Phase, form: Evidence.Form, demo: Boolean, feedback: Feedback?) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle("${phase.label} 측정 결과")
        if (demo || checklist(form.note).isEmpty()) LineLegend(form, Modifier.align(Alignment.CenterVertically), color = form.rating.textColor)
    }
    Spacer(Modifier.height(11.dp))
    val checks = if (demo) emptyList() else checklist(form.note)
    if (checks.isNotEmpty()) {
        ChecklistPanel(checks, form.value, feedback)
        return
    }
    Column(Modifier.fillMaxWidth().lightPanel().padding(16.dp)) {
        Text(if (demo) form.metric else "이 장면의 체크 항목 충족률", style = MaterialTheme.typography.labelMedium, color = Muted)
        Spacer(Modifier.height(2.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(form.value, style = MaterialTheme.typography.headlineMedium, fontFamily = mono,
                fontWeight = FontWeight.Bold, color = Ink)
            form.reference?.let { reference ->
                Text(if (demo) "예시 기준 $reference" else "기준 $reference", style = MaterialTheme.typography.labelLarge, color = Muted)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(form.note, style = MaterialTheme.typography.bodyMedium, color = Ink)
    }
}

@Composable
private fun TimingPanel(timing: Evidence.Timing) {
    SectionTitle("장면 정보")
    Spacer(Modifier.height(11.dp))
    Column(Modifier.fillMaxWidth().lightPanel().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("영상 시점", style = MaterialTheme.typography.labelMedium, color = Muted)
                Text(timing.timecode, fontFamily = mono, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
            Column(Modifier.weight(1f)) {
                Text("대표 프레임", style = MaterialTheme.typography.labelMedium, color = Muted)
                Text("${timing.frame}", fontFamily = mono, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
            }
        }
        timing.candidateFrames?.let { frames ->
            Spacer(Modifier.height(11.dp))
            HorizontalDivider(color = Line)
            Spacer(Modifier.height(10.dp))
            Text("발이 처음 닿는 시점은 ${frames.first}~${frames.last}번 프레임 사이로 추정돼요.",
                color = Ink, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun ExpandedScene(report: SampleReport, scene: Scene, onSelect: (Int) -> Unit, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Night).safeDrawingPadding().padding(horizontal = 14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("${report.title} · ${scene.phase.label}", Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium, color = Color.White)
                IconButton(onClick = onClose) { Glyph(R.drawable.ic_close, "확대 닫기", Color.White) }
            }
            var scale by remember(scene) { mutableFloatStateOf(1f) }
            var x by remember(scene) { mutableFloatStateOf(0f) }
            var y by remember(scene) { mutableFloatStateOf(0f) }
            Box(Modifier.fillMaxWidth().weight(1f).clipToBounds().pointerInput(scene) {
                detectTransformGestures { center, pan, zoom, _ ->
                    val next = (scale * zoom).coerceIn(1f, 3f)
                    val ratio = next / scale
                    val dx = size.width * (next - 1) / 2
                    val dy = size.height * (next - 1) / 2
                    x = (x * ratio + (center.x - size.width / 2f) * (1 - ratio) + pan.x).coerceIn(-dx, dx)
                    y = (y * ratio + (center.y - size.height / 2f) * (1 - ratio) + pan.y).coerceIn(-dy, dy)
                    scale = next
                }
            }) {
                ScenePicture(scene, Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = x
                    translationY = y
                }, expanded = true)
            }
            (scene.evidence as? Evidence.Timing)?.let { timing ->
                Text(listOfNotNull(report.strideLabel, timing.timecode).joinToString(" · "),
                    Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp),
                    color = Color.White, style = MaterialTheme.typography.bodySmall)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                report.scenes.forEachIndexed { i, item ->
                    TextButton(onClick = { onSelect(i) }, contentPadding = PaddingValues(6.dp)) {
                        Text(item.phase.label, color = if (item == scene) Color.White else Color(0xFFACBDC4),
                            fontWeight = if (item == scene) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
            TextButton(onClick = { scale = if (scale == 1f) 2f else 1f; x = 0f; y = 0f },
                modifier = Modifier.align(Alignment.CenterHorizontally)) {
                Text(if (scale == 1f) "2배 확대" else "원래 크기", color = Color.White)
            }
            LineLegend(scene.evidence, Modifier.align(Alignment.CenterHorizontally).padding(top = 2.dp, bottom = 12.dp),
                color = Color.White)
        }
    }
}

@Composable
internal fun ReportsSheet(selectedId: String?, onSelect: (SampleReport) -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
        .padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
        SectionTitle("예시 리포트 선택")
        Spacer(Modifier.height(9.dp))
        val example = rememberIllustration().first
        ReportRow(example, selected = example.id == selectedId) { onSelect(example) }
        HorizontalDivider(color = Line)
        val form = SampleReports.form
        ReportRow(form, selected = form.id == selectedId) { onSelect(form) }
        HorizontalDivider(color = Line)
        Spacer(Modifier.height(14.dp))
        PhaseReportList(selectedId, onSelect)
    }
}

internal fun formatSeconds(ms: Long): String =
    String.format(Locale.ROOT, "%.2f초", ms / 1000.0)

// Only the current report retains decoded frames. Cache sizes include the bitmap allocation.
internal class PictureCache(
    maxBytes: Int = minOf(Runtime.getRuntime().maxMemory() / 8, 32L * 1024 * 1024).toInt(),
) {
    private data class Key(val path: String, val limit: Int)
    private val entries = object : LruCache<Key, Bitmap>(maxBytes) {
        override fun sizeOf(key: Key, value: Bitmap) = value.allocationByteCount
    }

    fun get(path: String, limit: Int) = entries.get(Key(path, limit))

    fun load(path: String, limit: Int): Bitmap? {
        get(path, limit)?.let { return it }
        val decoded = readPicture(path, limit) ?: return null
        if (decoded.allocationByteCount <= entries.maxSize()) entries.put(Key(path, limit), decoded)
        return decoded
    }
}

private val LocalPictures = staticCompositionLocalOf<PictureCache?> { null }

private fun readPicture(path: String, limit: Int): Bitmap? {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true; inSampleSize = 1 }
    BitmapFactory.decodeFile(path, options)
    if (options.outWidth <= 0 || options.outHeight <= 0) return null
    val side = maxOf(options.outWidth, options.outHeight)
    while (side / options.inSampleSize > limit) {
        options.inSampleSize = options.inSampleSize * 2
    }
    options.inJustDecodeBounds = false
    return BitmapFactory.decodeFile(path, options)
}

@Composable
internal fun ScenePicture(scene: Scene, modifier: Modifier, thumbnail: Boolean = false, expanded: Boolean = false) =
    key(scene.image, thumbnail, expanded) {
        var loading by remember { mutableStateOf(scene.image is SceneImage.LocalFile) }
        val painter = when (val image = scene.image) {
            is SceneImage.Resource -> painterResource(image.resId)
            is SceneImage.LocalFile -> {
                val limit = if (thumbnail) 320 else if (expanded) 2560 else 1280
                val cache = LocalPictures.current ?: remember { PictureCache() }
                val bitmap by produceState(cache.get(image.path, limit), image, limit, cache) {
                    if (value == null) {
                        value = withContext(Dispatchers.IO) { cache.load(image.path, limit) }
                    }
                    loading = false
                }
                remember(bitmap) { bitmap?.let { BitmapPainter(it.asImageBitmap()) } }
            }
            SceneImage.Missing, SceneImage.Diagram -> null
        }
        if (scene.image == SceneImage.Diagram) {
            val evidence = scene.evidence as Evidence.Form
            val tint = when {
                evidence.rating == FormRating.UNKNOWN -> Color.LightGray
                evidence.rating == FormRating.GOOD -> Color(0xFF75C991)
                evidence.value == "0점" -> Color(0xFFEE8677)
                else -> Color(0xFFEFC254)
            }
            IllustratedPose(scene.phase, tint, modifier, evidence.rating == FormRating.IMPROVE)
        } else if (painter != null) {
            Image(painter, if (thumbnail) null else "${scene.phase.label} 대표 장면", modifier,
                contentScale = if (thumbnail) ContentScale.Crop else ContentScale.Fit,
                alignment = if (thumbnail) androidx.compose.ui.BiasAlignment(0f, .38f) else Alignment.Center,
                colorFilter = scene.frameFilter)
        } else {
            Box(modifier.background(Night), contentAlignment = Alignment.Center) {
                if (!loading) Text(if (thumbnail) "—" else "장면 이미지를 불러올 수 없어요.",
                    color = Color.White, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
