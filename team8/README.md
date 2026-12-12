# RunScope Team | Windows·macOS 팀 시연판

> 통합본에서는 최상위 폴더의 `prepare.py`를 먼저 실행하세요. 실행 순서는 [시작 안내](../QUICKSTART.md)를 참고하세요. 예시 장면은 단계별 도식으로 교체했습니다.

같은 ZIP에 Windows와 macOS용 실행 파일이 들어 있습니다. Android Studio 에뮬레이터에서 영상을 선택하면 같은 컴퓨터의 서버가 분석합니다. 3차 배포본에는 Python 추론 코드와 모델이 포함됩니다. 개인 영상은 별도로 준비하세요. 

macOS 실행 대상은 **Apple Silicon Mac의 macOS 14 이상**입니다. Intel Mac용 설치 경로는 제공하지 않습니다. 이 배포본을 실제 Mac에서 설치하고 분석하는 검증은 아직 남아 있습니다.

## 처음 사용하는 PC

1. ZIP을 쓰기 가능한 로컬 경로에 **모두 압축 해제**하세요. 압축을 풀어 나온 프로젝트 폴더에 `RunScope-Kotlin`, `RunScope-Python`, `RunScope-Server`가 있는지 확인합니다.
2. 아래 필수 프로그램을 설치하고 Android Studio의 **Device Manager**에서 가상 기기를 만들어 한 번 부팅하세요. 아래 표에서 해당 운영체제의 환경 점검 파일을 실행합니다.
3. 최초 설치 파일을 실행하세요. Python 가상환경과 패키지 설치, 모델 검증, 서버 테스트, 컴퓨터별 인증서 준비, APK 빌드가 진행됩니다. 처음에는 인터넷이 필요합니다. **설치 완료**가 표시될 때까지 기다리세요.
4. 앱·서버 실행 파일을 실행하세요. 폴더 선택 창이 뜨면 분석할 MP4·MOV 파일이 들어 있는 폴더를 선택합니다. 팀원마다 폴더 이름과 경로가 달라도 됩니다. 영상 폴더를 바꾸려면 해당 운영체제의 영상 폴더 변경 파일을 실행하세요.
5. 실행 중인 에뮬레이터가 있으면 이를 사용하고, 없으면 자동으로 부팅합니다. 실행 중인 에뮬레이터는 한 대만 두세요. 등록된 가상 기기 중에서 선택하라는 안내가 나오면 사용할 기기의 번호를 입력합니다. **RunScope Team** 앱이 열리면 서버 창을 켜 둡니다.

| 작업 순서 | Windows | macOS |
|---|---|---|
| 환경 점검 | `03_CHECK.bat` | `03_CHECK.command` |
| 최초 설치 | `01_SETUP.bat` | `01_SETUP.command` |
| 앱·서버 실행 | `02_START.bat` | `02_START.command` |
| 영상 폴더 변경 | `04_FOLDER.bat` | `04_FOLDER.command` |

Windows에서는 탐색기에서, macOS에서는 Finder에서 해당 파일을 엽니다. macOS에서 실행 권한 오류가 나오면 Terminal에서 압축을 풀어 나온 프로젝트 폴더로 이동해 다음 순서로 실행할 수 있습니다.

```bash
/bin/bash ./03_CHECK.command
/bin/bash ./01_SETUP.command
/bin/bash ./02_START.command
```

이후에는 각 운영체제의 앱·서버 실행 파일만 실행하면 됩니다. 종료할 때는 Windows의 서버 창 또는 macOS에서 런처를 실행한 Terminal에서 `Ctrl+C`를 누릅니다. 새 배포본을 받으면 이전 서버를 종료하고 새 폴더에서 최초 설치를 실행하세요.

## 실제 AI 분석과 저장 확인

