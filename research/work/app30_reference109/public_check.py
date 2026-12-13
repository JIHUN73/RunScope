"""Offline checks on published aggregates. Does not run video inference."""
import csv
import json
import math
import statistics

from reference_paths import REPO, RESEARCH

REVIEW = REPO / "docs/review"
APP = "앱 하이브리드 · 30 Hz"
V2 = "하이브리드 v2 · 33 Hz"
V1 = "기존 하이브리드 · 33 Hz"


def require(ok, message):
    if not ok:
        raise ValueError(message)


def read_csv(path):
    with path.open(encoding="utf-8-sig", newline="") as stream:
        yield from csv.DictReader(stream)


def initial_macro(path):
    with path.open(encoding="utf-8-sig", newline="") as stream:
        header, *rows = csv.reader(stream)
    require(len(rows) == 4 and [r[0] for r in rows] == header[1:], "혼동행렬의 단계 순서를 확인하세요.")
    matrix = [[int(n) for n in r[1:]] for r in rows]
    require(all(len(r) == 4 and min(r) >= 0 for r in matrix), "혼동행렬의 크기나 빈도가 잘못됐습니다.")
    require(sum(map(sum, matrix)) == 28623, "Reznick 시험 프레임 수가 다릅니다.")
    return statistics.mean(2 * matrix[i][i] / (sum(matrix[i]) + sum(col))
                           for i, col in enumerate(zip(*matrix)))


def published_rows():
    rows = list(read_csv(REVIEW / "model-results.csv"))
    table = {}
    for r in rows:
        name = r["model"]
        require(int(r["reference_strides"]) == 109 and name not in table, f"{name} 보폭 수 또는 중복 오류")
        values = tuple(float(r[k]) for k in
                       ("landing_event_f1_primary", "mixed_f1_primary", "mixed_f1_secondary"))
        require(all(0 <= n <= 1 for n in values), f"{name} F1 범위 오류")
        table[name] = values
    require(len(table) == 8 and {APP, V1, V2, "시간 규칙"} <= table.keys(), "모델 목록을 확인하세요.")
    return table


def check_models():
    table = published_rows()
    for path in (RESEARCH / "docs/team-wiki/Evaluation.md", REVIEW / "validation.md"):
        matches = []
        for line in path.read_text(encoding="utf8").splitlines():
            cells = [c.strip() for c in line.strip("|").split("|")]
            if cells[0] in table:
                matches.append(cells[0])
                require(tuple(map(float, cells[1:])) == table[cells[0]], f"{path.name}의 {cells[0]} 행 불일치")
        require(sorted(matches) == sorted(table), f"{path.name}의 모델 행이 누락 또는 중복됐습니다.")

    # Check consistency only. Reversing rounded F1 cannot recover per-stride labels.
    for model, (landing, primary, secondary) in table.items():
        predictions = 108 if model == APP else 109
        step = 2 / (109 + predictions)
        hits = round(landing / step)
        extra = round(4 * (secondary - primary) / step)
        require(0 <= hits <= hits + extra <= predictions and round(hits * step, 4) == landing,
                f"{model} 착지 F1과 표본 수 불일치")
        # Each of two reported means can differ from its exact value by 0.00005.
        require(abs((secondary - primary) - extra * step / 4) <= 0.00010001,
                f"{model} 허용 오차 변경 시 혼합 F1 변화량 불일치")
    require(table[V2][0] == table["시간 규칙"][0], "v2 착지 시점 기준 불일치")
    delta = table[V2][1] - table[V1][1]
    require(abs(delta - (table[V2][0] - table[V1][0]) / 4) <= 0.00012501,
            "v2 착지 교체와 혼합 F1 변화량 불일치")
    return table[APP]


def check_examples():
    rows = list(read_csv(REVIEW / "runtime-results.csv"))
    require(len(rows) == 8, "실행 기록 수 불일치")
    medians = []
    for case, expected in (("A", 16.984), ("B", 16.854)):
        group = [r for r in rows if r["case"] == case]
        require(sorted(r["trial"] for r in group) == ["1", "2", "3"], f"{case} 반복 순번 오류")
        scores = {tuple(r[k] for k in ("detected_strides", "eligible_strides", "best_score", "mean_score"))
                  for r in group}
        require(len(scores) == 1 and all(r["status"] == "pass" for r in group), f"{case} 반복 결과 불일치")
        times = [float(r["worker_elapsed_s"]) for r in group]
        require(all(math.isfinite(t) and t > 0 for t in times) and statistics.median(times) == expected,
                f"{case} 실행 시간 오류")
        medians.append(statistics.median(times))
    for case, reason in (("C", "VIDEO_TOO_SHORT"), ("D", "LOW_VISIBILITY")):
        require([(r["status"], r["reason"]) for r in rows if r["case"] == case] == [("hold", reason)],
                f"{case} 보류 사유 불일치")

    example = json.loads((REVIEW / "analysis-example.json").read_text(encoding="utf8"))
    best = example["representative_stride"]
    require(set(best["phases"]) == {"landing", "braking", "propulsion", "recovery"}, "단계 목록 오류")
    passed = 0
    for phase in best["phases"].values():
        states = [c["state"] for c in phase["checks"]]
        require(len(states) == 3 and set(states) <= {"pass", "review"}, "체크 항목 오류")
        require(phase["score"] == round(100 * states.count("pass") / 3), "단계 점수 오류")
        passed += states.count("pass")
    require((passed, 12, round(100 * passed / 12, 1)) ==
            (best["checks_passed"], best["checks_total"], best["score"]), "대표 점수 오류")
    a = next(r for r in rows if r["case"] == "A")
    require((int(a["detected_strides"]), int(a["eligible_strides"]), float(a["best_score"]), float(a["mean_score"]))
            == (example["strides_detected"], example["strides_eligible"], best["score"], example["average_score"]),
            "영상 A의 JSON과 실행 기록 불일치")
    return passed, medians


def verify():
    macro = initial_macro(RESEARCH / "model_v1/reports/test_confusion_matrix.csv")
    require(round(macro, 4) == 0.9585, "초기 모델 Macro F1 불일치")
    landing, primary, secondary = check_models()
    passed, times = check_examples()
    print(f"Reznick 초기 실험 · 28,623프레임 혼동행렬에서 Macro F1 {macro:.4f} 재계산")
    print(f"영상 A · 대표 보폭 {passed}/12 충족 · {100*passed/12:.1f}점")
    print(f"실행 시간 중앙값 · A {times[0]:.3f}초 · B {times[1]:.3f}초 · 보류 사유 2종 확인")
    print(f"Twente 109보폭 · 표 8행 정합성 확인 · 앱 착지 {landing:.4f} · 혼합 {primary:.4f} / {secondary:.4f}")
    print("공개 자료 검산 완료. Twente 원본 영상 추론과 정답 기반 재채점은 수행하지 않았습니다.")
