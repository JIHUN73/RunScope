# RunScope 0.13.0 설치와 실행

Android 8.0 이상에서 동작하는 PC 연동 테스트 빌드입니다. USB와 Wi-Fi를 모두 지원합니다. 앱만 설치해도 도식과 가상 데이터로 만든 리포트를 확인할 수 있습니다.

## 설치 파일

[RunScope 0.13.0 테스트용 APK 다운로드](https://github.com/JIHUN73/RunScope/raw/eac27247a6625d1d9fb6279a6329db561b80811b/downloads/RunScope-0.13.0-PC-debug.apk) · 약 10.3 MB

| 항목 | 값 |
| --- | --- |
| 파일 | `RunScope-0.13.0-PC-debug.apk` |
| 패키지 | `app.runscope.mobile.usb` · 버전 코드 22 |
| 서명자 | `CN=RunScope Review` |
| APK SHA-256 | `4bfc5093db0b18f6a8f085480907d887d84d3a9558da785b393189d7811dd38b` |
| 인증서 SHA-256 | `afa7314eabf6c057c70c57a4509b98b00f599c84e8fc9623f9fa67602461fa5a` |

1. 신뢰하는 테스트 기기에서 APK를 열어 설치합니다. USB 실행기가 `adb run-as`로 앱과 연동하므로 디버그 빌드를 사용합니다.
2. 같은 패키지에 서명이 다른 앱이 설치되어 있으면 업데이트가 거부될 수 있습니다. 기존 앱을 삭제하면 기록도 지워질 수 있으므로 새 에뮬레이터나 별도 기기에서 확인하세요.
3. 앱을 열고 **시작하기 → 홈 → 예시 리포트 보기**를 누릅니다. **보폭 비교 및 탐색**에서 최고·최저 보폭을 비교하고, **제동 → 측정 결과**에서 항목별 판정 근거를 확인합니다.

## 실제 영상 분석

[PC 실행기 준비 방법](https://github.com/JIHUN73/RunScope/blob/333764ba28d61f2ce8ad8ac35f3d720d366429d2/QUICKSTART.md)에 따라 PC에 모델을 준비하고 Python 3.13 환경에서 실행기를 시작합니다. Windows 또는 Apple Silicon Mac을 사용합니다.

- **Wi-Fi** · 휴대폰과 PC를 같은 사설망에 연결하고 PC의 Wi-Fi 실행기에 표시된 12자 코드를 앱에 입력합니다.
- **USB** · 신뢰하는 PC에서만 USB 디버깅을 허용하고 USB 실행기를 켭니다. 사용을 마치면 디버깅 권한을 해제합니다.

전신과 양발이 보이는 10~15초 길이의 트레드밀 측면 영상을 선택하고 속도를 입력합니다. 선택한 파일 전체와 속도가 연결된 PC에 전달되므로 음성·위치 정보가 남아 있지 않은 동의받은 영상을 사용하세요. 처리한 기록과 장면 사진은 휴대폰에 저장될 수 있습니다. [데이터 처리 안내](https://github.com/JIHUN73/RunScope/blob/333764ba28d61f2ce8ad8ac35f3d720d366429d2/PRIVACY.md)에서 삭제 절차를 확인할 수 있습니다.

## 소스에서 직접 빌드

[기준 소스](https://github.com/JIHUN73/RunScope/blob/333764ba28d61f2ce8ad8ac35f3d720d366429d2/android/README.md)의 `android` 폴더에서 JDK 17 및 SDK 36으로 실행하세요.

```sh
sh gradlew -PrunscopeUsb=true :app:assembleDebug
```

Windows에서는 `.\gradlew.bat -PrunscopeUsb=true :app:assembleDebug`를 사용합니다. 결과는 `app/build/outputs/apk/debug/app-debug.apk`에 생성됩니다. 직접 빌드한 APK는 로컬 디버그 서명을 사용하므로 위 파일의 인증서와 해시가 다릅니다.

[화면과 실제 분석 예시](README.md) · [성능 검증표](validation.md)
