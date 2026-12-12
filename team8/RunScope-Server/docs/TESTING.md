# 테스트

## 서버

[설치](SETUP.md)에 사용한 분석용 가상환경에서 `RunScope-Server`로 이동해 `python -m pytest -q`를 실행합니다. 임시 DB와 합성 영상으로 접수, 취소, 삭제, 재시작, 인증과 결과 형식을 검사합니다. 실제 분석 경로에서는 25fps의 짧은 영상이 `VIDEO_TOO_SHORT`로 보류되는지 확인합니다.

Swagger에서는 [API 순서](API.md)에 따라 실행합니다. 완료 후 취소는 409, 삭제 후 조회는 404가 반환됩니다.

## Android

인증서를 준비한 뒤 [Android 프로젝트](../../RunScope-Kotlin/android/)에서 `gradlew.bat :app:testDebugUnitTest` 또는 `sh gradlew :app:testDebugUnitTest`를 실행합니다. 기본 테스트는 네트워크 없이 낮은 프레임 속도 안내와 예시·다른 작업 응답 거부를 검사합니다.

Wi-Fi 왕복 테스트는 별도 승인 기기로 등록할 수 있는 **테스트 전용 서버**에서만 진행합니다. 기존 휴대폰의 승인 정보를 덮어쓰지 마세요. [Wi-Fi 서버](WIFI.md)를 시작한 뒤 테스트 환경에서 `TEST_DEVICE`에 테스트 전용 소문자 UUID, `RUNSCOPE_WIFI_TEST`에 `1`을 지정합니다. 서버의 공개 인증서가 기본 위치에 없으면 `RUNSCOPE_PAIR_CERT`에 경로를 지정합니다. 변경된 환경이 적용되도록 위 명령에 `--rerun-tasks`를 추가하고 서버에서 해당 요청을 승인합니다.

왕복 테스트는 저장소의 10fps 합성 영상만 전송합니다. 실제 분석 응답이 같은 작업의 `live`이고 `VIDEO_FPS_TOO_LOW`로 보류되는지 확인한 뒤 삭제를 요청합니다. 정상 러닝 영상의 네 장면과 점수는 별도로 검증합니다.
