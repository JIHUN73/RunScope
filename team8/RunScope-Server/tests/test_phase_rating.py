import pytest
from live_job import phase_rating, report


@pytest.mark.parametrize("states,expected", [
    (["pass"] * 3, "GOOD"),
    (["pass", "review", "pass"], "IMPROVE"),
    (["review"] * 3, "IMPROVE"),
    (["review", "unknown", "pass"], "UNKNOWN"),
    (["pass"] * 2, "UNKNOWN"),
])
def test_rating(states, expected):
    assert phase_rating([dict(state=s) for s in states]) == expected


def test_report_rates_each_phase():
    scenes = []
    for i, score in enumerate([100, 67, 33, 0]):
        checks = [dict(state="review" if j < i else "pass", title="check", detail="rule")
                  for j in range(3)]
        scenes.append(dict(stage=i+1, jpg="image", frame=i, ms=i*30, checks=checks, scene_score=score))
    raw = dict(best_id=1, eligible=1, strides=[dict(id=1, side="left", scenes=scenes, set_score=50)])
    rows = report(raw, "test")["phases"]
    assert [r["rating"] for r in rows.values()] == ["GOOD", "IMPROVE", "IMPROVE", "IMPROVE"]
    scenes[0]["scene_score"] = None
    assert report(raw, "test")["quality_gate"]["status"] == "hold"
