# 모델과 평가 결과 읽기

RunScope는 영상에서 관절점을 찾고 같은 발의 접지 후보 사이를 한 보폭으로 정리합니다. Ridge가 단계 경계를 추정하고 TCN이 시간에 따른 관절 변화를 읽습니다. 혼합 모델은 단계별 확률을 결합해 순서를 복원합니다. 앱은 대표 장면과 단계마다 세 개씩 총 12개의 자세 체크 항목을 보여 줍니다.

[최종 성능 검증표](docs/review/validation.md)에서 8개 모델의 참조 비교와 실제 영상 처리 시간을 구분해 확인할 수 있습니다. [모델별 점수 CSV](docs/review/model-results.csv) · [실행별 측정 CSV](docs/review/runtime-results.csv)

## 목표 달성 여부

- **앱에 적용한 경로** · [PC 분석 코드](pc/runtime/RunScope-Python/mobile/analyze.py)에서 30 Hz 영상에 [혼합 v1 가중치](pc/runtime/RunScope-Python/experiments/hybrid_v1/artifacts/hybrid_v1.json)를 사용합니다. 과거 Twente 109보폭 비교에서 착지 이벤트 F1은 0.5253, 주 평가 혼합 F1은 0.7440이었습니다.
- **Twente 영상 실험** · 4단계 프레임 Macro F1 목표 0.85에 도달하지 못했습니다. [개발군 혼합 v1](research/experiments/hybrid_v1/reports/RESULT_KO.md)과 [고정 시험군 초기 기준선](research/model_v1/twente_subject_split_v3/FINAL_PROTOCOL_AND_RESULT_KO.md)은 서로 다른 평가입니다. 고정 시험군 보고서는 0.85 이상, [전체 개발보고서](research/docs/RunScope_전체_개발보고서.md)는 0.85 초과로 기준을 적었습니다. 두 기준 모두 미달입니다.
- **초기 관절각 실험** · [Reznick 실험](research/outputs/RunScope_model_v1_report.md)은 미리 계산한 관절각으로 353보폭, 28,623프레임을 분류해 Macro F1 0.9585를 얻었습니다. 이 초기 실험에서 관절각 분류 목표를 충족했습니다.

프레임 Macro F1은 착지·제동·추진·회복 네 단계의 프레임 F1을 평균합니다. 착지 시점을 평가할 때는 첫 번째 항을 착지 이벤트 F1으로 바꾸어 혼합 F1을 계산합니다. 따라서 혼합 F1로 프레임 Macro F1의 목표 달성 여부를 판정할 수 없습니다.

[공개 자료 검산과 원자료 재채점](research/work/app30_reference109/README.md)

## Twente 영상 실험

| 실험 | 측정 방식 | 결과 |
| --- | --- | ---: |
| Twente v3 고정 시험군 | 초기 기준선의 4단계 Macro F1 | 0.7603 |
| Twente 개발군 Ridge | 4단계 Macro F1 | 0.6897 |
| Twente 개발군 TCN | 4단계 Macro F1 | 0.6995 |
| Twente 개발군 혼합 v1 | 4단계 Macro F1 | 0.7254 |
| Twente 개발군 착지 보완 혼합 | 4단계 Macro F1 | 0.7336 |

개발군에서 착지 보완 모델의 단계별 F1은 착지 0.4298, 제동 0.7720, 추진 0.7948, 회복 0.9380입니다. 이는 정답과 연결된 보폭을 대상으로 한 값입니다. 개발보고서에서 분석창에 완전히 들어온 힘판 보폭을 다시 집계했을 때 639개 중 459개가 연결됐습니다. 보폭을 놓치는 문제는 별도로 확인해야 합니다.

## 착지 시점 평가

연구용 혼합 v2는 착지 이벤트를 시간 규칙으로 정하고 나머지 단계는 기존 혼합 출력을 사용합니다. 33 Hz에서 착지에 ±1프레임(약 30.3ms)을 허용하고, 착지 이벤트 F1과 나머지 세 단계 프레임 F1에 각각 25% 가중치를 둡니다.

| 비교 대상 | 기존 혼합 | 혼합 v2 |
| --- | ---: | ---: |
| 두 참가자 109보폭 참조 비교 | 0.7994 | 0.8178 |
| 개발군 460보폭 | 0.8195 | 0.7744 |

109보폭을 살펴본 뒤 v2를 설계했으므로 해당 수치는 참고용입니다. 같은 참조 비교의 30 Hz 앱 혼합 결과는 0.7440입니다. 통합본 PC 실행 경로에는 `hybrid_v1.json`이 들어 있습니다. v2는 별도 실험 폴더에서 확인할 수 있습니다.

앱의 장면 점수는 세 항목의 충족 비율입니다. 연구 F1과 단위가 다릅니다. 힘판 등 독립적인 정답이 없는 개인 영상은 단계 전환의 정확도를 확정하기 어렵습니다.

## 자료 위치

- 연구 개요와 전체 비교는 `research/docs/RunScope_전체_개발보고서.md`에 있습니다.
- 진행 기록과 평가 기준은 `research/docs/team-wiki/`에 있습니다.
- 모델 설정과 실험별 코드는 `research/experiments/`에 있습니다. 연구용 v2 실행 예시는 [실험 안내](research/experiments/hybrid_v2/README.md)를 참고하세요.
- 수동 착지 판독 도구는 `research/work/landing_blind_study_v2/`에 있습니다. 영상, 프레임 묶음 및 개인별 정답 파일은 별도로 준비해야 합니다.