1. RunScope Team 앱에서 **영상 준비 → PC에서 영상 선택**을 누릅니다. 지정한 폴더 바로 아래에 있는 50 MiB 이하의 MP4·MOV 파일이 표시됩니다. 영상을 에뮬레이터로 복사할 필요가 없습니다.
2. 한 사람의 전신과 양발이 보이는 측면 러닝 영상(20fps 이상, 3초 이상)을 고릅니다. 촬영 당시 트레드밀 속도(km/h)를 입력하고 **분석 시작**을 누릅니다.
3. **분석 결과를 저장했어요**가 표시되면 **저장한 리포트 보기**를 누릅니다.
4. 제목 아래에 **검출 N개 · 판독 가능 M개**가 표시되고, 대표 보폭 체크 점수가 나오는지 확인합니다. **착지·제동·추진·회복**을 차례로 눌러 실제 영상 장면의 관절선과 단계별 등급을 확인합니다.
5. 하단의 **리포트** 탭으로 돌아가 방금 분석한 기록이 목록에 남아 있고 다시 열리는지 확인합니다.

팀이 같은 `test3_4인판독_착지라벨.mp4`를 사용할 경우 시험 입력값 `10` km/h에서 Windows 기준 결과는 **검출 38개 · 판독 가능 23개**, 대표 보폭 **83.3점**입니다. 테스트 영상은 ZIP에 포함되어 있지 않으므로 사용 권한이 있는 영상을 별도로 준비하세요.

### 리포트 관절선 색과 분석 보류 안내

| 장면별 체크 충족률 | 관절선 색 |
|---|---|
| 100% | 초록 |
| 1~99% | 노랑 |
| 0% | 빨강 |

관절선 색은 **해당 장면의 체크 항목 충족률**을 나타냅니다. 보폭 전체 점수와 단계별 등급 표시는 기존과 같습니다. 새 색을 확인하려면 영상을 다시 분석하세요. 이미 저장된 리포트의 이미지는 그대로 유지됩니다.

분석 조건이 충족되지 않으면 서버가 보류 사유를 구분해서 앱에 전달합니다. **3초 미만 영상**에는 더 긴 영상을 선택하라고 안내하고, **하체·양발 관절을 충분히 인식하지 못한 영상**에는 하체와 양발이 화면에 선명하게 보이도록 다시 촬영하라고 안내합니다. 보류된 작업은 리포트에 저장되지 않습니다.

#### Windows 에뮬레이터 검증 결과

| 입력 영상 | 확인한 결과 |
|---|---|
| `test3_4인판독_착지라벨.mp4` 원본 | 시험 속도 10km/h에서 정상 분석 및 리포트 저장. 검출 38개, 판독 가능 23개, 대표 보폭 83.3점. 착지 100% 초록, 제동 33% 노랑, 추진 100% 초록, 회복 100% 초록을 확인했습니다. |
| `test3-short-2s.mp4` | **영상이 너무 짧아요. 3초 이상 달리는 영상을 선택해 주세요.** |
| `test3-legs-and-feet-occluded.mp4` | **관절을 충분히 인식하지 못했어요. 하체와 양발이 화면에 선명하게 보이도록 다시 촬영해 주세요.** |

0점 장면의 빨간 관절선도 Python 이미지 생성 단계에서 확인했습니다. 서버 자동 테스트는 **28개 통과**했습니다. 위 테스트 영상은 배포 ZIP과 별도로 준비합니다.

### Mac 첫 설치·시연 체크리스트

- [ ] **준비** — Apple Silicon Mac에서 macOS 14 이상과 네이티브 Python 3.13(pip·Tkinter 포함)을 사용합니다. Android Studio의 Device Manager에서 **API 33 이상, ARM 64 v8a** 가상 기기를 만들어 홈 화면까지 한 번 부팅합니다.
- [ ] **환경 점검** — ZIP을 모두 풀고 `03_CHECK.command`를 실행합니다. Python, Android SDK, JDK, OpenSSL, 가상 기기에 `[OK]`가 표시됩니다.
- [ ] **최초 설치** — 인터넷에 연결한 상태에서 `01_SETUP.command`를 실행합니다. 모델 검증, 서버 테스트, APK 빌드가 끝나고 **설치 완료**가 표시됩니다.
- [ ] **실행** — `02_START.command`를 실행하고 요청이 나오면 영상 **폴더**를 선택합니다. Terminal에 **`[OK] HTTPS 8445`** 또는 **`[OK] 기존 팀 서버 사용`**이 표시되고, **RunScope Team 실행 완료** 메시지와 함께 앱이 열립니다. 분석 중에는 서버가 실행 중인 Terminal을 켜 둡니다.
- [ ] **실제 AI 분석** — 앱에서 **영상 준비 → PC에서 영상 선택**을 누릅니다. 위 영상 조건에 맞는 파일을 고르고 속도를 입력한 뒤 **분석 시작**을 누릅니다. **분석 결과를 저장했어요**가 나타납니다.
- [ ] **결과 확인** — **저장한 리포트 보기**에서 검출 수, 판독 가능 수, 대표 보폭 점수를 확인합니다. 착지·제동·추진·회복 탭에서 선택한 영상의 장면과 관절선, 각 단계의 등급을 확인합니다.
- [ ] **저장 확인** — 앱을 닫았다가 다시 열고 **리포트** 탭에서 방금 저장한 결과를 다시 엽니다.

