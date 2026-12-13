# RunScope 0.13.0 사용 화면과 분석 예시

[실제 분석 요약 JSON](analysis-example.json) · [최종 성능 검증표](validation.md) · [설치와 실행](install.md)

앱의 **홈 → 예시 리포트 보기**에서 PC 연결이나 영상 선택 없이 네 단계의 판정과 추천을 살펴볼 수 있습니다. 직접 촬영한 영상을 분석할 때는 USB 또는 같은 Wi-Fi로 PC 실행기를 연결합니다.

## 실제 분석 시연

[시연 영상 보기](runscope-demo.mp4) · [MP4 다운로드](https://github.com/JIHUN73/RunScope/raw/main/docs/review/runscope-demo.mp4) · [보폭 비교 GIF](stride-comparison.gif)

Android 16 에뮬레이터에 공개 APK를 설치하고 PC의 FastAPI 서버에 연결했습니다. 에뮬레이터에서 USB 연결을 시험하기 위해 ADB로 로컬 포트를 연결했습니다. 분석기는 실제 영상을 처리했고 앱에 표시된 결과를 녹화했습니다. 영상 선택과 분석 중의 대기 시간은 줄였습니다.

| 영상 위치 | 확인할 내용 |
| --- | --- |
| 00:00 | PC 연결 상태 확인, 측면 영상 선택과 트레드밀 속도 10 km/h 입력 |
| 00:17 | 영상 전송과 PC 분석 진행 상태 |
| 00:23 | 검출한 35보폭 중 24보폭 채점, 최고 91.7점과 평균 57.3점 확인 |
| 00:30 | 최고점과 최저점 보폭의 네 단계 비교 |
| 00:40 | 착지 순간 정강이 기울기 확인과 관절선 확대 |
| 00:54 | 확인이 필요한 항목에 맞춘 추천 영상과 재생 시작 지점 |

시연에는 얼굴 부분과 음성을 미리 제거한 15초 영상을 사용했습니다. 아래 **영상 A**는 [성능 검증표](validation.md)의 별도 입력입니다. 앱에 내장된 **예시 리포트**는 가상 데이터를 사용합니다.

## 실제 영상 A 분석 결과

PC 분석기가 보폭 39개를 찾았고, 이 중 30개를 채점했습니다. **판독 가능한 보폭의 평균은 60.6점**입니다. 가장 높은 점수를 받은 대표 보폭은 12개 항목 중 10개를 충족해 83.3점입니다. 대표 보폭만 보면 반복 동작 전체의 점수보다 높게 보일 수 있습니다.

| 단계 | 점수 | 충족한 항목 | 확인이 필요한 항목 |
| --- | ---: | --- | --- |
| 착지 | 100 | 정강이가 수직에 가까움 · 착지 순간 무릎이 골반 앞에 위치 · 직전 프레임보다 뒤꿈치가 낮아짐 | 없음 |
| 제동 | 67 | 착지보다 골반이 낮아짐 · 착지보다 무릎이 발목 앞으로 이동 | 제동 중 무릎 굽힘 |
| 추진 | 67 | 발목이 골반 뒤에 위치 · 뒤꿈치가 발끝보다 높이 위치 | 제동 장면보다 무릎이 펴짐 |
| 회복 | 100 | 회복 시작보다 발목이 앞으로 이동 · 회복 시작보다 무릎이 앞으로 이동 · 회복 시작보다 뒤꿈치가 올라감 | 없음 |

대표 보폭에서 확인이 필요한 두 항목을 바탕으로 ‘착지 후 무릎 굽힘’과 ‘지면을 밀 때 무릎 펴기’를 추천했습니다. 두 항목은 같은 외부 영상에서 서로 다른 시점을 안내합니다.

[요약 JSON](analysis-example.json)은 실제 분석 응답에서 보폭 수, 점수, 판정과 추천 설명을 추렸습니다. `pass`는 기준 충족, `review`는 확인 필요를 뜻합니다. 원본 영상, 장면 사진, 관절 좌표와 작업 식별자는 제외했습니다. 분석 API의 전체 응답 형식은 [서버 코드](https://github.com/JIHUN73/RunScope/blob/333764ba28d61f2ce8ad8ac35f3d720d366429d2/pc/runtime/RunScope-Server/live_job.py)에서 확인할 수 있습니다.

## 앱 화면 15장

Android 16 에뮬레이터에서 촬영했습니다. **아래 화면은 앱에 내장된 가상 리포트**입니다. 평균 80.6점, 판독 가능 24개로 위 실제 영상 A와 구분됩니다. 각 이미지를 누르면 원본 크기로 볼 수 있습니다.

### 영상 준비

| 첫 실행 안내 | 홈과 PC 연결 | 촬영 가이드 |
| :---: | :---: | :---: |
| [<img src="../screenshots/welcome.png" width="210" alt="첫 실행 안내">](../screenshots/welcome.png) | [<img src="../screenshots/home.png" width="210" alt="홈과 PC 연결">](../screenshots/home.png) | [<img src="../screenshots/guide.png" width="210" alt="촬영 가이드">](../screenshots/guide.png) |

### 연결과 리포트

| Wi-Fi 연결 코드 입력 | 영상 선택 전 | 예시 리포트 |
| :---: | :---: | :---: |
| [<img src="../screenshots/wifi.png" width="210" alt="Wi-Fi 연결 코드 입력">](../screenshots/wifi.png) | [<img src="../screenshots/prepare.png" width="210" alt="영상 선택 전">](../screenshots/prepare.png) | [<img src="../screenshots/report.png" width="210" alt="예시 리포트">](../screenshots/report.png) |

### 보폭별 비교

| 최고·최저 보폭 비교 | 전체 보폭별 확인 빈도 | 케이던스 설명 |
| :---: | :---: | :---: |
| [<img src="../screenshots/compare.png" width="210" alt="최고·최저 보폭 비교">](../screenshots/compare.png) | [<img src="../screenshots/summary.png" width="210" alt="전체 보폭별 확인 빈도">](../screenshots/summary.png) | [<img src="../screenshots/cadence.png" width="210" alt="케이던스 설명">](../screenshots/cadence.png) |

### 단계별 피드백

| 제동 장면과 관절선 | 측정값과 판정 기준 | 관련 영상 목록 |
| :---: | :---: | :---: |
| [<img src="../screenshots/phase.png" width="210" alt="제동 장면과 관절선">](../screenshots/phase.png) | [<img src="../screenshots/checks.png" width="210" alt="측정값과 판정 기준">](../screenshots/checks.png) | [<img src="../screenshots/videos.png" width="210" alt="관련 영상 목록">](../screenshots/videos.png) |

### 맞춤 안내와 설정

| 맞춤 피드백 | 연결 설정과 사용 안내 | 개인정보 및 기록 관리 |
| :---: | :---: | :---: |
| [<img src="../screenshots/feedback.png" width="210" alt="맞춤 피드백">](../screenshots/feedback.png) | [<img src="../screenshots/settings.png" width="210" alt="연결 설정과 사용 안내">](../screenshots/settings.png) | [<img src="../screenshots/privacy.png" width="210" alt="개인정보 및 기록 관리">](../screenshots/privacy.png) |
