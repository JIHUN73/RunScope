# RunScope Team Android 앱

[팀 시연판 설치](../../README.md) · [서버 설정](../../RunScope-Server/docs/SETUP.md) · [분석 결과](../../RunScope-Server/docs/DATA_CONTRACT.md)

이 앱은 선택한 영상과 트레드밀 속도를 PC로 보내 분석합니다. 판독이 가능하면 대표 보폭의 착지, 제동, 추진, 회복 장면과 체크 결과를 표시합니다. 보류된 경우에는 재촬영이나 영상 선택에 필요한 안내를 표시합니다.

## Android Studio 에뮬레이터

1. 저장소 최상위에서 `prepare.py`를 실행하고 `team8`의 `01_SETUP`으로 설치한 뒤 `02_START`로 서버와 앱을 실행합니다.
2. **영상 준비**에서 PC 영상 또는 가상 기기 갤러리의 영상을 선택합니다. PC 영상은 파일명과 메타데이터로 확인하고 갤러리 영상은 재생해 확인할 수 있습니다.
3. 속도를 입력하고 분석을 시작합니다. 앱은 `https://10.0.2.2:8445`를 통해 같은 PC의 서버에 연결합니다.

## 실제 휴대폰

Windows에서 [Wi-Fi 안내](../../RunScope-Server/docs/WIFI.md)를 따릅니다. APK에는 빌드한 PC의 공개 인증서가 들어갑니다. PC나 인증서를 교체하면 다시 빌드합니다. 메모와 리포트는 기기에 저장되며 처리 후 서버에 삭제를 요청합니다. 연결이 끊기면 서버에 기록이 남을 수 있습니다.

직접 빌드할 때는 JDK 17 또는 21과 Android SDK Platform 36을 준비합니다. 서버 가상환경에서 `python wifi.py --prepare`로 인증서를 생성한 뒤 이 폴더에서 Windows는 `gradlew.bat assembleDebug`, macOS는 `sh gradlew assembleDebug`를 실행합니다. 공개 인증서 경로는 `RUNSCOPE_PAIR_CERT`로 지정할 수 있습니다.