Finder에서 실행 권한 문제가 발생하면 위의 Terminal 명령을 순서대로 사용하세요. 시연이 막히거나 같은 테스트 영상의 결과가 Windows 기준과 다르면, 해당 단계와 Terminal의 첫 오류 문구 또는 리포트 화면을 기록해 주세요.

## 실제 분석과 점수 해석

- 측면에서 한 사람의 전신과 양발이 보이는 20fps 이상, 3초 이상의 연속 달리기 영상을 사용하세요. 처음 최대 15초를 30Hz로 변환해 PC의 CPU로 분석합니다. 실제 트레드밀 속도(km/h)를 입력하세요.
- MediaPipe 관절 추출 후 경계 회귀와 TCN을 결합합니다. 네 단계가 순서대로 있고 12개 항목을 모두 판독할 수 있는 보폭 중 충족률이 가장 높은 보폭을 표시합니다. 동점이면 앞선 보폭을 사용합니다. 단계별 수치는 3개 항목의 충족률입니다. 영상 전체 평균이나 의학적 진단으로 해석하지 마세요.
- 판독이 어렵다면 밝은 곳에서 다시 촬영하세요. 분석 오류는 예시 결과로 대체하지 않습니다. 모델 검증 오류는 배포본을 다시 풀어 해결하세요. 최초 설치 시 PyTorch 등 대용량 패키지를 받습니다.

## Python·Kotlin 원본과 FastAPI 구축 내역

### RunScope-Python

Python 팀원이 만든 분석 코드의 기준은 `codex/mobile-video-analysis` 브랜치의 `f78a05e`입니다. 3차 배포본에는 실행에 필요한 파일을 선별해 포함했습니다.

| 구분 | 파일과 역할 |
|---|---|
| **팀원 원본 그대로 포함** | `mobile/checklist.py`의 12개 항목 판정, 점수 계산, 대표 보폭 선정과 `mobile/asset_hashes.json`의 기준 해시. 보폭 추론에 필요한 연구 코드, 경계 회귀 모델 `boundary_regression_v1.joblib`, 결합 설정 `hybrid_v1.json`도 함께 포함했습니다. |
| **팀원 원본을 3차에서 수정** | `mobile/analyze.py`는 설정 파일을 UTF-8로 읽고 영상 조건 미달과 분석 실행 오류를 구분합니다. `mobile/frozen.py`는 분석 가능한 연속 보폭이 없을 때 전용 예외를 반환합니다. `experiments/pose_foot_keypoints_v1/src/extract_mediapipe_feet.py`는 한글 경로를 지원하도록 모델을 파일 내용으로 읽습니다. |
| **3차 배포를 위해 추가** | `RunScope-Python/requirements.txt`는 Windows용 Python 의존성을 지정합니다. `pose_landmarker_full.task`와 `temporal_tcn_v1.pt`는 팀의 모델 릴리스에서 가져와 해시를 검증한 뒤 포함했습니다. |

단계별 앱 등급인 **양호·개선 권장·판정 보류**는 통합 과정에서 추가한 `RunScope-Server/live_job.py`가 Python 체크리스트 결과를 받아 변환합니다.

### RunScope-Kotlin

Kotlin 팀원 원본은 `main`의 `846c4af`입니다. 홈과 촬영 가이드, 영상 선택·미리보기, 리포트 화면 및 저장·비교 기능을 바탕으로 사용했습니다. 그 위에 연결 작업을 적용한 `da14bd2`가 3차 직전 기준입니다.

