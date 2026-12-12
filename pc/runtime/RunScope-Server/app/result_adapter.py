from math import isfinite
from urllib.parse import urlsplit

PHASES = ("landing", "braking", "propulsion", "recovery")


def require(ok):
    if not ok:
        raise ValueError("Invalid RunScope v2 result")


def text(value):
    return isinstance(value, str) and bool(value.strip())


def number(value):
    return type(value) in (int, float) and isfinite(value) and value >= 0


def validate(data, source):
    require(data["schema"] == 2 and data["source"] == source and source in ("demo","live"))
    require(text(data["job_id"]) and text(data["label"]))
    require(data["quality_gate"]["status"] == "pass")
    require(type(data["strides"]) is int and 0 < data["strides"] <= 2147483647)
    for field in ("fps","cadence_spm","score"):
        v = data.get(field)
        if v is not None:
            require(number(v) and (v <= 100 if field == "score" else v > 0))
    for phase in PHASES:
        row = data["phases"][phase]
        unit = "%" if phase == "landing" or (source == "live" and row["unit"] == "%") else "°"
        require(row["unit"] == unit and number(row["value"]) and row["value"] <= (100 if unit=="%" else 180))
        require(row["rating"] in ("GOOD","IMPROVE","UNKNOWN"))
        require(text(row["metric"]) and text(row["note"]))
        for field, bits in (("frame",31),("time_ms",63)):
            v = row.get(field)
            require(v is None or (type(v) is int and 0 <= v < 2**bits))
        for field in ("reference","image_ref"):
            require(row.get(field) is None or text(row[field]))
    for tip in data.get("recommendations") or []:
        require(text(tip["title"]))
        if tip.get("url") is not None:
            url = urlsplit(tip["url"])
            require(url.scheme=="https" and url.hostname and url.username is None)
    return data


def adapt(raw, key, measurements):
    base = dict(schema=2, job_id=key, source="live", label="RunScope", score=None,
                strides=len(raw["strides"]), recommendations=[])
    best = next((r for r in raw["strides"] if r["id"]==raw.get("best_id")), None)
    if not best or raw["valid"] < 5 or not all(p in measurements for p in PHASES[1:]):
        return dict(base, quality_gate={"status":"hold","reason":"INSUFFICIENT_METRICS"})
    require(0 <= raw["passed"] <= raw["valid"])
    scenes = {s["stage"]:s for s in best["scenes"]}
    require(set(scenes)=={1,2,3,4})
    rows = {"landing":dict(metric="정강이 각도 8° 이내 보폭 비율", unit="%",
                           value=round(100*raw["passed"]/raw["valid"],2),
                           rating="UNKNOWN", note="유효 보폭 기준 비율입니다.")}
    for i, name in enumerate(PHASES,1):
        scene = scenes[i]
        row = rows[name] if i==1 else measurements[name]
        rows[name] = dict(row, frame=scene["frame"], time_ms=scene["ms"], image_ref=None)
    return validate(dict(base, phases=rows, quality_gate={"status":"pass","reason":None}),"live")
