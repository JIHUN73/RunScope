# RunScope 무선 모의 분석 앱

> 통합본에서는 최상위 폴더의 `prepare.py`를 먼저 실행하세요. 실행 순서는 [시작 안내](../../../QUICKSTART.md)를 참고하세요. 예시 장면은 단계별 도식으로 교체했습니다.

이 PC에서 빌드한 app-debug.apk를 휴대폰에 설치합니다. PC와 휴대폰을 같은 Wi-Fi에 연결하거나 휴대폰에서 개인 핫스팟을 켜고 PC를 연결합니다. PC에서 RunScope-Server/start_wifi.bat을 실행합니다. 앱에서 영상과 속도를 입력한 뒤 모의 분석을 시작합니다. 최초 요청 때 PC 창에 나타난 주소가 내 휴대폰이면 Y와 Enter를 누릅니다. 15초가 지나면 앱에서 다시 시도합니다.

앱은 서버의 예시 A 수치와 내장 이미지를 표시합니다. 메모와 리포트는 기기에 저장하며 처리 후 서버 기록 삭제를 요청합니다. 연결 중단 시 삭제가 지연되거나 서버에 남을 수 있습니다. 실제 분석 기능은 포함되지 않습니다.

빌드 PC의 RunScope-Server 가상환경에서 python wifi.py --prepare 를 실행한 뒤 Windows JDK 17 및 Android SDK 35로 gradlew.bat "-Pandroid.overridePathCheck=true" assembleDebug 를 실행하세요. APK에는 해당 PC의 공개 인증서가 포함됩니다. 기기 식별 값은 최초 실행 시 생성됩니다. 다른 PC나 새 인증서를 사용하면 다시 빌드합니다.
## Android Studio 가상 기기
PC에서 RunScope-Server/start_emulator.bat을 실행하고 이 android 폴더를 Android Studio로 엽니다. Gradle JDK는 17을 사용합니다. Pixel_5를 선택하고 app을 Run합니다. 갤러리에서 영상을 선택하고 속도를 넣은 후 모의 분석을 시작하면 앱이 가상 기기에서 https://10.0.2.2:8445 로 자동 연결합니다. 실제 휴대폰은 기존 Wi-Fi 탐색을 사용합니다. PC 인증서가 바뀌면 앱을 다시 빌드하세요.

### 에뮬레이터에서 PC 영상 사용
영상 준비 → PC에서 영상 선택 → 파일명 → 속도 입력 → 모의 분석 시작. 원본을 가상 기기로 전송하지 않습니다. PC 영상은 파일명과 길이·해상도를 표시하며 재생 미리보기는 갤러리 선택에서만 가능합니다.
