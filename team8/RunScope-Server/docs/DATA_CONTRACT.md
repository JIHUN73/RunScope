# 결과 계약
모의 분석은 example_a.json의 job_id만 교체합니다. schema 2, source demo, quality_gate.status pass입니다. 실제 모델의 score는 착지 조건을 만족한 비율이므로 앱의 종합 점수에는 넣지 않습니다.

PythonAnalyzer는 analyze(영상 경로, km/h, 임시 폴더)를 호출합니다. best_id에 해당하는 대표 보폭의 stage 1~4를 landing, braking, propulsion, recovery로 연결합니다. frame과 ms는 frame, time_ms로 전달합니다. 착지 비율은 passed/valid × 100입니다. 나머지 세 단계는 별도 측정 함수가 metric, value, unit, rating, note를 제공해야 합니다. 값 범위는 착지 0~100%, 나머지 0~180°입니다. 판정은 GOOD, IMPROVE, UNKNOWN입니다.

대표 보폭이 없거나 유효 착지가 5개 미만이거나 필요한 지표가 없으면 hold와 INSUFFICIENT_METRICS를 반환합니다. 이 사유는 앱과 합의 전이며 현재 앱에서는 기본 안내로 처리됩니다. 이미지 전송, 종합 점수, 경사도 및 실제 분석은 미연동입니다.
