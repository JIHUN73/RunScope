package app.runscope.mobile.data

internal enum class Step(val label: String) {
    DISCOVER("영상 준비 중"), POSE("관절 추적 중"), ANALYZE("보폭과 자세 분석 중"), SAVE("결과 저장 중")
}

internal enum class Recovery { PICK, GUIDE, RETRY }

internal enum class AnalysisErrorCode(val message: String, val recovery: Recovery = Recovery.PICK) {
    VIDEO_CORRUPTED("영상이 손상되었거나 재생할 수 없어요. 다른 영상을 선택해 주세요."),
    VIDEO_TOO_SHORT("영상이 너무 짧아요. 3초 이상 달리는 영상을 선택해 주세요."),
    VIDEO_FPS_TOO_LOW("영상의 프레임 속도가 낮아요. 20fps 이상의 영상을 선택해 주세요."),
    VIDEO_TOO_LONG("영상이 너무 길어요. 필요한 구간만 잘라 주세요."),
    VIDEO_TOO_LARGE("영상 용량이 너무 커요. 용량을 줄여 다시 선택해 주세요."),
    UNSUPPORTED_FORMAT("지원하지 않는 영상 형식이에요. 다른 영상을 선택해 주세요."),
    LOW_VISIBILITY("관절을 충분히 인식하지 못했어요. 하체와 양발이 화면에 선명하게 보이도록 다시 촬영해 주세요.", Recovery.GUIDE),
    FEET_OCCLUDED("발이 가려져 있어요. 발끝까지 보이도록 촬영해 주세요.", Recovery.GUIDE),
    NO_RUNNER_DETECTED("달리는 사람을 찾지 못했어요. 촬영 위치를 확인해 주세요.", Recovery.GUIDE),
    NO_VALID_STRIDE("분석할 수 있는 연속 보폭을 찾지 못했어요. 일정한 속도로 달리는 측면 영상을 다시 촬영해 주세요.", Recovery.GUIDE),
    INVALID_SPEED("트레드밀 속도를 0 초과 40 이하로 입력해 주세요."),
    ANALYSIS_FAILED("이 기기에서 분석을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.", Recovery.RETRY),
    STORAGE_ERROR("결과를 저장하지 못했어요. 기기 저장 공간을 확인해 주세요.", Recovery.RETRY),
    UNKNOWN("분석을 완료하지 못했어요. 다시 시도해 주세요.", Recovery.RETRY)
}

internal class AnalysisFailure(val code: AnalysisErrorCode, val detail: String? = null) : Exception(detail ?: code.message)

internal data class AnalysisRequest(
    val video: VideoInfo,
    val speedKmh: Double? = null,
    val inclinePct: Double? = null,
)

internal data class AnalysisPayload(
    val rawJson: String,
    val result: AnalysisResult,
    val phaseImages: Map<Phase, ByteArray> = emptyMap(),
    val remoteCleared: Boolean = false,
    val strideImages: Map<String, ByteArray> = emptyMap(),
)

internal enum class RemoteDeleteResult { DELETED, NOT_FOUND, PENDING }

internal interface AnalysisClient {
    val isDemo: Boolean
    suspend fun analyze(request: AnalysisRequest, onProgress: (Step, Float?) -> Unit): AnalysisPayload
    // Only a confirmed deletion or an already absent job clears the durable queue.
    suspend fun deleteRemote(jobId: String): RemoteDeleteResult = RemoteDeleteResult.PENDING
}
