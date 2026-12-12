package app.runscope.mobile.data

import androidx.annotation.DrawableRes
import app.runscope.mobile.R
import java.util.Locale

enum class Phase(val label: String) {
    LANDING("착지"), BRAKING("제동"), PROPULSION("추진"), RECOVERY("회복")
}

enum class FormRating(val label: String, val lineColorName: String) {
    GOOD("양호", "초록색"), IMPROVE("개선 권장", "빨간색"), UNKNOWN("판정 보류", "회색")
}

sealed interface Evidence {
    data class Timing(
        val frame: Int,
        val timeMs: Int,
        val candidateFrames: IntRange? = null,
    ) : Evidence {
        val timecode: String
            get() = String.format(Locale.ROOT, "%02d:%02d.%03d", timeMs / 60_000, timeMs / 1_000 % 60, timeMs % 1_000)
    }

    data class Form(
        val rating: FormRating,
        val metric: String,
        val value: String,
        val note: String,
        val reference: String? = null,
        val illustrative: Boolean = false,
        val hasColorLegend: Boolean = true,
    ) : Evidence
}

sealed interface SceneImage {
    data class Resource(@DrawableRes val resId: Int) : SceneImage
    data class LocalFile(val path: String) : SceneImage
    data object Diagram : SceneImage
    data object Missing : SceneImage
}

data class Scene(
    val phase: Phase,
    val image: SceneImage,
    val evidence: Evidence,
)

data class SampleReport(
    val id: String,
    val title: String,
    val subtitle: String,
    val strideLabel: String? = null,
    val scenes: List<Scene>,
)

// The two timing boards and the form feedback board are three separate notebook outputs.
object SampleReports {
    val form = SampleReport(
        id = "form",
        title = "러닝 자세 피드백",
        subtitle = "31보폭의 단계별 측정 결과",
        scenes = listOf(
            Scene(Phase.LANDING, SceneImage.Resource(R.drawable.form_landing), Evidence.Form(
                FormRating.IMPROVE, "정강이와 수직선 사이 각도가 8° 이내인 보폭 비율", "74%",
                "8° 이내인 보폭이 80%에 못 미쳤어요. 기울기 중앙값은 4.5°로 기준(5° 이하)을 충족했어요.",
                reference = "80% 이상",
            )),
            Scene(Phase.BRAKING, SceneImage.Resource(R.drawable.form_braking), Evidence.Form(
                FormRating.GOOD, "무릎이 가장 많이 굽혀진 각도의 중앙값", "57.5°",
                "31보폭 각각에서 발을 디딘 쪽 무릎의 각도를 쟀어요.",
                reference = "40° 이상",
            )),
            Scene(Phase.PROPULSION, SceneImage.Resource(R.drawable.form_propulsion), Evidence.Form(
                FormRating.UNKNOWN, "고관절이 펴진 정도(간접 지표)", "7.5°",
                "31보폭에서 구한 중앙값이에요. 속도와 개인차를 반영한 기준이 없어 판정을 보류했어요.",
            )),
            Scene(Phase.RECOVERY, SceneImage.Resource(R.drawable.form_recovery), Evidence.Form(
                FormRating.UNKNOWN, "이 장면에서 무릎이 굽혀진 각도", "60.7°",
                "이 예시에는 측면 영상으로 회복 자세를 평가할 기준이 없어 각도만 표시해요.",
            )),
        ),
    )

    val runA = SampleReport(
        id = "test2",
        title = "측면 러닝 01",
        subtitle = "영상에서 찾은 보폭 89개 · 30.09 fps",
        strideLabel = "대표 보폭 T007",
        scenes = listOf(
            Scene(Phase.LANDING, SceneImage.Resource(R.drawable.run_a_landing), Evidence.Timing(74, 2460, 73..75)),
            Scene(Phase.BRAKING, SceneImage.Resource(R.drawable.run_a_braking), Evidence.Timing(77, 2559)),
            Scene(Phase.PROPULSION, SceneImage.Resource(R.drawable.run_a_propulsion), Evidence.Timing(81, 2692)),
            Scene(Phase.RECOVERY, SceneImage.Resource(R.drawable.run_a_recovery), Evidence.Timing(90, 2992)),
        ),
    )

    val runB = SampleReport(
        id = "test3",
        title = "측면 러닝 02",
        subtitle = "영상에서 찾은 보폭 91개 · 30.11 fps",
        strideLabel = "대표 보폭 T046",
        scenes = listOf(
            Scene(Phase.LANDING, SceneImage.Resource(R.drawable.run_b_landing), Evidence.Timing(492, 16340, 491..493)),
            Scene(Phase.BRAKING, SceneImage.Resource(R.drawable.run_b_braking), Evidence.Timing(495, 16439)),
            Scene(Phase.PROPULSION, SceneImage.Resource(R.drawable.run_b_propulsion), Evidence.Timing(498, 16539)),
            Scene(Phase.RECOVERY, SceneImage.Resource(R.drawable.run_b_recovery), Evidence.Timing(506, 16805)),
        ),
    )

    val phaseReports = listOf(runA, runB)
    val all = listOf(form) + phaseReports
    fun find(id: String?) = all.firstOrNull { it.id == id } ?: form
}
