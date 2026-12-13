# Twente 109보폭 평가와 공개 자료 검산

[앱 성능표](../../../docs/review/validation.md) · [지표의 의미](../../../RESEARCH.md) · [원자료 출처](../../../THIRD_PARTY.md)

## 1. 저장소만으로 할 수 있는 검산

저장소 최상위에서 Python 3.13으로 실행합니다. 외부 패키지, 앱 설치, 영상, 네트워크가 필요하지 않습니다. Windows는 `python3`을 `py -3.13`으로 바꿉니다.

```sh
python3 research/work/app30_reference109/compare_test_one_frame.py
```

| 공개 입력 | 확인 방법 | 기대 결과 |
| --- | --- | --- |
| [초기 관절각 실험의 혼동행렬](../../model_v1/reports/test_confusion_matrix.csv) | 각 단계 F1을 `2 × 대각 원소 / (행 합 + 열 합)`으로 계산한 뒤 평균 | Reznick 28,623프레임의 Macro F1 **0.9585** |
| [분석 요약](../../../docs/review/analysis-example.json)과 [실행 기록](../../../docs/review/runtime-results.csv) | 12개 판정에서 대표 점수를 계산하고 반복 결과, 실행 시간 중앙값, 보류 사유 확인 | 10/12 충족, 83.3점. A 16.984초, B 16.854초 |
| [모델별 CSV](../../../docs/review/model-results.csv), [기존 평가 기록](../../docs/team-wiki/Evaluation.md), [검증표](../../../docs/review/validation.md) | 8개 모델 행, 착지 적중 수가 정수일 조건, 허용 오차 변경에 따른 혼합 F1 차이와 v2의 결합 규칙 대조 | 앱 착지 F1 **0.5253**, 혼합 F1 **0.7440**(주 평가)·**0.8246**(보조 평가) |

마지막 행은 공개된 반올림 값과 채점 조건 사이의 정합성을 확인합니다. 세 표는 같은 연구 기록에서 왔습니다. 원본 예측의 정확도와 정답을 독립적으로 검증하려면 아래 중간 자료가 필요합니다. 검산 오류나 필수 입력 누락 시 명령은 0이 아닌 종료 코드를 반환합니다.

검산과 미검출 처리에 대한 단위 테스트는 `python3 -m unittest discover -s research/work/app30_reference109`로 실행합니다.

## 2. 보폭별 자료로 재채점하기

이하 명령은 저장소 최상위에서 실행합니다. 분석 패키지가 설치된 Python 3.13 환경을 사용합니다. 환경을 새로 만드는 경우 아래 순서로 준비합니다.

```sh
python3.13 -m venv .venv
. .venv/bin/activate
python -m pip install -r pc/runtime/RunScope-Python/requirements.txt
```

Windows 명령 프롬프트에서는 처음 두 줄을 `py -3.13 -m venv .venv`와 `.venv\Scripts\activate.bat`로 바꿉니다.

이 문서에서 `private/`는 `research/work/app30_reference109/private/`입니다. 원본과 생성 파일은 Git 추적에서 제외됩니다. 필요한 입력을 보유한 단계에서 시작하세요.

| 보유한 입력 | 실행할 단계 |
| --- | --- |
| 보폭 오차와 프레임 예측 | `private/results/`에 아래 두 파일을 두고 **재채점** 실행 |
| 네 시행의 추론 JSON과 정답 자료 | **보폭 연결** 후 **재채점** 실행 |
| Twente 고정 구간 영상과 정답 자료 | **영상 추론 → 보폭 연결 → 재채점** 순으로 실행 |

### 영상 추론

`private/videos/`에 원본 33 Hz의 10초 이상 22초 미만 구간 네 편을 준비합니다. 파일명은 `Subj04_run81_side_10s_to_22s.mp4`, `Subj04_run99_side_10s_to_22s.mp4`, `Subj11_run63_side_10s_to_22s.mp4`, `Subj11_run81_side_10s_to_22s.mp4`입니다. 프레임을 잘라낼 때 원본 33 Hz와 프레임 순서를 유지하세요. 영상이 다른 폴더에 있다면 마지막 명령에 `--videos 폴더경로`를 추가하세요.

```sh
python prepare.py
python prepare.py --check
python research/work/app30_reference109/infer.py --check
python research/work/app30_reference109/infer.py
```

`infer.py --check`는 영상 없이 [PC 분석 모듈](../../../pc/runtime/RunScope-Python/mobile/analyze.py)의 로드와 모델 파일 유무를 확인합니다. 실제 추론 시 실행 번호를 10으로 나눈 속도(km/h)를 사용합니다. `private/results/`에 `Subj04_81.json` 등의 파일 네 개가 생성되며 보폭 시간축, 단계 배열, 원본 프레임 대응을 담습니다. 장면 사진은 저장하지 않습니다.

### 보폭 연결

`private/reference/`에 [기존 비교 실험](../../experiments/twente_reference_109_baselines/compare.py)의 `landing_events.csv`와 `frame_predictions.csv.gz`가 필요합니다. 두 파일 모두 `model=twente_hybrid`에 해당하는 행을 사용합니다. 공통 보폭 키는 `subject, run, side, candidate_frame`입니다. 착지 자료에는 `force_ic_video_s, signed_error_ms`, 프레임 자료에는 `native_video_time_s, truth, prediction`이 필요합니다.

```sh
python research/work/app30_reference109/score.py
```

시행과 발이 같은 후보끼리 시간 차이 0.14초 이내에서 일대일로 연결합니다. 앱의 30 Hz 격자를 33 Hz 원본 프레임에 대응시킵니다. 연결되지 않은 보폭은 프레임 출력 0으로 보존합니다.

### 재채점

`private/results/stride_details.csv`에는 공통 키와 `app_id, app_err_ms`가, `private/results/paired_frames.csv.gz`에는 공통 키와 `native_video_time_s, truth, app`이 필요합니다. 04번 59보폭, 11번 50보폭, 총 2,661프레임으로 구성된 기존 평가 조건을 사용합니다.

```sh
python research/work/app30_reference109/compare_test_one_frame.py --rescore
```

착지 오차는 원본 프레임 기준 ±1프레임과 ±2프레임으로 각각 채점합니다. 착지 이벤트 F1은 `2 × 적중 수 / (정답 수 + 예측 수)`입니다. 앱은 미검출 1건을 포함해 정답 109개와 예측 108개를 사용합니다. 혼합 F1은 착지 이벤트 F1과 제동·추진·회복 프레임 F1의 평균입니다. 출력 CSV의 `strict`는 네 단계 모두 프레임 단위로 계산한 Macro F1입니다.

- 앱 단독 결과는 `private/results/comparison_app.csv`에 기록됩니다.
- `private/reference/pooled_109_landing_bands.csv`가 있으면 [기준 모델 6개의 집계](../../experiments/twente_reference_109_baselines/plot_landing_bands.py)를 이용합니다. 연구용 v2는 시간 규칙의 착지 이벤트와 기존 33 Hz 혼합 모델의 나머지 세 단계를 결합합니다. 이때 앱까지 8개 모델 결과를 `private/results/comparison_8_models.csv`와 PNG에 기록합니다.
- 공개표와 소수점 넷째 자리까지 비교합니다. 차이가 나면 해당 모델을 표시하고 실패 상태로 종료합니다. 새 실행 결과로 공개된 점수를 자동 변경하지 않습니다.

개인의 러닝 영상이나 앱 예시 데이터에는 위 힘판 정답과 고정 보폭 키가 없습니다. 앱 동작 확인에는 [시작 안내](../../../QUICKSTART.md)를 이용하세요.
