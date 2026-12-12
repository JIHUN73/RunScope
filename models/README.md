# 자세 추정 모델

저장소 루트에서 `python3 prepare.py`를 실행하세요. 모델이 없으면 [Google의 Pose Landmarker Full 파일](https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_full/float16/latest/pose_landmarker_full.task)을 받아 SHA-256을 확인합니다. 모델 준비 과정에서 영상이나 리포트를 전송하지 않습니다.

이미 파일이 있다면 이 폴더에 `pose_landmarker_full.task`로 넣고 같은 명령을 실행하세요. 검증에 실패하면 설치를 중단합니다. `python3 prepare.py --check`는 네트워크 연결 없이 배치 상태만 확인합니다.

기준 SHA-256은 `4eaa5eb7a98365221087693fcc286334cf0858e2eb6e15b506aa4a7ecdcec4ad`입니다.
