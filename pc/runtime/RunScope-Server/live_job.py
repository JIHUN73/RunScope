"""One isolated inference per upload. Keep each detected stride for offline comparison."""
import json
from pathlib import Path
import sys
from app.result_adapter import PHASES, validate
from app.feedback import recommendations, stride_summary
from app.stride_book import stride_book


def phase_rating(items):
    states = [item.get("state") for item in items]
    if len(states) != 3 or any(s not in ("pass", "review") for s in states):
        return "UNKNOWN"
    return "IMPROVE" if "review" in states else "GOOD"


def report(raw, key):
    best = next((s for s in raw["strides"] if s["id"] == raw["best_id"]), None)
    if best is None:
        return hold(key)
    phases, images = {}, {}
    for stage, name in enumerate(PHASES, 1):
        scene = best["scenes"][stage - 1]
        if scene["stage"] != stage or not scene["jpg"]:
            raise RuntimeError("Incomplete phase")
        items = scene["checks"]
        if scene["scene_score"] is None:
            return hold(key)
        labels = {"pass": "충족", "review": "확인 필요"}
        note = "\n".join(labels.get(c.get("state"), "판정 보류") +
                         " · " + c["title"] + " (" + c["detail"] + ")" for c in items)
        phases[name] = dict(metric="대표 보폭 체크 충족률", unit="%", value=scene["scene_score"],
                            rating=phase_rating(items), note=note, frame=int(scene["frame"]), time_ms=int(scene["ms"]))
        images[name] = scene["jpg"]
    side = "왼발" if best["side"] == "left" else "오른발"
    return validate(dict(schema=2, source="live", job_id=key, label=f"{side} 대표 보폭 · 판독 가능 {raw['eligible']}개",
                         score=best["set_score"], strides=len(raw["strides"]), phases=phases, images=images,
                         quality_gate={"status":"pass","reason":None}, recommendations=recommendations(best["scenes"], PHASES),
                         stride_summary=stride_summary(raw, PHASES), **stride_book(raw),
                         **raw.get("cadence", {})), "live")


def hold(key, reason="LOW_VISIBILITY"):
    return dict(schema=2, source="live", job_id=key, quality_gate=dict(status="hold", reason=reason))


if __name__ == "__main__":
    sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "RunScope-Python/mobile"))
    import analyze
    folder, speed, key = sys.argv[1:]
    work = Path(folder)
    try:
        raw = analyze.analyze(work / "input.mp4", float(speed), work)
    except analyze.VideoRejected as rejected:
        data = hold(key, rejected.reason)
    else:
        data = report(raw, key)
    (work / "result.json").write_text(json.dumps(data, allow_nan=False), encoding="utf8")
