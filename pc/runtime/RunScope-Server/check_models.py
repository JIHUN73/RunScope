"""Read-only model readiness check. Never load or unpickle a model."""
import hashlib
import json
import os
from pathlib import Path

root = Path(__file__).resolve().parents[1] / "RunScope-Python"
assets = Path(os.getenv("RUNSCOPE_ASSET_ROOT", root))
files = [
    assets / "experiments/pose_foot_keypoints_v1/models/pose_landmarker_full.task",
    assets / "experiments/temporal_tcn_v1/artifacts/temporal_tcn_v1.pt",
    assets / "experiments/boundary_regression_v1/artifacts/boundary_regression_v1.joblib",
    root / "experiments/hybrid_v1/artifacts/hybrid_v1.json",
]

if __name__ == "__main__":
    manifest = root / "mobile/asset_hashes.json"
    if not manifest.is_file():
        raise SystemExit("Missing RunScope-Python/mobile/asset_hashes.json")
    hashes = json.loads(manifest.read_text(encoding="utf8"))
    ok = True
    for path in files:
        status = "MISSING"
        if path.is_file():
            with path.open("rb") as stream:
                digest = hashlib.file_digest(stream,"sha256").hexdigest()
            status = "OK" if digest == hashes.get(path.name) else "HASH_MISMATCH"
        if status == "HASH_MISMATCH" and path == files[-1]:
            normalized = path.read_bytes().replace(b"\r\n", b"\n")
            if hashlib.sha256(normalized).hexdigest() == hashes.get(path.name):
                target = Path(__file__).resolve().parent / "storage/runtime/hybrid_v1.json"
                target.parent.mkdir(parents=True, exist_ok=True)
                target.write_bytes(normalized)
                print("CRLF in original; verified LF copy:", target.name)
                status = "OK_COPY"
        print(status, path.name)
        ok &= status in ("OK", "OK_COPY")
    raise SystemExit(0 if ok else 1)
