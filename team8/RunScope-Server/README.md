# RunScope 2차 로컬 모의 서버

## 실행
1. Windows Python 3.13에서 최초 설치 또는 패키지 변경 시 setup.bat을 실행합니다.
2. 기존 서버를 Ctrl+C로 종료하고 start_mock.bat을 한 번만 실행합니다. 127.0.0.1:8000 전용입니다.
3. 터미널의 X-RunScope-Key 뒤 값만 복사합니다. http://127.0.0.1:8000/docs 에서 Authorize → Value → Authorize → Close 순서로 입력합니다. 재실행하면 코드가 바뀝니다.
4. 각 항목의 Try it out과 Execute로 [API 순서](docs/API.md)를 따라갑니다. 실제 AI 평가가 아닌 Kotlin 예시 A를 반환합니다.
5. run_tests.bat으로 점검합니다. 모델 파일은 모의 테스트에 필요하지 않습니다.

## 설정과 보관
.env.example을 .env로 복사하면 MAX_UPLOAD_MB를 1~50 MiB로 조정할 수 있습니다. 환경변수가 우선합니다. ANALYSIS_MODE는 mock만 지원합니다.
영상은 %LOCALAPPDATA%\RunScopeTeam\uploads에 임시 저장됩니다. 완료·취소·삭제 시 정리하고 미요청 업로드는 24시간 경과 후 서버 실행 중 정리합니다. 결과와 메타데이터는 프로젝트의 storage/jobs.db에 삭제 요청 전까지 남습니다. OneDrive 동기화 가능성이 있어 동의받은 테스트 데이터만 사용하세요.
요청 시간과 상태 로그는 %LOCALAPPDATA%\RunScopeTeam\logs\server.log에 남습니다. 순환 로그는 파일당 약 1MB, 이전 파일 3개까지 유지합니다.
단일 사용자 로컬 시연용으로 연결 코드를 다른 사람에게 공개하거나 서버를 외부에 개방하지 마세요.

[구조](docs/ARCHITECTURE.md) · [데이터 규격](docs/DATA_CONTRACT.md) · [설치](docs/SETUP.md) · [검증](docs/TESTING.md)

## Wi-Fi 및 개인 핫스팟
일반 로컬 테스트는 start_mock.bat, 무선 앱 연동은 start_wifi.bat을 사용합니다. 서로 다른 DB를 사용합니다. 앱 설치와 무선 연결은 [무선 가이드](docs/WIFI.md)를 확인하세요.
## Android Studio 에뮬레이터
start_emulator.bat을 실행하고 Android Studio에서 가상 기기로 앱을 실행합니다. 서버는 HTTPS 127.0.0.1:8445에만 바인딩하며 별도의 기기 승인 없이 같은 PC에서 접근 가능합니다. 실제 휴대폰용 start_wifi.bat과 독립적으로 실행됩니다. storage/emulator.db 및 %LOCALAPPDATA%\RunScopeTeam\emulator-uploads를 사용합니다. 종료는 Ctrl+C입니다.

### PC 영상과 갤러리
start_emulator.bat 실행 시 처음이거나 저장한 폴더가 이동·삭제되었거나 읽을 수 없으면 폴더 선택 창이 열립니다. 폴더를 선택하면 설정을 저장하고 서버가 이어서 시작됩니다. 취소하면 설정을 그대로 두고 시작을 중단합니다. 정상 폴더를 변경할 때만 choose_video_folder.bat을 사용합니다. 설정은 사용자별 로컬 파일에 저장되며 목록을 다시 열면 반영됩니다.  바로 아래 MP4, MOV만 표시하고 업로드 크기 제한을 적용합니다. 로컬 에뮬레이터 서버만 목록과 메타데이터를 제공하며 PC 원본은 삭제하지 않습니다. 이 PC의 다른 로컬 프로세스에서도 목록에 접근할 수 있으니 테스트용 폴더를 지정하세요.

start_emulator.bat 실행 중 ADB로 에뮬레이터의 Download, Movies 바로 아래 shell 소유의 저장 대기 영상만 검색합니다. 크기와 수정 시간이 6초 이상 같으면 등록하고 미디어 스캔을 요청합니다. 갤러리를 닫았다가 다시 열어 확인하세요. 실제 스마트폰은 대상에서 제외됩니다.
