# 구성과 경계
launch.py가 포트를 선점한 다음 Uvicorn을 시작합니다. Guard가 요청 인증과 크기를 검사하고 routes가 영상 검사 및 접수를 맡습니다. SQLite의 jobs, video_info, queue를 단일 Worker가 사용합니다. 프로세스를 여러 개 띄우지 마세요.

첫 프레임과 길이 1초 이상인 영상의 50%, 90% 근처를 디코딩합니다. 전신 인식 또는 자세 평가를 의미하지 않습니다. 모의 작업은 약 2초입니다. 서버 시작 시 PROCESSING은 대기열로 돌아갑니다. 기존 원본 없는 미완료 작업은 REUPLOAD_REQUIRED입니다.

실행 중인 Worker는 MockAnalyzer만 사용합니다. python_backend는 별도 분석 프로세스에서 사용할 연결 함수입니다. 실제 연결 시 장시간의 추론은 Worker 잠금 밖으로 분리하고 취소와 자원 정리를 재검증해야 합니다.