| 구분 | 파일과 역할 |
|---|---|
| **3차 이전에 통합에서 추가한 연결 파일** | `ServerHttp.kt`, `WifiPair.kt`, `WifiClient.kt`로 PC 서버 연결과 요청을 구현했습니다. `EmulatorConnectionTest.kt`, `WifiIntegrationTest.kt`, `synthetic.mp4`는 연결 검증을 위해 추가했습니다. |
| **3차 이전에 통합에서 수정한 원본 파일** | `AndroidManifest.xml`, `MainActivity.kt`, `RunViewModel.kt`, `Analysis.kt`, `PrepareScreen.kt`를 연결과 PC 영상 선택 흐름에 맞췄습니다. `android/README.md`, `app/build.gradle.kts`, `gradle.properties`에도 개발 환경 변경을 반영했습니다. |
| **Windows 팀 배포용 조정** | `app/build.gradle.kts`와 `values.xml`에서 팀 앱 ID와 표시 이름을 지정했습니다. `WifiPair.kt`의 에뮬레이터 연결 설정, `WifiIntegrationTest.kt`, `android/README.md`도 팀 배포 환경에 맞췄습니다. |
| **3차 실제 분석 연동에서 수정** | `WifiClient.kt`에서 실제 분석 결과와 관절선 이미지 4장을 받아 저장 흐름에 전달합니다. `PrepareScreen.kt`는 실제 분석 안내를, `ReportScreen.kt`는 대표 보폭 체크 점수를 표시합니다. `EmulatorConnectionTest.kt`는 실제 영상 분석과 이미지 수신을 확인하도록 바꿨습니다. |
| **3차 리포트 표시 개선에서 수정** | `History.kt`에서 저장된 분석 결과의 검출 수와 판독 가능 수를 구분해 표시합니다. 기존 리포트를 열어도 새 표기가 적용됩니다. |

Kotlin 팀원의 기존 앱 구조를 활용하면서, 3차에서는 연결 코드와 기존 화면을 수정해 실제 분석 결과를 표시했습니다.

### RunScope-Server

FastAPI는 Kotlin 앱의 요청을 받아 분석 작업을 관리하고 Python의 결과를 앱에 전달합니다. 아래 파일 경로는 `RunScope-Server` 기준이며, 3차 변경 목록은 2차 통합 배포본의 기준 커밋 `76da4b6`과 비교했습니다.

#### 1·2차 구축

| 단계 | 만들거나 정리한 기능 | 주요 파일 |
|---|---|---|
| **1차 · 로컬 모의 분석 API** | 서버 상태 확인, 영상과 트레드밀 속도 입력, 작업 시작, 상태 조회, 예시 결과 반환. 기본 실행·테스트 방법도 마련했습니다. | `app/main.py`, `app/example_a.json`, `tests/test_demo.py`, `setup.bat`, `start_mock.bat`, `run_tests.bat` |
| **2차 · API와 작업 관리** | API·설정·DB를 분리하고 영상 메타데이터를 검사합니다. SQLite로 작업 상태를 저장하며, 대기열·취소·삭제·서버 재시작 후 작업 복구를 처리합니다. | `app/routes.py`, `app/config.py`, `app/database.py`, `app/quality.py`, `app/worker.py` |
| **2차 · 앱 연결과 입력·출력 검증** | 에뮬레이터 전용 HTTPS 서버와 PC 영상 목록·선택 API를 만들었습니다. 연결 권한, 앱 결과 형식, 모델 파일 해시를 검증하는 기능을 마련했습니다. | `emulator_server.py`, `app/pc.py`, `app/gallery.py`, `app/guard.py`, `wifi.py`, `app/result_adapter.py`, `check_models.py` |

#### 3차에서 추가하거나 수정한 파일

