# 설치
현재 폴더에서 setup.bat으로 가상환경과 requirements.txt를 설치합니다. Windows Python 3.13 기준이며 Anaconda와 Android SDK는 모의 서버에 필요하지 않습니다.

모델 확인은 PowerShell에서 .\.venv\Scripts\python.exe check_models.py 로 실행합니다. 인접한 RunScope-Python의 mobile/asset_hashes.json을 기준으로 SHA-256을 대조합니다. 다른 모델 위치는 환경변수 RUNSCOPE_ASSET_ROOT로 지정합니다. MISSING 또는 HASH_MISMATCH는 실행 준비 미완료입니다. hybrid_v1.json의 줄바꿈만 다르면 storage/runtime에 검증된 LF 사본을 생성합니다. 이 사본은 서버의 python_backend를 통해서만 적용됩니다.
