"""Fetch and verify the pose model before placing copies in each project."""
import argparse
from urllib.error import URLError
from urllib.request import urlopen
from hashlib import sha256
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent
POSE = Path("experiments/pose_foot_keypoints_v1/models/pose_landmarker_full.task")
EXPECTED = (ROOT / "ondevice/pose_landmarker_full.sha256").read_text(encoding="ascii").strip()
MODEL_URL = ("https://storage.googleapis.com/mediapipe-models/pose_landmarker/"
             "pose_landmarker_full/float16/latest/pose_landmarker_full.task")
BASES = ("pc/runtime/RunScope-Python", "team8/RunScope-Python", "research")
ASSETS = (POSE, Path("experiments/hybrid_v1/artifacts/hybrid_v1.json"),
          Path("experiments/temporal_tcn_v1/artifacts/temporal_tcn_v1.pt"),
          Path("experiments/boundary_regression_v1/artifacts/boundary_regression_v1.joblib"))


def verify(path, expected):
    if not path.is_file() or sha256(path.read_bytes()).hexdigest() != expected:
        raise SystemExit(f"Missing or changed file: {path.relative_to(ROOT)}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--check", action="store_true", help="Verify prepared files only")
    args = parser.parse_args()
    source = ROOT / "models" / POSE.name
    if not source.exists() and not args.check:
        print("Downloading MediaPipe Pose Landmarker Full from Google...")
        try:
            with urlopen(MODEL_URL, timeout=60) as response:
                model = response.read(10_000_000)
        except (OSError, URLError) as exc:
            raise SystemExit(f"Download failed. See models/README.md. {exc}") from exc
        if sha256(model).hexdigest() != EXPECTED:
            raise SystemExit("Model checksum mismatch. See models/README.md.")
        source.parent.mkdir(parents=True, exist_ok=True)
        with source.open("xb") as output:
            output.write(model)
    verify(source, EXPECTED)
    targets = [ROOT / folder / POSE for folder in BASES]
    targets.append(ROOT / "ondevice/app/src/main/assets/pose.task")
    for target in targets:
        if not args.check and not target.exists():
            target.parent.mkdir(parents=True, exist_ok=True)
            with target.open("xb") as output:
                output.write(source.read_bytes())
        verify(target, EXPECTED)
    for folder in BASES:
        base = ROOT / folder
        hashes = json.loads((base / "mobile/asset_hashes.json").read_text(encoding="utf8"))
        for asset in ASSETS:
            verify(base / asset, hashes[asset.name])
    print("OK: 4 pose model locations and 3 analysis manifests verified.")


if __name__ == "__main__":
    main()
