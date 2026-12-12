package app.runscope.mobile.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal enum class Step(val label: String) {
    DISCOVER("PC 연결 확인 중"), UPLOAD("영상 전송 중"), ANALYZE("자세 분석 중"), SAVE("결과 저장 중")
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
    JOB_EXPIRED("PC에 이전 분석 결과가 남아 있지 않아요. 영상을 다시 선택해 분석해 주세요."),
    PC_NOT_FOUND("선택한 연결 방식과 PC 실행기를 확인해 주세요.", Recovery.RETRY),
    NETWORK_ERROR("PC와 연결이 끊겼어요. 같은 PC에 다시 연결해 주세요.", Recovery.RETRY),
    SESSION_CHANGED("이전에 분석을 시작한 PC 연결이 필요해요. 실행기를 종료했다면 중단된 분석을 삭제하고 새로 시작하세요.", Recovery.RETRY),
    SERVER_ERROR("서버와 연결할 수 없어요. 잠시 후 다시 시도해 주세요.", Recovery.RETRY),
    INVALID_SPEED("트레드밀 속도를 0 초과 40 이하로 입력해 주세요."),
    ANALYSIS_FAILED("서버에서 분석을 완료하지 못했어요. 잠시 후 다시 시도해 주세요.", Recovery.RETRY),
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

internal enum class Scenario(val label: String) {
    A("예시 A"), B("예시 B"), QUALITY("영상 품질 부족"), SERVER("서버 오류")
}

internal interface DemoControls {
    val scenario: MutableStateFlow<Scenario>
}

internal class DemoClient(private val context: Context) : AnalysisClient, DemoControls {
    override val isDemo = true
    override val scenario = MutableStateFlow(Scenario.A)

    // These four drawable-nodpi files are encoded WebP, not XML. Preserve the original bytes.
    @android.annotation.SuppressLint("ResourceType")
    private fun readWebp(res: SceneImage.Resource) =
        context.resources.openRawResource(res.resId).use { it.readBytes() }

    override suspend fun analyze(request: AnalysisRequest, onProgress: (Step, Float?) -> Unit): AnalysisPayload {
        val selection = scenario.value
        onProgress(Step.UPLOAD, 0f)
        withContext(Dispatchers.IO) { verifyFrame(context, request.video.uri) }
        for (i in 1..5) {
            delay(170)
            onProgress(Step.UPLOAD, i / 5f)
        }
        if (selection == Scenario.SERVER) throw AnalysisFailure(AnalysisErrorCode.SERVER_ERROR)
        onProgress(Step.ANALYZE, null)
        delay(1250)
        if (selection == Scenario.QUALITY) throw AnalysisFailure(AnalysisErrorCode.FEET_OCCLUDED)
        val asset = if (selection == Scenario.B) "example_b.json" else "example_a.json"
        return withContext(Dispatchers.IO) {
            val json = context.assets.open(asset).bufferedReader().use { it.readText() }
            val frames = SampleReports.form.scenes.associate { scene ->
                val res = scene.image as SceneImage.Resource
                scene.phase to readWebp(res)
            }
            AnalysisPayload(json, parseResult(json), frames)
        }
    }
}
