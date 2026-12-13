# RunScope 0.13.0 시작 안내

## 1. 설치하고 리포트 열기

1. Android 8.0 이상에서 [테스트용 APK](https://github.com/JIHUN73/RunScope/raw/eac27247a6625d1d9fb6279a6329db561b80811b/downloads/RunScope-0.13.0-PC-debug.apk)를 설치합니다. 저장소 ZIP에서는 `downloads/RunScope-0.13.0-PC-debug.apk`를 사용합니다. 기존 설치본과 서명이 다르면 [설치 안내](docs/review/install.md)를 먼저 확인하세요.
2. **시작하기 → 홈 → 예시 리포트 보기**를 선택합니다. PC 연결과 개발 도구 없이 사용할 수 있습니다.
3. **보폭 비교 및 탐색 → 최고·최저**에서 차이를 보고, 대표 보폭의 **제동**을 눌러 관절선과 판정 근거를 확인합니다. [화면 안내](docs/review/README.md)에서 같은 순서를 볼 수 있습니다.

## 2. 직접 촬영한 영상 분석 준비

휴대폰에 위 APK를 설치했다면 PC에는 Android Studio나 JDK가 필요 없습니다. Windows 10·11 x64 또는 macOS 14 이상 Apple Silicon에 Python 3.13 64비트를 준비합니다. 저장소 ZIP 전체를 쓰기 가능한 짧은 경로에 풀고 `prepare.py`가 보이는 최상위 폴더에서 실행합니다.

| 운영체제 | 최초 모델 설치 | 설치 확인 |
| --- | --- | --- |
| Windows | `py -3.13 prepare.py` | `py -3.13 prepare.py --check` |
| macOS | `python3.13 prepare.py` | `python3.13 prepare.py --check` |

최초 실행 시 Google에서 공용 자세 추정 모델을 받아 해시를 확인하고 네 위치에 배치합니다. 세 분석 경로의 Ridge·TCN·혼합 설정도 확인합니다. 모델을 이미 받았거나 해시가 다르면 [모델 안내](models/README.md)를 확인하세요. 기존 파일은 자동으로 덮어쓰지 않습니다.

## 3. PC 연결

Windows 10·11 x64에서는 Git for Windows의 OpenSSL을 준비합니다. macOS 14 이상에서는 Apple Silicon용 Python을 사용합니다. 최초 실행 때 패키지를 설치하므로 인터넷이 필요합니다. 실행 파일과 `pc/local`, `pc/runtime`의 상대 위치를 유지하세요.

- **Wi-Fi** · 기기 간 통신이 되는 같은 사설망에 연결합니다. `pc/`에서 Windows는 `RunScope Wi-Fi.bat`, Mac은 `bash "RunScope Wi-Fi.command"`를 실행합니다. 앱 홈에서 Wi-Fi를 선택하고 5분 안에 PC에 표시된 12자 코드를 입력합니다. 자동 검색이 안 되면 PC 사설 주소를 직접 입력합니다. 분석은 TCP 18764, 검색은 UDP 38443을 사용합니다.
- **USB** · Android SDK Platform-Tools와 USB 디버깅을 준비합니다. 신뢰하는 PC에 케이블을 연결하고 허용한 뒤 `pc/`에서 `RunScope USB.bat` 또는 `bash "RunScope USB.command"`를 실행합니다. 홈에서 USB 연결을 확인합니다.

한 번에 PC 한 대와 폰 한 대를 사용합니다. 분석이 끝날 때까지 실행기를 유지하고 작업을 마치면 Ctrl+C로 종료합니다.

## 4. 리포트 확인

1. 전신과 발이 선명하게 보이는 10~15초 트레드밀 측면 영상을 준비합니다. 최소 3초, 20fps 이상, 최대 50MiB를 기준으로 합니다.
2. 갤러리에서 영상을 선택하고 촬영 당시 속도를 입력합니다. MP4 또는 MOV를 권장합니다.
3. 네 장면의 관절선과 체크 근거를 확인합니다. 발이 잘리거나 관절이 가려졌다면 촬영 위치부터 조정합니다. 추천 영상은 외부에서 열립니다.

연결 세션을 열지 않고 환경만 확인하려면 `pc/`에서 실행 명령 끝에 `--check`를 추가합니다. 예를 들어 Windows 명령 프롬프트에서는 `"RunScope Wi-Fi.bat" --check`, Mac에서는 `bash "RunScope Wi-Fi.command" --check`입니다. [영상과 데이터 처리](PRIVACY.md)도 확인하세요.

## 소스에서 직접 빌드할 때

JDK 17, Android SDK Platform 36을 준비하고 `ANDROID_HOME`을 설정합니다. `android/` 폴더에서 실행합니다.

| 운영체제 | PC 연동판 빌드 |
| --- | --- |
| Windows | `.\gradlew.bat -PrunscopeUsb=true :app:assembleDebug` |
| macOS·Linux | `sh gradlew -PrunscopeUsb=true :app:assembleDebug` |

`-PrunscopeUsb=true`는 USB와 Wi-Fi를 모두 활성화합니다. 생략하면 모의 분석용 앱이 생성됩니다. 결과 파일은 `app/build/outputs/apk/debug/app-debug.apk`입니다. 직접 빌드한 APK는 사용한 서명 키에 따라 설치용 APK와 서명이 다를 수 있습니다.

[앱 소스와 테스트](android/README.md) · [공개 자료 검산과 연구 재채점](research/work/app30_reference109/README.md) · [다른 개발 버전](CONTENTS.md)
