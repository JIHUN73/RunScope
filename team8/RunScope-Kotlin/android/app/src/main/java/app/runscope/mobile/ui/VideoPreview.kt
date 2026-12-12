package app.runscope.mobile.ui

import android.text.format.Formatter
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import app.runscope.mobile.data.VideoInfo
import kotlinx.coroutines.delay
import java.util.Locale

private fun playbackTime(ms: Long) = ms.coerceAtLeast(0L).let { String.format(Locale.ROOT, "%d:%02d", it / 60000, it / 1000 % 60) }

@Composable
internal fun VideoPreview(video: VideoInfo, onError: () -> Unit) = key(video.uri) {
    val context = LocalContext.current
    var view by remember { mutableStateOf<VideoView?>(null) }
    var ready by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var position by rememberSaveable { mutableIntStateOf(0) }
    var dragging by remember { mutableStateOf(false) }
    LifecycleStartEffect(video.uri) {
        onStopOrDispose {
            view?.pause()
            playing = false
        }
    }
    LaunchedEffect(playing, dragging) {
        while (playing && !dragging) {
            position = view?.currentPosition?.coerceAtLeast(0) ?: 0
            delay(250)
        }
    }
    Column(Modifier.fillMaxWidth().lightPanel()) {
        Box(Modifier.fillMaxWidth().height(194.dp).background(Night), contentAlignment = Alignment.Center) {
            if (error) {
                Text("이 기기에서 미리보기를 재생할 수 없어요.", color = Color.White,
                    modifier = Modifier.padding(16.dp))
            } else {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        VideoView(ctx).apply {
                            view = this
                            setOnPreparedListener { player ->
                                player.setVolume(0f, 0f)
                                ready = true
                                seekTo(position.coerceAtLeast(1))
                            }
                            setOnCompletionListener {
                                playing = false
                                position = 0
                                seekTo(1)
                            }
                            setOnErrorListener { _, _, _ ->
                                ready = false
                                playing = false
                                error = true
                                onError()
                                true
                            }
                            setVideoURI(video.uri)
                        }
                    },
                    onRelease = { it.stopPlayback(); view = null },
                )
            }
        }
        if (!error) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(enabled = ready, onClick = {
                    if (playing) view?.pause() else view?.start()
                    playing = !playing
                }) { Text(if (playing) "일시정지" else "재생") }
                Slider(
                    modifier = Modifier.weight(1f), enabled = ready,
                    colors = SliderDefaults.colors(inactiveTrackColor = Mist),
                    value = position.toFloat().coerceIn(0f, video.durationMs.toFloat().coerceAtLeast(1f)),
                    valueRange = 0f..video.durationMs.toFloat().coerceAtLeast(1f),
                    onValueChange = { dragging = true; position = it.toInt() },
                    onValueChangeFinished = { view?.seekTo(position); dragging = false },
                )
                Text(playbackTime(position.toLong()) + " / " + playbackTime(video.durationMs),
                    Modifier.padding(horizontal = 8.dp), style = MaterialTheme.typography.labelSmall, color = Muted)
            }
        }
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(video.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            val fileSize = video.bytes?.let { Formatter.formatFileSize(context, it) } ?: "용량 확인 불가"
            Text("${video.length} · ${video.resolution} · ${video.frameRate} · $fileSize",
                style = MaterialTheme.typography.bodySmall, color = Muted)
        }
    }
}
