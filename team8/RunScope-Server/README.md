# RunScope Team 분석 서버

[팀 시연판 설치](../README.md) · [서버 설정](docs/SETUP.md) · [API](docs/API.md) · [결과 형식](docs/DATA_CONTRACT.md) · [구조](docs/ARCHITECTURE.md) · [테스트](docs/TESTING.md)

| 용도 | 실행 방법 | 연결 | 결과 |
| --- | --- | --- | --- |
| Android Studio 에뮬레이터 | 상위 폴더의 `02_START` | PC의 HTTPS `127.0.0.1:8445` | 실제 분석 |
| Windows와 휴대폰 | [Wi-Fi 설정](docs/WIFI.md) 후 `wifi.py` | 사설망 HTTPS 8443 | 실제 분석 |
| Windows에서 API 연습 | `setup.bat` 후 `start_mock.bat` | HTTP `127.0.0.1:8000/docs` | 기본 설정에서 예시 A |

실제 분석은 PC에서 실행합니다. 판독에 필요한 조건을 충족하지 못하면 사유를 반환합니다. Swagger 연습은 서버 창에 표시된 키를 **Authorize**에 넣고 API 순서대로 실행하세요. 종료할 때는 서버 창에서 Ctrl+C를 누릅니다.

## 저장 위치

사용자별 폴더는 Windows의 `%LOCALAPPDATA%\RunScopeTeam`, macOS의 `~/Library/Application Support/RunScopeTeam`입니다. 여기에 인증서와 로그, 임시 업로드를 보관합니다. 에뮬레이터는 이 폴더의 `emulator.real.db`와 `emulator-uploads-real`을 사용합니다. Wi-Fi는 서버 폴더의 `storage/wifi.real.db`, 기본 모의 서버는 `storage/jobs.db`를 사용합니다.

삭제 요청이 전달되지 않으면 결과와 메타데이터가 남을 수 있습니다. 동기화 폴더를 피하고 동의받은 테스트 영상만 사용하세요. 외부에 포트를 열거나 개인 키를 공유하지 마세요.

## PC 영상과 갤러리

에뮬레이터 서버 실행 시 처음이거나 저장한 폴더가 이동·삭제되었거나 읽을 수 없으면 폴더 선택 창이 열립니다. 폴더를 선택하면 설정을 저장하고 서버가 이어서 시작됩니다. 취소하면 설정을 그대로 두고 시작을 중단합니다. 정상 폴더를 변경할 때만 상위 폴더의 `04_FOLDER` 실행 파일을 사용합니다. 설정은 사용자별 로컬 파일에 저장되며 목록을 다시 열면 반영됩니다. 폴더 바로 아래 MP4, MOV만 표시하고 업로드 크기 제한을 적용합니다. 로컬 에뮬레이터 서버만 목록과 메타데이터를 제공하며 PC 원본은 삭제하지 않습니다. 이 PC의 다른 로컬 프로세스에서도 목록에 접근할 수 있으니 테스트용 폴더를 지정하세요.

에뮬레이터 서버 실행 중 ADB로 에뮬레이터의 Download, Movies 바로 아래 shell 소유의 저장 대기 영상만 검색합니다. 크기와 수정 시간이 6초 이상 같으면 등록하고 미디어 스캔을 요청합니다. 갤러리를 닫았다가 다시 열어 확인하세요. 실제 스마트폰은 대상에서 제외됩니다.
