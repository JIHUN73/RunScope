# API 사용 순서
`GET /health`에서 분석 모드와 DB 상태를 확인합니다. Swagger 기본 모드에서는 서버 창의 키를 `X-RunScope-Key`에 넣습니다. Wi-Fi는 같은 헤더로 승인된 기기를 확인하며 에뮬레이터는 로컬 접근만 허용합니다. POST에는 Content-Length가 필요합니다.

1. POST /api/v1/videos — multipart video(MP4/MOV), speed_kmh(0 초과 40 이하). 201 응답의 video_id를 복사합니다.
2. POST /api/v1/analyses — {"video_id":"발급된 값"}을 보냅니다. 반환된 job_id는 video_id와 동일합니다. 같은 작업을 다시 요청해도 중복 등록되지 않습니다.
3. GET /api/v1/analyses/{job_id}/status — QUEUED → PROCESSING → COMPLETED. progress는 작업 단계 표시이며 남은 시간을 뜻하지 않습니다. processing_time은 대기 시간을 제외한 초 단위입니다. FAILED, CANCELLED, REUPLOAD_REQUIRED가 나오면 조회 반복을 중단합니다.
4. GET /api/v1/analyses/{job_id}/result — 완료 후 [결과 형식](DATA_CONTRACT.md)에 따라 JSON v2의 quality_gate를 확인합니다. 판독이 보류돼도 작업 상태는 COMPLETED입니다. 이전 버전 기록은 저장된 형식 그대로 반환합니다.
5. POST /api/v1/analyses/{job_id}/cancel — 업로드 직후, 대기 또는 처리 중 취소합니다. 완료 후에는 409입니다.
6. DELETE /api/v1/analyses/{job_id} — 파일과 기록 삭제, 반복 요청도 204입니다.

오류는 error_code, detail, message, retryable을 확인합니다. 401은 재인증, 404는 ID 확인, 409는 상태 확인, 411은 길이 헤더 확인, 413은 용량 축소, 422는 입력·영상 확인, 507은 저장 공간 확인이 필요합니다.
