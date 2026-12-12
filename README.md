# RunScope

트레드밀 측면 영상에서 한쪽 발이 다시 닿기까지의 보폭을 찾아 **착지 → 제동 → 추진 → 회복** 네 장면으로 보여 주는 Android 프로젝트입니다. 각 장면의 관절선과 판단 근거를 확인하고 보폭별 결과와 이전 기록을 비교할 수 있습니다.

[시작 안내](QUICKSTART.md) · [모델과 평가](RESEARCH.md) · [구성 및 출처](CONTENTS.md) · [데이터 처리](PRIVACY.md) · [외부 구성 요소와 출처](THIRD_PARTY.md)

| 사용 목적 | 시작할 위치 | 분석 위치 |
| --- | --- | --- |
| PC와 같은 Wi-Fi 또는 USB 사용 | [RunScope 0.13.0](android/README.md) · [PC 실행기](pc/) | Windows 또는 Apple Silicon Mac |
| 휴대폰만으로 분석 | [RunScope Local 0.12.0](ondevice/README.md) | ARM64 Android |
| 초기 앱·서버 연동과 API 확인 | [Team8 시연판](team8/README.md) · [API](team8/RunScope-Server/docs/API.md) | 개발용 PC |
| 학습·착지 검출·평가 실험 | [연구 자료](research/README.md) · [개발보고서](research/docs/RunScope_전체_개발보고서.md) · [실험 목록](EXPERIMENTS.md) | Python 연구 환경 |

루트에서 `python3 prepare.py`로 Google에서 공용 자세 추정 모델을 받아 배치한 뒤 원하는 경로를 선택하세요. Windows에서는 `py -3.13 prepare.py`를 사용합니다. 분석용 앱과 독립 실행 앱은 함께 설치할 수 있으며 기록은 분리됩니다.

단계별 체크 결과는 영상 속 자세를 비교하기 위한 관찰 지표입니다. 낮은 점수가 나온 장면은 전신과 발이 잘 보이는지, 관절선이 신체와 맞는지 먼저 확인하세요.
