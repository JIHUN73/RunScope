"""Capture the PC analysis grid without saving original video or scene images."""
import argparse
import json
import os
import sys
import tempfile
from unittest.mock import patch
from pathlib import Path

from reference_paths import PC, PRIVATE, RESULTS, TRIALS, require_files


def load_app():
    # Use the code and assets from the same PC bundle as the Android app.
    require_files([PC / "mobile/analyze.py", PC / "mobile/frozen.py"],
                  "통합 저장소의 pc/runtime 폴더를 확인하세요.")
    os.environ["RUNSCOPE_ASSET_ROOT"] = str(PC)
    sys.path.insert(0, str(PC / "mobile"))
    try:
        import analyze
    except ModuleNotFoundError as exc:
        raise SystemExit(f"분석 패키지 {exc.name}을 찾지 못했습니다. README의 평가 환경을 준비하세요.") from exc
    require_files([PC / name for name in (analyze.POSE, analyze.TCN, analyze.RIDGE, analyze.HYBRID)],
                  "먼저 저장소 루트에서 python3 prepare.py 를 실행하세요.")
    return analyze


def capture(app, video, speed):
    import numpy as np
    captured = {}

    def tap(name, fn):
        def call(*args, **kwargs):
            value = fn(*args, **kwargs)
            captured[name] = value
            return value
        return call

    with (tempfile.TemporaryDirectory() as temp,
          patch.object(app, "prepare", tap("prepared", app.prepare)),
          patch.object(app, "clip_video", tap("map", app.clip_video)),
          patch.object(app.base, "decode_probabilities", tap("decoded", app.base.decode_probabilities))):
        report = app.analyze(video, speed, Path(temp))
    _, rows, fps = captured["prepared"]
    if fps != 30:
        raise ValueError("30 Hz 분석 출력을 확인하세요.")
    records = []
    for row, y, shown in zip(rows.itertuples(), captured["decoded"], report["strides"], strict=True):
        if row.stride_id != shown["id"]:
            raise ValueError("보폭 순서가 일치하지 않습니다.")
        landing = next((v for v in shown["scenes"] if v["stage"] == 1), None)
        if landing is None:
            raise ValueError("착지 장면이 없는 보폭을 확인하세요.")
        start = row.detected_start_source_time_s
        grid = np.linspace(-.12, row.detected_stride_duration_s, len(y)) + start
        records.append(dict(id=row.stride_id, side=row.side, start=start,
                            source_landing_frame=landing["frame"], grid=grid.tolist(), labels=y.tolist()))
    return dict(strides=records, mapping=captured["map"])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="영상 없이 PC 모듈과 모델 파일 유무만 확인")
    parser.add_argument("--videos", type=Path, default=PRIVATE / "videos", help="Twente 고정 구간 영상 폴더")
    args = parser.parse_args()
    videos = {(s, r): args.videos / f"Subj{s}_run{r}_side_10s_to_22s.mp4" for s, r in TRIALS}
    if not args.check:
        require_files(videos.values(), "33 Hz 원본의 10~22초 구간 네 편을 준비하거나 --videos 로 폴더를 지정하세요.")
    app = load_app()
    if args.check:
        print("PC 분석 모듈과 모델 파일 확인 완료. 영상 추론은 실행하지 않았습니다.")
        return
    RESULTS.mkdir(parents=True, exist_ok=True)
    for (subj, run), video in videos.items():
        try:
            data = capture(app, video, run / 10)
        except (RuntimeError, ValueError) as exc:
            raise SystemExit(f"{video.name} 추론 실패 · {exc}") from exc
        (RESULTS / f"Subj{subj}_{run}.json").write_text(json.dumps(data, allow_nan=False), encoding="utf8")
        print(subj, run, len(data["strides"]), flush=True)


if __name__ == "__main__":
    main()
