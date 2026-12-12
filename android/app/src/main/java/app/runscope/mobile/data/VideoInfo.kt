package app.runscope.mobile.data

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import java.util.Locale

internal data class VideoInfo(
    val uri: Uri,
    val name: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fps: Double?,
    val bytes: Long?,
) {
    val resolution get() = "$width × $height"
    val frameRate get() = fps?.let { String.format(Locale.ROOT, "%.2f fps", it) } ?: "확인 불가"
    val length get() = String.format(Locale.ROOT, "%.1f초", durationMs / 1000.0)
}

internal fun readVideo(context: Context, uri: Uri): VideoInfo {
    val resolver = context.contentResolver
    var name = "선택한 영상"
    var bytes: Long? = null
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use {
        if (it.moveToFirst()) {
            name = it.getString(0)?.takeIf(String::isNotBlank) ?: name
            if (!it.isNull(1)) bytes = it.getLong(1)
        }
    }
    if ((bytes ?: -1L) < 0) {
        bytes = resolver.openFileDescriptor(uri, "r")?.use { it.statSize.takeIf { size -> size >= 0 } }
    }
    val reader = MediaMetadataRetriever()
    try {
        reader.setDataSource(context, uri)
        fun metadata(key: Int) = reader.extractMetadata(key)?.toLongOrNull() ?: 0L
        val duration = metadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
        val width = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH).toInt()
        val height = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT).toInt()
        val rotation = metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
        require(duration > 0 && width > 0 && height > 0 && bytes != 0L)
        reader.checkFrame()
        val rotated = rotation == 90L || rotation == 270L
        val frames = if (android.os.Build.VERSION.SDK_INT >= 28)
            metadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT) else 0L
        val fps = if (frames > 0) frames * 1000.0 / duration else trackFrameRate(context, uri)
        return VideoInfo(uri, name, duration, if (rotated) height else width,
            if (rotated) width else height, fps, bytes)
    } finally {
        reader.release()
    }
}

private fun trackFrameRate(context: Context, uri: Uri): Double? {
    val extractor = MediaExtractor()
    return try {
        extractor.setDataSource(context, uri, null)
        val format = (0 until extractor.trackCount).map(extractor::getTrackFormat).firstOrNull {
            it.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
        }
        format?.getInteger(MediaFormat.KEY_FRAME_RATE)?.takeIf { it > 0 }?.toDouble()
    } catch (_: Exception) {
        null
    } finally {
        extractor.release()
    }
}

private fun MediaMetadataRetriever.checkFrame() {
    val frame = getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        ?: throw AnalysisFailure(AnalysisErrorCode.VIDEO_CORRUPTED)
    frame.recycle()
}

internal fun verifyFrame(context: Context, uri: Uri) {
    val reader = MediaMetadataRetriever()
    try {
        reader.setDataSource(context, uri)
        reader.checkFrame()
    } catch (_: Exception) {
        throw AnalysisFailure(AnalysisErrorCode.VIDEO_CORRUPTED)
    } finally {
        reader.release()
    }
}

internal data class UploadPolicy(
    val recommendedDurationMs: LongRange = 10_000L..15_000L,
    val minDurationMs: Long? = null,
    val maxDurationMs: Long? = null,
    val maxBytes: Long? = null,
    val minFps: Double? = null,
)

internal data class Validation(val softWarnings: List<String>, val hardErrors: List<AnalysisErrorCode>)

internal val usbPolicy = UploadPolicy(10_000L..15_000L, minDurationMs = 3_000,
    maxBytes = 50L * 1024 * 1024, minFps = 20.0)

internal fun parseSpeed(text: String): Double? =
    text.trim().replace(",", ".").toDoubleOrNull()?.takeIf { it > 0 && it <= 40 }

internal fun validateVideo(video: VideoInfo, policy: UploadPolicy): Validation {
    val base = validateVideo(video.durationMs, video.bytes, policy)
    if (policy.minFps != null && video.fps != null && video.fps < policy.minFps - 0.01)
        return base.copy(hardErrors = base.hardErrors + AnalysisErrorCode.VIDEO_FPS_TOO_LOW)
    return base
}

internal fun validateVideo(durationMs: Long, bytes: Long?, policy: UploadPolicy): Validation {
    val errors = buildList {
        if (durationMs <= 0 || bytes == 0L) add(AnalysisErrorCode.VIDEO_CORRUPTED)
        if (policy.minDurationMs != null && durationMs < policy.minDurationMs) add(AnalysisErrorCode.VIDEO_TOO_SHORT)
        if (policy.maxDurationMs != null && durationMs > policy.maxDurationMs) add(AnalysisErrorCode.VIDEO_TOO_LONG)
        if (policy.maxBytes != null && bytes != null && bytes > policy.maxBytes) add(AnalysisErrorCode.VIDEO_TOO_LARGE)
    }
    val range = policy.recommendedDurationMs
    val warnings = if (errors.isNotEmpty() || durationMs in range) emptyList()
    else if (policy.minFps != null && durationMs > range.last) listOf("처음 15초만 분석해요.")
    else
        listOf("권장 촬영 시간은 ${range.first / 1000}~${range.last / 1000}초예요.")
    return Validation(warnings, errors)
}
