# 통합본 구성 · 2026-12-12

## 출처와 버전

| 폴더 | 기준 | 포함 범위 |
| --- | --- | --- |
| `android/` | RunScope 0.13.0 · `6480723` | Android 앱, 촬영 가이드, 분석 연결, 기록과 비교, 추천 영상 목록 |
| `pc/` | RunScope 0.13.0 | Windows·macOS 실행기, USB·Wi-Fi 연결, FastAPI, 모델 추론, 보폭별 결과와 피드백 |
| `ondevice/` | RunScope Local 0.12.0 | 독립 실행 앱, 프레임 처리, 모델 변환과 ONNX 추론 |
| `research/` | RunScope 연구 저장소 · `1297f20` | 데이터 정리, 평가 기준, 개발보고서, 위키, 40개 실험 폴더, 사례 분석 코드, 판독 도구, 노트북 |
| `research/mobile/` | 모바일 연동 · `1a29ccc` 및 호환 브랜치 `be3b138` | 동일 트리는 한 번만 수록. 초기 서버, 웹 화면, Android 코드·패치, 체크리스트 |
| `team8/` | RunScope-Team8 · `871abdf` | 시연판 Kotlin 앱, Python 추론, FastAPI, 운영체제별 실행 도구, API·테스트 문서 |
| `models/` | MediaPipe Pose Landmarker Full | 공용 자세 추정 모델 다운로드 안내. 배치 위치는 `prepare.py`에서 확인 |

연구용 초기 모바일 브랜치와 기본 브랜치의 포즈 추출 코드가 달라 초기 파일과 개요를 `research/mobile/reference/`에 따로 두었습니다. 기존 Compose 패치의 대상은 과거 Android 리비전입니다. 최신 앱 실행 절차는 QUICKSTART.md를 따릅니다.

## 중복 모델과 변경 범위

- `mobile-tcn-v1`의 TCN과 서버 패키지의 TCN은 SHA-256이 같습니다. 실행 경로의 모델 파일명은 `temporal_tcn_v1.pt`입니다.
- 혼합 모델 설정의 구성 요소 경로를 상대 경로로 바꾸고 각 `mobile/asset_hashes.json`에 반영했습니다. 기준 가중치는 그대로 유지했습니다.
- 도식은 단계 설명용입니다. 실제 영상에서 추출한 프레임과 예시 지표가 대응하는 자료로 사용하지 마세요.
- 개인 기록과 원본 데이터를 필요로 하는 연구 스크립트에는 입력 파일을 별도로 준비해야 합니다. 과거 보고서의 일부 경로는 실험 당시 산출물 이름을 기록합니다.
- `SHA256SUMS`는 외부 자세 추정 모델을 배치하기 전의 저장소 파일 목록입니다. [검증 자료](docs/review/README.md)와 [PC 연동 테스트용 APK](docs/review/install.md)의 해시를 포함합니다.

## 검증 범위

두 Android 앱의 디버그 빌드와 JVM 단위 테스트를 확인했습니다. PC 연동 앱 42건, 독립 실행 앱 40건입니다. Python 3.13 환경에서 PC 실행판 서버 27건과 Team8 서버 28건을 각각 검증했습니다. 모델 파일은 해시로 확인했습니다. 이 검증 범위에는 Windows 실행, 실기기 영상 재분석, 전체 연구 실험 재학습이 포함되지 않습니다.
