# 발표용 RunScope Android 앱을 팀원 Mac에서 실행하기

> 통합본에서는 최상위 폴더의 `prepare.py`를 먼저 실행하세요. 실행 순서는 [시작 안내](../../QUICKSTART.md)를 참고하세요. 연구 기록의 원본 영상과 개별 관측 자료는 별도 준비가 필요합니다.

이 문서는 발표 당시의 **Compose 앱**과 Mac 분석 환경을 설명한다. 현재 PC 연동 앱은 [Android 안내](../../android/README.md)를 참고한다. Android에서 영상을 고르면 USB로 연결된 Mac이 자세를 분석하고, 앱에 최고·최저 보폭과 각 장면의 점수·체크리스트를 돌려준다. 실제 기기와 Android Studio 에뮬레이터 모두 사용할 수 있다.

## 1. 최초 설치

아래 순서는 Apple Silicon(M 시리즈) Mac과 Python 3.13 기준이다. Homebrew가 없다면 [Homebrew 설치 안내](https://brew.sh/)에 따라 설치한 뒤 새 터미널을 연다. Git 개발 도구가 필요하다는 macOS 창이 뜨면 설치한다.

1. Android Studio를 설치한다. **SDK Manager**에서 Android SDK Platform 35, Android SDK Build-Tools 35.0.0, Android SDK Platform-Tools를 설치한다. 에뮬레이터를 사용할 팀원은 Android Emulator와 ARM64 시스템 이미지도 설치한다. 빌드는 Android Studio에 포함된 JDK와 프로젝트의 Gradle Wrapper를 사용한다.
2. 통합본 루트에서 `python3 prepare.py`로 모델을 배치한 뒤 `research`에서 실행한다. 이 폴더는 초기 연동 기록이다. Compose 패치 재현에는 해당 Android 리비전의 저장소 경로를 `RUNSCOPE_ANDROID_REPO`로 지정해야 한다. 현재 버전 설치는 통합본 QUICKSTART.md를 따른다.

```bash
python3.13 -m venv .venv
.venv/bin/python -m pip install -r mobile/requirements.txt
.venv/bin/python -m pip check
```

## 2. 발표 때 실행

1. **실제 Android**는 개발자 옵션에서 USB 디버깅을 켜고 데이터 전송용 케이블로 Mac에 연결한다. 기기에서 이 Mac의 디버깅을 허용한다. **에뮬레이터**는 Android Studio → Device Manager에서 기기를 하나 시작한다. 분석할 측면 러닝 영상을 기기에 저장한다. 에뮬레이터에서는 MP4를 기기 창에 끌어 놓으면 Downloads에서 선택할 수 있다.
2. 저장소 루트에서 아래 명령을 실행하거나 Finder에서 `mobile/RunScope.command`를 더블클릭한다. 첫 실행은 원본 앱을 받아 APK를 빌드하고 설치하므로 인터넷 연결이 필요하다. 이후에는 만들어 둔 APK를 사용한다.

```bash
./mobile/RunScope.command
```

3. Mac 터미널에 **연결 코드**가 뜨면 창을 열어 둔다. 앱에서 **영상 준비 → 영상 선택 및 분석 → 영상 선택**을 누르고 트레드밀 표시 속도(km/h)와 연결 코드를 입력한다. **분석하기 → 내 리포트**에서 최고·최저 보폭, 착지·제동·추진·회복의 장면 점수와 체크리스트를 확인한다. 양발과 전신이 보이는 측면 영상(20 fps 이상, 연속 달리기 3초 이상)을 사용한다. 최대 첫 15초를 분석한다.
4. 발표를 마치면 Mac 터미널에서 **Ctrl+C**로 종료한다. 다시 발표할 때는 기기를 연결하고 2번부터 시작한다.

### 연결 확인

- **기기를 못 찾는 경우** Android Studio의 기본 SDK를 사용한다면 `"$HOME/Library/Android/sdk/platform-tools/adb" devices`를 실행한다. 한 대가 `device`로 표시되면 실행 파일을 다시 연다. `unauthorized`이면 기기 화면의 RSA 승인 창을 확인한다. 다른 기기와 에뮬레이터가 함께 연결되어 있으면 하나만 남긴다. SDK를 별도 위치에 설치한 경우에만 `ANDROID_HOME`을 그 위치로 설정한다.
- **모바일 기기 없이 연습**할 때는 같은 실행 파일을 열고 Mac에서 [로컬 분석 화면](http://127.0.0.1:8765)에 접속한다. 발표 앱과 같은 Mac 분석 서버에 영상을 제출할 수 있다.
- **기존 앱과 서명이 다르다는 오류**가 나오면 새 에뮬레이터에 설치하는 것이 가장 간단하다. 팀원마다 로컬 디버그 서명이 다를 수 있다.
- **Repository not found**가 나오면 `gh auth status`와 위 두 비공개 저장소 접근 권한을 확인한다. **8765 포트가 이미 사용 중**이면 먼저 열린 RunScope 서버 터미널을 종료한다.

서버는 루프백에만 바인딩되며 Android는 ADB reverse로 연결한다. 앱은 Android Keystore로 암호화한 연결 코드를, 같은 Mac 브라우저는 30일 동안 HttpOnly 쿠키를 사용한다. Mac의 연결 코드는 사용자 전용 `~/Library/Application Support/RunScope/pairing.key`에 저장된다. 업로드한 영상은 요청별 임시 폴더에서 처리 후 삭제한다.

## 설치 검증 예시

Apple Silicon Mac의 새 폴더와 독립 Python 3.13 환경에서 Release 모델 ZIP을 풀고 APK를 빌드했다. Android 에뮬레이터의 갤러리에서 Twente Subj04 run99 측면 12초 클립을 선택해 9.9 km/h로 분석했을 때 **30보폭 검출, 25세트 채점, 최고 T009 왼발 100점, 최저 T030 오른발 50점**이 리포트에 표시됐다. 이 숫자는 해당 예시 영상으로 설치를 검증한 결과다.

## 분석 및 점수

첫 15초 이내 구간을 30 Hz로 표본화하고 원본 프레임 번호와 표시 시각을 함께 보관한다. MediaPipe 33점에서 후보 보폭을 찾고 Ridge 경계와 TCN 단계 확률을 hybrid_v1 가중치로 결합해 단조 순서로 디코딩한다. 카드의 F 번호는 1부터 시작하는 원본 프레임 번호다. 회복 경계는 참고용이다.

착지 기준 충족률은 각 예측 착지 프레임에서 해당 발 무릎–발목 선이 영상 수직선에서 8도 이내인 비율이다. 유효한 보폭이 5개 이상일 때만 표시하며 관련 점의 visibility가 0.5 미만이면 계산에서 제외한다. 8도와 최소 보폭 수는 프로젝트의 탐색적 자세 규칙에서 가져왔다. 이 비율은 측면 2D 참고 지표로, 검증된 종합 자세 점수나 F1로 해석할 수 없다. 정답 없는 업로드에는 F1을 제공하지 않는다. 기존 파일 분석과 표본화·리사이즈가 달라 보폭 수나 결과가 달라질 수 있다.

## 모델 준비

기본 모델 경로는 이 저장소 루트다. 모델을 다른 곳에 보관하는 기존 환경은 선택적으로 `RUNSCOPE_ASSET_ROOT`를, 별도 Python 환경은 `RUNSCOPE_PYTHON`을 지정할 수 있다.

- experiments/pose_foot_keypoints_v1/models/pose_landmarker_full.task
- experiments/boundary_regression_v1/artifacts/boundary_regression_v1.joblib
- experiments/temporal_tcn_v1/artifacts/temporal_tcn_v1.pt

혼합 설정은 체크아웃의 experiments/hybrid_v1/artifacts/hybrid_v1.json을 사용한다. 파일 해시는 asset_hashes.json으로 검사한다. 코드만 배포하며 영상, 판독 라벨, 서명키는 포함하지 않는다.

## 대표 세트와 장면 점수

같은 발의 연속된 착지·제동·추진·회복 장면에 각 3개의 동작 체크를 표시한다. 장면 점수는 3개 충족률을 정수로 반올림한다. 누락이 있으면 해당 장면의 점수를 보류한다. 대표 세트는 네 원본 프레임이 모두 다르고 12개 항목을 전부 측정한 보폭 중 충족률이 가장 높은 보폭이다. 동점이면 먼저 착지한 보폭을 선택한다. 착지는 최근접 프레임, 제동은 최대 무릎 굽힘 장면, 추진·회복은 구간 중간 장면을 사용한다.

착지의 정강이 기울기 8°와 제동의 무릎 굽힘 40°는 기존 프로젝트의 탐색적 기준이다. 나머지는 측면 2D 키포인트의 상대 위치와 이동 부호에 대한 관찰 항목이다. 작은 움직임은 추적 오차에 민감하며, 미충족이 나쁜 자세를 뜻하지 않는다. 회복 시작은 추정한 이지 경계이므로 특히 주의한다. 세트 점수, 영상 전체 착지 기준 충족률, 검출 모델의 F1은 서로 다른 지표다.

결과 화면의 최저점 보폭은 최고점과 같은 완전한 세트 중에서 선택한다. 단계별 최저점은 각 단계에서 3개 항목을 모두 채점한 장면을 전체 보폭에서 따로 찾는다. 동점이면 이른 시각을 표시하며 각 카드에는 보폭 ID와 발을 표시한다.

## 기존 Compose 앱과의 연결

기본 Android 진입점은 원본 앱의 영상 준비 탭이다. 영상 선택 및 분석 → 갤러리·속도·연결 코드 입력 → 분석하기 → 내 리포트로 이동한다. 최고 보폭, 최저 보폭, 단계별 최저를 전환하고 각 장면을 눌러 확대할 수 있다. 예시 리포트는 별도로 유지된다. 실제 분석 결과는 메모리에서만 보관한다. 앱을 완전히 종료하면 새로 분석해야 한다.

개인 저장소에는 원본 저장소의 지정 리비전에 적용할 연결 변경분과 신규 Kotlin 화면을 보관한다. 빌드 때 원본에 대한 읽기 권한이 필요하다. 샘플 이미지나 사용자 영상은 이 연결 변경분에 포함하지 않는다. 앱 패키지는 원본과 같은 app.runscope.mobile이며 서명이 다른 기존 앱에는 덮어설치할 수 없다.