| 구분 | 파일 | 변경 내용 |
|---|---|---|
| **추가** | `live_job.py` | Python 추론을 별도 프로세스에서 실행합니다. 대표 보폭의 점수, 네 단계의 관절선 이미지와 체크 내용을 앱 응답으로 변환합니다. 체크 항목의 판정값을 앱 등급으로 매핑하고 판독 가능한 보폭이 없으면 결과를 보류합니다. |
| **수정** | `app/worker.py` | 기존 대기열에서 실제 추론 작업을 실행하고 결과를 저장합니다. 취소·시간 초과 처리와 임시 영상 정리를 연결했습니다. |
| **수정** | `app/config.py`, `app/main.py` | 실제 분석 모드(`real`)를 지원하고 모드를 작업 처리기에 전달합니다. 실제 분석 작업의 DB와 업로드 경로를 구분합니다. |
| **수정** | `app/result_adapter.py` | 실제 리포트의 단계별 체크 충족률을 퍼센트 단위로 검증합니다. |
| **수정** | `emulator_server.py`, `wifi.py` | 연결용 서버 실행 경로에서 실제 분석 모드를 사용합니다. 에뮬레이터 준비 상태 응답에 분석 모드를 포함했습니다. |
| **수정·추가** | `tests/test_demo.py`, `tests/test_phase_rating.py` | 지원하지 않는 모드와 짧은 영상의 결과 보류를 확인합니다. 단계별 등급 변환도 테스트합니다. |

통합 폴더 최상위의 `team.py`도 3차에서 수정했습니다. 자동 설치에 Python 분석 의존성과 모델 확인을 추가하고, 실행기가 실제 분석 서버의 준비 상태를 확인하도록 했습니다.

## 필수 프로그램 (자동 설치 대상에서 제외)

- **Windows 10/11 x64**에는 Python 3.13 x64(Tcl/Tk·pip·Python Launcher 포함)와 OpenSSL이 포함된 Git for Windows를 설치하세요. [Python for Windows](https://www.python.org/downloads/windows/) · [Git for Windows](https://git-scm.com/downloads/win)
- **macOS 14 이상 Apple Silicon**에는 Tcl/Tk와 pip가 포함된 Python 3.13 설치 프로그램을 사용하세요. Terminal과 Python은 Apple Silicon 네이티브 모드로 실행합니다. 인증서는 기본으로 `/usr/bin/openssl`을 사용합니다. [Python for macOS](https://www.python.org/downloads/macos/)
- **공통**으로 JDK 17을 권장합니다. `JAVA_HOME`을 직접 지정할 경우 JDK의 홈 폴더를 입력하세요. [JDK 다운로드](https://adoptium.net/)
- SDK Manager에서 Android SDK Platform 35, Build-Tools 35.0.0, Platform-Tools, Android Emulator를 설치합니다. 기기 이미지로 Windows는 **x86_64**, Apple Silicon Mac은 **ARM 64 v8a**를 선택합니다. API 33 이상을 사용하고 SDK 라이선스에 동의하세요. [Android Studio](https://developer.android.com/studio)
- Device Manager → Create Virtual Device에서 Pixel 기기와 설치한 이미지를 선택해 가상 기기를 만들고 한 번 부팅하세요. SDK 기본 경로는 macOS의 `~/Library/Android/sdk`와 Windows의 사용자 Android SDK 폴더 또는 `C:\Android\Sdk`입니다. 다른 경로를 사용하면 `ANDROID_HOME`을 지정하세요.

## 오류 해결과 보관

- 위 표의 배포본 최상위 실행 파일을 사용하세요. 하위 개발용 실행 파일과 설명은 개별 개발 환경용입니다.
- 8445 포트 충돌 시 다른 팀 서버를 먼저 종료하세요. 기존 개발용 8444 서버와 팀 앱은 별개입니다.
- 기존 팀 앱과 서명 충돌 시 자동 삭제하지 않습니다. 저장된 기록을 먼저 보존하고 팀에 문의하세요.
- 같은 PC의 프로그램도 로컬 전용 8445 서버에 접근할 수 있습니다. 동의된 시연 영상만 있는 폴더를 지정하세요. 폴더 파일명과 메타데이터가 로컬 API에 표시됩니다.
- 개인 설정, 가상환경, 인증서, 로그, 분석 DB는 Windows의 `%LOCALAPPDATA%\RunScopeTeam` 또는 macOS의 `~/Library/Application Support/RunScopeTeam`에 보관됩니다. 인증서 교체 후에는 해당 운영체제의 최초 설치 파일로 APK를 다시 만드세요. 개인키와 팀원별 APK, 영상, DB는 공유하지 마세요.
- 팀원마다 PC에서 생성한 서버 인증서를 사용합니다. 팀에 전달할 때는 배포 ZIP을 공유하세요.
