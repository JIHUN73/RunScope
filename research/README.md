# RunScope

> 통합본에서는 최상위 폴더의 `prepare.py`를 먼저 실행하세요. 실행 순서는 [시작 안내](../QUICKSTART.md)를 참고하세요. 연구 기록의 원본 영상과 개별 관측 자료는 별도 준비가 필요합니다.

측면 트레드밀 러닝 영상에서 한 보폭을 Landing, Braking, Propulsion, Recovery의 네 단계로 구분하는 연구용 프로젝트입니다.

**현재 시연판** · [RunScope 0.13.0 설치 및 PC 연결](../QUICKSTART.md) · [초기 모바일 실험 기록](../research/mobile/README.md)

[기존 하이브리드 v2 실행 방법과 성능](experiments/hybrid_v2/README.md) · 원본 시간축에서 착지 이벤트에 시간 규칙을 적용합니다.

## 현재 보존된 기준선

- `model_v1/`: Reznick 관절각 기반 ML 기준선
- `video_v1/`: YOLO 포즈·보폭 검출·4단계 영상 파이프라인
- `model_v1/twente_subject_split_v3/`: 피험자 분리 후 동결한 Twente v3 기준선
- 최종 잠금 test: Subj04, Subj11
- v3 잠금 test Macro F1: 0.7603
- v3 모델 SHA-256: `47199540038179fd60d0976415ea17af779c02d0af83adfc60053132f2685ec2`

원본 영상·센서 아카이브와 대용량 파생 출력은 저장소에 포함하지 않습니다. 출처와 다운로드 manifest, 고정 split, 재현 코드만 버전 관리합니다.

## 실험 분리 원칙

기존 버전은 덮어쓰지 않습니다. 이후 모델은 다음과 같이 독립 디렉터리에서 개발합니다.

1. 발 세부 관절 포즈 모델
2. 경계 시각 회귀 모델
3. TCN 시계열 모델
4. 위 모델들을 결합한 하이브리드 모델

각 실험은 별도 아티팩트·설정·평가 보고서를 가지며, test 피험자는 재학습이나 모델 선택에 사용하지 않습니다.

자세한 데이터 분할과 최종 결과는 다음 문서를 참조합니다.

- `data/twente_sensor/SPLIT_LOCK_v1.json`
- `model_v1/twente_subject_split_v3/MODEL_FREEZE.json`
- `model_v1/twente_subject_split_v3/FINAL_PROTOCOL_AND_RESULT_KO.md`

