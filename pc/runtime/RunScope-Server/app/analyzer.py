import json
from pathlib import Path
from tempfile import TemporaryDirectory
from typing import Protocol

from .result_adapter import adapt, validate

sample = json.loads(Path(__file__).with_name("example_a.json").read_text(encoding="utf8"))


class Analyzer(Protocol):
    def analyze(self, path: Path, speed: float, key: str) -> dict: ...


class MockAnalyzer:
    def analyze(self, path, speed, key):
        return validate(dict(sample, job_id=key), "demo")


class PythonAnalyzer:
    """Inject mobile.analyze.analyze and the agreed phase measurement function."""
    def __init__(self, analyze_fn, measure=None):
        self.fn = analyze_fn
        self.measure = measure

    def analyze(self, path, speed, key):
        with TemporaryDirectory(prefix="runscope-analysis-") as temp:
            raw = self.fn(path, speed, Path(temp))
            return adapt(raw, key, self.measure(raw) if self.measure else {})


def python_backend(module, measure=None):
    """Use only in a dedicated analysis process before beginning any jobs."""
    import hashlib
    mobile = Path(module.__file__).resolve().parent
    hashes = json.loads((mobile / "asset_hashes.json").read_text(encoding="utf8"))
    expected = hashes["hybrid_v1.json"]
    original = module.ROOT / module.HYBRID
    if hashlib.sha256(original.read_bytes()).hexdigest() != expected:
        copy = Path(__file__).resolve().parents[1] / "storage/runtime/hybrid_v1.json"
        if (not copy.is_file() or hashlib.sha256(copy.read_bytes()).hexdigest() != expected
                or original.read_bytes().replace(b"\r\n", b"\n") != copy.read_bytes()):
            raise ValueError("Hybrid config mismatch. Run check_models.py")
        module.HYBRID = str(copy)
    return PythonAnalyzer(module.analyze, measure)
