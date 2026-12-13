# RunScope · Android 0.13.0

트레드밀 측면 영상에서 한쪽 발이 다시 닿기까지의 보폭을 찾아 **착지 → 제동 → 추진 → 회복** 네 장면으로 보여 주는 Android 프로젝트입니다. 각 장면의 관절선과 판단 근거를 확인하고 보폭별 결과와 이전 기록을 비교할 수 있습니다.

**[PC 연동판 APK 다운로드](https://github.com/JIHUN73/RunScope/raw/eac27247a6625d1d9fb6279a6329db561b80811b/downloads/RunScope-0.13.0-PC-debug.apk)** · [설치 방법](docs/review/install.md) · **[분석 시연 58초 · MP4](docs/review/runscope-demo.mp4)** · [화면 15장과 분석 예시](docs/review/README.md) · [성능 검증표](docs/review/validation.md)

## 먼저 실행할 앱

| 목적 | 실행 방법 |
| --- | --- |
| 화면과 기능 둘러보기 | Android 8.0 이상에서 APK를 설치하고 **시작하기 → 홈 → 예시 리포트 보기**를 누릅니다. PC와 영상 없이 보폭 비교, 판정 근거와 추천을 볼 수 있습니다. |
| 내 영상 분석하기 | [PC 준비와 연결](QUICKSTART.md)에 따라 Windows 또는 Apple Silicon Mac에서 Wi-Fi 또는 USB 실행기를 켭니다. 전신과 발이 보이는 10~15초 측면 영상을 선택하고 트레드밀 속도(km/h)를 입력합니다. |
| 소스 확인하기 | [Android 앱](android/)과 [PC 실행기](pc/)가 0.13.0의 구성입니다. 빌드할 때 `-PrunscopeUsb=true`를 지정하면 USB와 Wi-Fi가 모두 활성화됩니다. |

## 실제 분석 시연

[![같은 러너의 최고점과 최저점 보폭을 네 단계로 비교하는 10초 미리보기](docs/review/stride-comparison.gif)](docs/review/runscope-demo.mp4)

[전체 시연 다운로드 · MP4](https://github.com/JIHUN73/RunScope/raw/main/docs/review/runscope-demo.mp4) · [장면별 안내와 실행 조건](docs/review/README.md#실제-분석-시연)

15초 영상에서 35보폭을 검출하고 24보폭을 채점했습니다. 최고점은 91.7점, 평균은 57.3점입니다. 위 화면에서 두 보폭의 착지 자세를 비교하고 어떤 항목이 점수 차이를 만들었는지 확인할 수 있습니다.

## 시스템 구조

Android 앱이 선택한 영상과 트레드밀 속도를 연결된 PC로 보냅니다. PC는 처음 15초까지 분석하고, 앱은 리포트와 장면 사진을 기기에 저장합니다.

```mermaid
flowchart TB
    input["Android 앱 · 영상 선택과 속도 입력"]
    subgraph pc["사용자 PC · Windows 또는 Apple Silicon Mac"]
        api["FastAPI · 영상 수신과 분석 작업 관리"]
        pose["MediaPipe · 30 Hz 관절 추적과 보폭 검출"]
        ridge["Ridge 회귀 · 단계 경계 시각"]
        tcn["TCN · 시점별 단계 확률"]
        mix["하이브리드 v1 · 착지 → 제동 → 추진 → 회복"]
        score["단계별 3개 항목 판정 · 보폭 채점과 영상 추천"]
        api --> pose
        pose --> ridge --> mix
        pose --> tcn --> mix
        mix --> score
    end
    input -->|USB 또는 Wi-Fi| api
    score -->|FastAPI 응답| report["Android 앱 · 보폭 비교와 맞춤 피드백"]
    classDef mobile fill:#253e4c,color:#fff,stroke:#253e4c
    class input,report mobile
```

[Android 앱](android/app/src/main/java/app/runscope/mobile/) · [FastAPI 서버](pc/runtime/RunScope-Server/app/) · [모델 추론](pc/runtime/RunScope-Python/mobile/analyze.py) · [리포트 생성](pc/runtime/RunScope-Server/live_job.py) · [데이터 보관과 삭제](PRIVACY.md)

## 적용 모델과 평가 결과

PC 분석기는 **30 Hz 혼합 v1**을 사용합니다. MediaPipe로 관절을 찾고 Ridge와 TCN의 예측을 결합합니다.

| 평가 대상 | 지표와 결과 | 해석 |
| --- | --- | --- |
| 앱 분석 경로 · Twente 109보폭 | 착지 이벤트 F1 **0.5253** · 혼합 F1 **0.7440** | 원본 33 Hz 기준 착지 ±1프레임 허용. 미검출 1보폭 포함 |
| Twente 영상 실험의 보조 목표 | 4단계 프레임 Macro F1 목표 0.85 **미달** | 혼합 v1 개발군 0.7254. 고정 시험군의 초기 기준선 0.7603 |
| 초기 Reznick 관절각 실험 | 프레임 Macro F1 0.9585 | 사전에 구한 관절각을 입력한 별도 실험에서 목표 충족 |
| 연구용 혼합 v2 · 33 Hz | 109보폭 혼합 F1 0.8178 | 참조 결과를 본 뒤 설계한 후속 실험. 앱에는 v1 적용 |

혼합 F1은 착지 **이벤트**와 나머지 세 단계의 **프레임** F1을 평균합니다. 4단계 프레임 Macro F1은 착지도 프레임으로 평가합니다. 두 지표는 [평가 기준](RESEARCH.md)에 따라 구분합니다.

### 공개 자료 검산

저장소 루트에서 Python 3.13으로 실행합니다. 별도 패키지나 영상이 필요하지 않습니다. Windows에서는 `python3` 대신 `py -3.13`을 사용합니다.

```sh
python3 research/work/app30_reference109/compare_test_one_frame.py
```

초기 모델의 혼동행렬, 실제 예시 점수, 처리 시간 중앙값을 다시 계산하고 109보폭 비교표를 대조합니다. [원자료로 다시 채점하는 방법](research/work/app30_reference109/README.md)에는 필요한 입력과 공개 범위를 정리했습니다.

## 앱 화면

RunScope 0.13.0에서 **홈 → 예시 리포트 보기 → 제동**을 선택하면 아래 화면을 볼 수 있습니다. 예시 리포트는 가상 데이터와 동작 도식을 사용하며 개인 기록에 저장되지 않습니다.

| 홈과 PC 연결 | 예시 리포트 | 제동 장면과 관절선 |
| :---: | :---: | :---: |
| <img src="docs/screenshots/home.png" width="230" alt="USB와 Wi-Fi를 선택하는 홈 화면"> | <img src="docs/screenshots/report.png" width="230" alt="보폭 점수와 케이던스, 네 장면을 담은 예시 리포트"> | <img src="docs/screenshots/phase.png" width="230" alt="제동 단계에서 세 항목 중 두 항목을 충족해 노란색으로 표시한 관절선"> |

## 자료 안내

[모델과 평가](RESEARCH.md) · [연구 실험 목록](EXPERIMENTS.md) · [전체 개발보고서](research/docs/RunScope_전체_개발보고서.md) · [구성 및 출처](CONTENTS.md) · [데이터 처리](PRIVACY.md) · [외부 구성 요소](THIRD_PARTY.md)

<details>
<summary>별도 실험과 이전 시연판</summary>

- [RunScope Local 0.12.0](ondevice/README.md)은 독립 실행을 시험한 별도 Android 프로젝트입니다.
- [Team8](team8/README.md)은 에뮬레이터 중심의 초기 연동판입니다.
- [연구용 모바일 실험](research/mobile/README.md)에서 초기 Mac 실험 환경과 구현을 확인할 수 있습니다.

</details>
