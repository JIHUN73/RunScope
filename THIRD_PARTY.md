# 외부 구성 요소와 데이터 출처

## 빌드와 분석

- [Gradle Wrapper 8.11.1](https://github.com/gradle/gradle/tree/v8.11.1) 원본은 Apache License 2.0으로 제공됩니다. [라이선스](licenses/Gradle-LICENSE.txt)와 [고지문](licenses/Gradle-NOTICE.txt)을 함께 제공합니다.
- [Google MediaPipe Pose Landmarker Full](https://ai.google.dev/edge/mediapipe/solutions/vision/pose_landmarker)은 설치 시 Google 서버에서 받습니다. 저장소에는 다운로드 주소와 검증용 SHA-256만 포함됩니다. [오프라인 준비](models/README.md)도 가능합니다.
- Android와 Python의 외부 의존성은 각 빌드 설정과 requirements.txt에 기록했습니다. 외부 동영상은 링크로만 제공합니다.
- 팀에서 학습한 Ridge와 TCN 및 기기용 변환 결과를 포함합니다. 실험용 KTH 이벤트 분류기는 학습 코드와 평가 기록만 남겼습니다. KTH 원본 영상과 해당 가중치는 배포하지 않습니다.

## 연구 데이터

아래 자료에서 실험에 필요한 관절·시점 특징을 계산하고 모델을 학습하거나 조건별 통계를 만들었습니다. 포함된 표와 모델은 프로젝트에서 가공한 결과입니다. 원본 영상, 개인별 관측치와 원본 데이터 압축 파일은 각 제공처에서 별도로 구해야 합니다.

| 자료 | 제공자 | 이용 조건 |
| --- | --- | --- |
| [Twente RGB](https://doi.org/10.5281/zenodo.6644593) · [개별 처리 자료](https://doi.org/10.5281/zenodo.7422031) | Huawei Wang | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |
| [Twente 운동역학·근전도](https://doi.org/10.5281/zenodo.6457662) | Huawei Wang, Akash Basu, Guillaume Durandau, Massimo Sartori | [CC BY 3.0 NL](https://creativecommons.org/licenses/by/3.0/nl/) |
| [속도별 달리기 생체역학](https://doi.org/10.6084/m9.figshare.4543435) | Reginaldo Fukuchi, Claudiane Fukuchi, Marcos Duarte | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |
| [접지 및 이지 시점](https://doi.org/10.17632/pxy6j5hyjz.1) | Deborah King | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |
| [환경별 하지 운동학과 운동역학](https://doi.org/10.6084/m9.figshare.c.5175254.v1) | Emma Reznick, Kyle Embry, Ross Neuman, Edgar Bolivar, Nicholas Fey, Robert Gregg | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |
| [트레드밀·실내·실외 달리기](https://doi.org/10.5281/zenodo.16541185) | Lauren M. Baker, Fabian C. Weigend, Krithika Swaminathan, Daekyum Kim, Andrew Ching, Daniel E. Lieberman, Conor J. Walsh | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) |

연구 폴더에는 실험 당시 작성한 자료 조사 기록이 있습니다. 위 표는 각 DOI의 공개 메타데이터를 기준으로 정리했습니다. 라이선스는 해당 자료에 각각 적용됩니다. 자료 제공자는 이 프로젝트의 평가 결과나 앱을 보증하지 않습니다.
