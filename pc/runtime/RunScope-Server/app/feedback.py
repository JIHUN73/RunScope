"""Build offline, phase-specific guidance from the selected stride's existing verdicts."""
import json
from pathlib import Path

GUIDES = json.loads(Path(__file__).with_name("running_guides.json").read_text(encoding="utf-8"))


def recommendations(scenes, phases):
    cards = []
    for number, (scene, phase) in enumerate(zip(scenes, phases, strict=True), 1):
        guide = GUIDES.get(phase)
        checks = scene["checks"]
        if not guide or scene["stage"] != number or len(checks) != 3:
            continue
        if any(c["state"] not in ("pass", "review") for c in checks):
            continue
        names = list(dict.fromkeys(c["title"] for c in checks
                                   if c["state"] == "review" and c["title"] in guide["cues"]))
        if not names:
            continue
        video = next((v for name in names for v in guide["by_check"][name]
                      if v["kind"] in ("example", "drill")), None)
        card = dict(phase=phase, title=names[0], checks=names,
                    description="\n".join(guide["cues"][name] for name in names))
        if video:
            card.update(title=video["title"], publisher=video["publisher"], url=video["url"])
        cards.append(card)
    # Keep chronological order on a tie. One video per phase, even for multiple checks.
    return sorted(cards, key=lambda item: -len(item["checks"]))


def stride_summary(raw, phases):
    """Count the same complete strides accepted by rank_sets, without selecting new frames."""
    valid = [s for s in raw["strides"] if s.get("set_score") is not None]
    if not valid or len(valid) != raw["eligible"]:
        return None
    rows = {(p, name): 0 for p in phases for name in GUIDES[p]["cues"]}
    for stride in valid:
        observed = set()
        for phase, scene in zip(phases, stride["scenes"], strict=True):
            for item in scene["checks"]:
                key = (phase, item["title"])
                if key not in rows or key in observed or item["state"] not in ("pass", "review"):
                    return None
                observed.add(key)
                rows[key] += int(item["state"] == "review")
        if len(observed) != 12:
            return None
    n = len(valid)
    hits = n * 12 - sum(rows.values())
    return dict(eligible=n, average=round(hits * 100 / (n * 12), 1),
                reviews=[dict(phase=p, title=t, count=c)
                         for (p, t), c in sorted(rows.items(), key=lambda item: -item[1])])
