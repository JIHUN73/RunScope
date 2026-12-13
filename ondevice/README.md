# RunScope Local 0.12.0

> 휴대폰 단독 분석을 시험한 별도 프로젝트입니다. [RunScope 0.13.0 설치와 시연](../QUICKSTART.md)은 PC 연동판 기준입니다. 이 실험을 재현하려면 저장소 루트에서 `prepare.py`를 먼저 실행하세요.

Android 기기에서 러닝 영상을 분석하는 독립 프로젝트입니다. 패키지 ID는 `app.runscope.mobile.ondevice`입니다. 기존 RunScope 앱과 함께 설치할 수 있고 기록은 분리됩니다. 이 버전은 ARM64 또는 x86_64 Android 8.0 이상을 대상으로 하는 내부 검증용 빌드입니다.

## 사용 방법

1. **영상 준비하기 → 갤러리에서 영상 선택**을 누릅니다. 러닝머신에서 전신과 양발이 보이는 10~15초 측면 영상을 권장합니다. 최소 3초, 20fps 이상, 최대 50MiB입니다. 기기에서 디코딩할 수 있는 SDR 영상을 사용하세요.
2. 트레드밀 속도(km/h)를 입력하고 **분석 시작**을 누릅니다. 처음 15초까지 분석합니다. 분석이 끝날 때까지 앱을 열어 두세요. 도중에 앱 프로세스가 종료되면 다시 시작해야 합니다.
3. **저장한 리포트 보기**에서 대표 보폭과 전체 보폭, 케이던스, 장면별 체크 항목 및 추천을 확인합니다. 네 단계가 모두 판독된 보폭 중 12개 항목의 충족률이 가장 높은 보폭이 대표 보폭입니다. 최고 점수와 전체 평균은 다를 수 있습니다.
4. 설정에서 저장 공간을 확인하고 기록을 지울 수 있습니다. 갤러리 원본은 유지됩니다.

## 데이터 처리

- 로컬 영상의 분석과 리포트 열람에 PC, FastAPI, 네트워크가 필요하지 않습니다. 앱에 인터넷 권한이 없습니다. 추천 영상 링크를 선택하면 외부 앱에서 열립니다. 클라우드에만 있는 영상은 갤러리에서 먼저 내려받아야 할 수 있습니다.
- 원본은 선택한 URI에서 읽습니다. 파일명, 속도, 메모, 분석 결과와 보폭별 사진을 앱 내부에 저장합니다. 사진에 얼굴이 보일 수 있습니다. 자동 백업과 기기 간 이전을 비활성화했습니다.
- 분석 결과는 촬영 방향, 가림, 영상 디코더와 추론 장치의 영향을 받습니다. 기기 간 점수 차이가 있을 수 있으므로 기록을 비교할 때 같은 기기와 촬영 조건을 권장합니다.

## 구현

- `FrameReader.kt`와 `frame.cpp`에서 MediaCodec의 YUV 프레임을 회전·축소하고 30Hz 간격으로 원본에 가장 가까운 프레임을 선택합니다. 원본 프레임 번호와 시각을 함께 보존합니다.
- `DeviceClient.kt`에서 MediaPipe Pose Landmarker Full을 사용합니다. GPU를 우선 사용하고 MediaPipe 실행 오류가 발생하면 CPU로 다시 시도합니다.
- `StrideModel.kt`에서 좌우 보폭을 검출하고 ONNX Runtime의 TCN과 Ridge 경계 예측을 결합해 착지·제동·추진·회복 구간을 구합니다.
- `DeviceReport.kt`에서 관절 가시성, 장면별 세 항목, 관절선 색상에 쓰이는 점수, 케이던스와 추천 항목을 계산합니다. 판독할 수 없는 항목은 보류합니다.

## 빌드와 검증

ndk-build가 경로를 올바르게 읽을 수 있도록 공백이 없는 경로에 프로젝트를 풉니다. JDK 17, Android SDK Platform 36, NDK 29.0.14206865를 준비하고 Android Studio에서 이 디렉터리를 엽니다. 명령줄에서는 SDK 경로를 ANDROID_HOME 또는 local.properties로 지정합니다. 처음 빌드할 때 Gradle 의존성 다운로드가 필요할 수 있습니다.

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

빌드 전에 `pose.task`의 SHA-256을 [기준값](pose_landmarker_full.sha256)과 비교하고, `stride.onnx`와 `stride.json`이 존재하며 비어 있지 않은지 확인합니다. 검사에 실패하면 빌드가 중단됩니다.

- `pose.task`가 없으면 저장소 최상위에서 `python3 prepare.py`를 실행하세요. Windows에서는 `py -3.13 prepare.py`를 사용합니다. 해시가 일치하지 않으면 오류에 표시된 파일을 다른 곳에 보관한 뒤 다시 실행하세요.
- `stride.onnx` 또는 `stride.json`이 없거나 비어 있으면 저장소에서 해당 파일을 복원하세요. 두 파일은 `prepare.py`의 다운로드 대상에 포함되지 않습니다.

모델 갱신 시에만 팀의 검증된 Python 분석 환경에서 ONNX 1.18.0을 준비하고 아래 명령으로 변환합니다. 변환 스크립트는 팀의 자산 해시 목록을 검사합니다. 신뢰할 수 있는 모델 파일만 사용하세요.

```sh
python tools/export_models.py /path/to/RunScope-Python
```

`DeviceAnalysisTest`는 앱 내부의 테스트 전용 경로 `no_backup/fixtures`에서 로컬 자료를 읽습니다. 이 경로는 대상 앱의 데이터 디렉터리를 기준으로 합니다. 영상과 기준 결과는 배포 파일에 포함하지 않습니다. 해당 자료가 없는 검사는 건너뜁니다.

- `real`, `cpu`, `completeWorkflow`, `cancel`은 test2.mp4와 test3.mp4를 사용합니다. `held`는 short.mp4와 occluded.mp4의 오류 구분을 확인합니다.
- `parity`는 영상별로 10km/h에서 생성한 test2.ref, test3.ref와 test2.csv, test3.csv를 사용합니다. ref는 기준 리포트 JSON이며 CSV는 472×960 기준 프레임마다 코, 왼쪽과 오른쪽의 뒤꿈치·발끝·발목·무릎·골반·어깨 순으로 x, y, 가시성 39개 값과 원본 프레임 번호, 밀리초를 기록합니다. 헤더는 없습니다.
- 관절 좌표부터 시작한 비교와 원본 영상부터 시작한 비교를 구분합니다. 전자는 채점 로직을, 후자는 영상 처리 및 관절 추정까지 포함한 결과를 확인합니다.
