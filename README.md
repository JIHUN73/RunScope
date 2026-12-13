# RunScope

트레드밀 측면 영상에서 한쪽 발이 다시 닿기까지의 보폭을 찾아 **착지 → 제동 → 추진 → 회복** 네 장면으로 보여 주는 Android 프로젝트입니다. 각 장면의 관절선과 판단 근거를 확인하고 보폭별 결과와 이전 기록을 비교할 수 있습니다.

[앱 화면과 분석 예시](docs/review/README.md) · [시작 안내](QUICKSTART.md) · [모델과 평가](RESEARCH.md) · [구성 및 출처](CONTENTS.md) · [데이터 처리](PRIVACY.md) · [외부 구성 요소와 출처](THIRD_PARTY.md)

| 사용 목적 | 시작할 위치 | 분석 위치 |
| --- | --- | --- |
| PC와 같은 Wi-Fi 또는 USB 사용 | [RunScope 0.13.0](android/README.md) · [PC 실행기](pc/) | Windows 또는 Apple Silicon Mac |
| 휴대폰만으로 분석 | [RunScope Local 0.12.0](ondevice/README.md) | ARM64 또는 x86_64 Android |
| 초기 앱·서버 연동과 API 확인 | [Team8 시연판](team8/README.md) · [API](team8/RunScope-Server/docs/API.md) | 개발용 PC |
| 학습·착지 검출·평가 실험 | [연구 자료](research/README.md) · [개발보고서](research/docs/RunScope_전체_개발보고서.md) · [실험 목록](EXPERIMENTS.md) | Python 연구 환경 |

루트에서 `python3 prepare.py`로 Google에서 공용 자세 추정 모델을 받아 배치한 뒤 원하는 경로를 선택하세요. Windows에서는 `py -3.13 prepare.py`를 사용합니다. 분석용 앱과 독립 실행 앱은 함께 설치할 수 있으며 기록은 분리됩니다.

단계별 체크 결과는 영상 속 자세를 비교하기 위한 관찰 지표입니다. 낮은 점수가 나온 장면은 전신과 발이 잘 보이는지, 관절선이 신체와 맞는지 먼저 확인하세요.

## RunScope 0.13.0 시연과 검증

[Android 테스트용 APK 다운로드](https://github.com/JIHUN73/RunScope/raw/eac27247a6625d1d9fb6279a6329db561b80811b/downloads/RunScope-0.13.0-PC-debug.apk) · [설치와 실행](docs/review/install.md) · [앱 화면 15장과 실제 분석 예시](docs/review/README.md) · [분석 요약 JSON](docs/review/analysis-example.json) · [최종 성능 검증표](docs/review/validation.md)

앱만 설치하면 홈에서 예시 리포트를 열어 보폭을 비교하고 각 단계의 판정 근거를 확인할 수 있습니다. 실제 영상 분석에는 PC 실행기가 필요합니다. [실제 분석 예시](docs/review/README.md)에서는 검출한 39보폭 중 30보폭을 채점했습니다.

## 앱 화면

RunScope 0.13.0에서 **홈 → 예시 리포트 보기 → 제동**을 선택하면 아래 화면을 볼 수 있습니다. 예시 리포트는 가상 데이터와 동작 도식을 사용하며 개인 기록에 저장되지 않습니다.

| 홈과 PC 연결 | 예시 리포트 | 제동 장면과 관절선 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/home.png" width="230" alt="USB와 Wi-Fi를 선택하는 홈 화면"> | <img src="docs/screenshots/report.png" width="230" alt="보폭 점수와 케이던스, 네 장면을 담은 예시 리포트"> | <img src="docs/screenshots/phase.png" width="230" alt="제동 단계에서 세 항목 중 두 항목을 충족해 노란색으로 표시한 관절선"> |
