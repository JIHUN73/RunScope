# 서버 준비

## 실제 분석

1. [시작 안내](../../../QUICKSTART.md)에 따라 저장소 최상위에서 `prepare.py`를 실행합니다.
2. [팀 시연판 설치](../../README.md)의 필수 프로그램을 준비합니다. `team8`의 `01_SETUP.bat` 또는 `01_SETUP.command`가 서버와 분석 모듈의 의존성을 같은 가상환경에 설치하고 모델 검증, 인증서 생성, APK 빌드를 수행합니다.
3. 에뮬레이터는 `02_START`로 시작합니다. Windows 휴대폰 연동은 아래 명령을 **RunScope-Server 폴더**에서 PowerShell로 실행한 뒤 [첫 연결](WIFI.md)을 진행합니다.

```powershell
& "$env:LOCALAPPDATA\RunScopeTeam\venv\Scripts\python.exe" wifi.py
```

분석에 사용할 가상환경에서 `python check_models.py`를 실행하면 모델 해시를 다시 확인할 수 있습니다. `MISSING` 또는 `HASH_MISMATCH`가 나오면 모델 배치부터 확인하세요. 인증서는 `python wifi.py --prepare`로 준비할 수 있습니다. 인증서를 바꾸면 앱도 다시 빌드해야 합니다.

## Windows에서 API만 연습하기

Python 3.13을 준비하고 이 폴더에서 `setup.bat`을 실행하면 서버 전용 `.venv`가 생성됩니다. `start_mock.bat`은 기본 설정에서 모델 없이 예시 결과를 반환합니다. 이 가상환경에는 분석 모듈의 의존성이 빠져 있으므로 실제 분석은 위의 설치 절차를 따릅니다.

업로드 한도는 기본 50 MiB입니다. 서버 폴더의 `.env`에 `MAX_UPLOAD_MB`를 1~50의 정수로 설정할 수 있고 환경변수가 우선합니다.
