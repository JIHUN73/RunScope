import os
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def settings():
    values = {}
    path = ROOT / ".env"
    if path.exists():
        for line in path.read_text(encoding="utf-8-sig").splitlines():
            if line.strip() and not line.lstrip().startswith("#"):
                key, value = line.split("=", 1)
                values[key.strip()] = value.strip()
    mode = os.getenv("ANALYSIS_MODE", values.get("ANALYSIS_MODE", "mock"))
    limit = int(os.getenv("MAX_UPLOAD_MB", values.get("MAX_UPLOAD_MB", "50")))
    if mode not in ("mock","real"):
        raise ValueError("Expected mock or real")
    if not 1 <= limit <= 50:
        raise ValueError("MAX_UPLOAD_MB must be between 1 and 50")
    auth = os.getenv("AUTH_ENABLED", values.get("AUTH_ENABLED","true")).lower()
    if auth not in ("true","false"):
        raise ValueError("AUTH_ENABLED must be true or false")
    return mode, limit, auth=="true"
