# 분석 결과 읽기

작업 상태가 `COMPLETED`이면 결과의 `schema`가 2인지, `job_id`가 요청한 작업과 같은지 확인합니다. 실제 분석은 `source=live`, 모의 분석은 `source=demo`로 구분합니다. 모의 분석에는 예시 A를 사용합니다.

| 실제 분석의 quality_gate.status | 앱에서 보여 줄 내용 |
| --- | --- |
| `pass` | 대표 보폭 점수와 단계별 체크 결과, 장면 이미지 |
| `hold` | `quality_gate.reason`에 따른 안내. 점수와 이미지가 없습니다. |

## 판독 가능한 경우

[live_job.py](../live_job.py)는 `best_id`로 선택한 보폭의 `set_score`를 `score`에 담습니다. `strides`는 분석 결과에 포함된 보폭 수입니다. `phases`와 `images`의 키는 착지부터 순서대로 `landing`, `braking`, `propulsion`, `recovery`입니다. 이미지는 Base64로 인코딩된 JPEG입니다.

각 단계에는 프레임 번호(`frame`), 시점(`time_ms`), 체크 충족률(`value`, %), 판정(`rating`), 근거(`note`)가 담깁니다. 세 항목이 모두 충족되면 `GOOD`, 하나라도 확인이 필요하면 `IMPROVE`입니다. 항목이 빠졌거나 판정할 수 없는 항목이 있으면 `UNKNOWN`입니다.

## 판독이 보류된 경우

예를 들어 20fps 미만은 `VIDEO_FPS_TOO_LOW`, 연속 달리기 구간이 3초 미만이면 `VIDEO_TOO_SHORT`가 반환될 수 있습니다. 프레임 속도를 먼저 확인합니다. 관절이 충분히 보이지 않으면 `LOW_VISIBILITY`, 유효한 보폭을 찾지 못하면 `NO_VALID_STRIDE`가 반환될 수 있습니다. 앱은 [분석 결과 파서](../../RunScope-Kotlin/android/app/src/main/java/app/runscope/mobile/data/AnalysisResult.kt)에서 보류 사유를 안내로 변환합니다.
