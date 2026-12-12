# API 사용 순서
GET /health는 인증 없이 mode와 DB 연결을 확인합니다. /api/v1 요청에는 X-RunScope-Key가 필요합니다. POST는 Content-Length를 보내야 합니다.

1. POST /api/v1/videos — multipart video(MP4/MOV), speed_kmh(0 초과 40 이하). 201 응답의 video_id를 복사합니다.
2. POST /api/v1/analyses — {"video_id":"발급된 값"}을 보냅니다. 반환된 job_id는 video_id와 동일합니다. 같은 작업을 다시 요청해도 중복 등록되지 않습니다.
3. GET /api/v1/analyses/{job_id}/status — QUEUED → PROCESSING → COMPLETED. progress는 모의 진행률, processing_time은 대기 제외 초 단위입니다.
4. GET /api/v1/analyses/{job_id}/result — 완료 후 JSON v2를 받습니다. 이전 버전 기록은 저장된 형식 그대로 반환합니다.
5. POST /api/v1/analyses/{job_id}/cancel — 업로드 직후, 대기 또는 처리 중 취소합니다. 완료 후에는 409입니다.
6. DELETE /api/v1/analyses/{job_id} — 파일과 기록 삭제, 반복 요청도 204입니다.

오류는 error_code, detail, message, retryable을 확인합니다. 401은 재인증, 404는 ID 확인, 409는 상태 확인, 411은 길이 헤더 확인, 413은 용량 축소, 422는 입력·영상 확인, 507은 저장 공간 확인이 필요합니다.
