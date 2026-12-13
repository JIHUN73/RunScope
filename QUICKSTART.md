# RunScope 시작 안내

저장소를 복제하거나 압축을 풀고 `prepare.py`가 보이는 최상위 폴더에서 시작합니다. 공백이 없는 경로를 권장합니다. Android Studio, JDK 17, Android SDK Platform 36을 준비하고 명령줄 빌드 시 SDK 경로를 `ANDROID_HOME`에 지정하세요.

PC 연동판은 [테스트용 APK](https://github.com/JIHUN73/RunScope/raw/eac27247a6625d1d9fb6279a6329db561b80811b/downloads/RunScope-0.13.0-PC-debug.apk)를 내려받아 [설치 안내](docs/review/install.md)에 따라 설치할 수 있습니다. 예시 리포트만 살펴볼 때는 모델과 PC 실행기가 필요하지 않습니다. [화면별 안내](docs/review/README.md)에서 동작을 미리 확인할 수 있습니다.

## 1. 모델 준비

```sh
python3 prepare.py
python3 prepare.py --check
```

Windows에서는 `python3` 대신 `py -3.13`을 씁니다. 처음 실행할 때 Google에서 모델을 받아 해시를 확인합니다. 기존 파일을 사용하려면 [모델 안내](models/README.md)를 참고하세요. 공용 MediaPipe 모델을 네 곳에 복사하고 세 폴더의 Ridge·TCN·혼합 설정 파일을 해시로 확인합니다. 기존 파일의 값이 다르면 덮어쓰지 않고 멈춥니다. 원본과 작업본을 비교한 뒤 재시도하세요.

Windows에서 이전 복제본의 `hybrid_v1.json` 검증이 실패하면 변경 사항을 보존하고 새 폴더에 다시 복제하세요. 저장소의 `.gitattributes`가 줄바꿈 자동 변환을 방지하므로 전역 Git 설정은 바꿀 필요가 없습니다.

## 2. 분석 방식 선택

| 구분 | PC 연동 | 독립 실행 |
| --- | --- | --- |
| 폴더 | `android/` | `ondevice/` |
| 기기 | Android 8.0 이상 | Android 8.0 이상 ARM64 또는 x86_64 |
| 추가 준비 | PC에 Python 3.13 64비트 | Android NDK 29.0.14206865 |
| macOS·Linux 빌드 | `sh gradlew -PrunscopeUsb=true :app:assembleDebug` | `sh gradlew :app:assembleDebug` |
| Windows 빌드 | `.\gradlew.bat -PrunscopeUsb=true :app:assembleDebug` | `.\gradlew.bat :app:assembleDebug` |

원하는 앱 폴더에서 빌드합니다. 첫 빌드에는 의존성 다운로드가 필요할 수 있습니다. Android Studio에서 설치하거나 해당 폴더에서 `adb install -r app/build/outputs/apk/debug/app-debug.apk`를 실행합니다. 기존 설치본과 서명이 다르면 기록을 확인한 뒤 조치하세요.

**PC 연동**에서 빌드 옵션 이름의 Usb는 Wi-Fi까지 포함합니다. 이 옵션을 생략하면 기본 데모 앱을 빌드합니다. 독립 실행은 4단계로 바로 이동하세요.

## 3. PC 연결

Windows 10·11 x64에서는 Git for Windows의 OpenSSL을 준비합니다. macOS 14 이상에서는 Apple Silicon용 Python을 사용합니다. 최초 실행 때 패키지를 설치하므로 인터넷이 필요합니다. 실행 파일과 `pc/local`, `pc/runtime`의 상대 위치를 유지하세요.

- **Wi-Fi** · 기기 간 통신이 되는 같은 사설망에 연결합니다. `pc/`에서 Windows는 `RunScope Wi-Fi.bat`, Mac은 `bash "RunScope Wi-Fi.command"`를 실행합니다. 앱 홈에서 Wi-Fi를 선택하고 5분 안에 PC에 표시된 12자 코드를 입력합니다. 자동 검색이 안 되면 PC 사설 주소를 직접 입력합니다. 분석은 TCP 18764, 검색은 UDP 38443을 사용합니다.
- **USB** · Android SDK Platform-Tools와 USB 디버깅을 준비합니다. 신뢰하는 PC에 케이블을 연결하고 허용한 뒤 `pc/`에서 `RunScope USB.bat` 또는 `bash "RunScope USB.command"`를 실행합니다. 홈에서 USB 연결을 확인합니다.

한 번에 PC 한 대와 폰 한 대를 사용합니다. 분석이 끝날 때까지 실행기를 유지하고 작업을 마치면 Ctrl+C로 종료합니다.

## 4. 리포트 확인

1. 전신과 발이 선명하게 보이는 10~15초 트레드밀 측면 영상을 준비합니다. 최소 3초, 20fps 이상, 최대 50MiB를 기준으로 합니다.
2. 갤러리에서 영상을 선택하고 촬영 당시 속도를 입력합니다. PC 연동은 MP4 또는 MOV, 독립 실행은 기기에서 디코딩 가능한 SDR 영상을 권장합니다.
3. 네 장면의 관절선과 체크 근거를 확인합니다. 발이 잘리거나 관절이 가려졌다면 촬영 위치부터 조정합니다. 추천 영상은 외부에서 열립니다.

## 연동 코드 참고

`team8/`은 에뮬레이터 중심의 별도 시연판입니다. 해당 폴더의 README와 `RunScope-Server/docs/`에 설치, 인증, 데이터 계약, 테스트 과정이 있습니다. 현재 앱의 PC 실행기는 `pc/`를 사용하세요.
