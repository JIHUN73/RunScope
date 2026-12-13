"""Check public evidence or rescore local predictions on the 109-stride reference."""
import argparse
import csv
import math

from public_check import APP, V1, V2, published_rows, require, verify
from reference_paths import ARCHIVE, RESULTS, configure_font, require_files

BASELINES = {"timing": "시간 규칙", "ridge": "Ridge", "twente_hybrid": V1,
             "random_forest": "Random Forest", "extra_trees": "Extra Trees", "twente_tcn": "TCN"}


def summarize(name, truth, pred, tp, tp2, stages):
    require(0 <= tp <= tp2 <= min(truth, pred), f"{name} 적중 수 오류")
    require(len(stages) == 4 and all(0 <= s <= 1 for s in stages), f"{name} 단계 F1 오류")
    landing = 2 * tp / (truth + pred)
    secondary = 2 * tp2 / (truth + pred)
    return dict(model=name, truth=truth, pred=pred, tp=tp, fp=pred-tp, fn=truth-tp,
                landing=landing, braking=stages[1], propulsion=stages[2], recovery=stages[3],
                mixed=(landing + sum(stages[1:])) / 4, strict=sum(stages) / 4,
                tp2=tp2, landing2=secondary, mixed2=(secondary + sum(stages[1:])) / 4)


def score_app(events, frames):
    from sklearn.metrics import f1_score

    keys = ["subject", "run", "side", "candidate_frame"]
    require(events.groupby("subject").size().to_dict() == {"Subj04": 59, "Subj11": 50}
            and len(events) == 109 and not events.duplicated(keys).any(), "109보폭 기준 불일치")
    require(len(frames) == 2661 and frames.truth.isin([1, 2, 3, 4]).all()
            and frames.app.isin([0, 1, 2, 3, 4]).all(), "2,661프레임 또는 단계 값 불일치")
    require(not frames.duplicated(keys + ["native_video_time_s"]).any(), "중복 프레임")
    require(set(map(tuple, frames[keys].values)) == set(map(tuple, events[keys].values)),
            "프레임과 보폭의 식별자가 다릅니다.")
    error = events.app_err_ms
    require(error.isna().sum() == 1 and error.notna().equals(events.app_id.notna())
            and all(math.isfinite(n) for n in error.dropna()), "미검출 1보폭 조건 불일치")
    missing = frames.merge(events.loc[error.isna(), keys], on=keys)
    require(missing.app.eq(0).all(), "미검출 보폭에 단계 출력이 있습니다.")
    stages = f1_score(frames.truth, frames.app, labels=[1, 2, 3, 4], average=None, zero_division=0)
    hits = [int((error.abs() <= frames_allowed * 1000/33 + 1e-8).sum()) for frames_allowed in (1, 2)]
    return summarize(APP, len(events), int(error.count()), *hits, stages)


def score_baselines(path):
    """Six recorded baselines plus the published timing/phase combination."""
    by_model = {}
    with path.open(encoding="utf-8-sig", newline="") as stream:
        for row in csv.DictReader(stream):
            name = BASELINES[row["model"]]
            require(name not in by_model, "중복 기준 모델")
            stages = [float(row[k]) for k in ("landing_frame_f1", "braking", "propulsion", "recovery")]
            item = summarize(name, 109, 109, int(row["hits1"]), int(row["hits2"]), stages)
            for key, source in (("landing", "event1"), ("mixed", "mixed1"), ("mixed2", "mixed2")):
                require(math.isclose(item[key], float(row[source]), abs_tol=1e-8), f"{name} 집계 불일치")
            by_model[name] = item
    require(set(by_model) == set(BASELINES.values()), "6개 기준 모델이 필요합니다.")
    # v2 replaces only the landing event. Its frame grid remains the v1 grid.
    timing = by_model["시간 규칙"]
    v2 = dict(by_model[V1], model=V2)
    for key in ("tp", "fp", "fn", "landing", "tp2", "landing2"):
        v2[key] = timing[key]
    phase_sum = v2["braking"] + v2["propulsion"] + v2["recovery"]
    v2.update(mixed=(v2["landing"] + phase_sum) / 4, mixed2=(v2["landing2"] + phase_sum) / 4)
    return [*by_model.values(), v2]


def plot(rows, target):
    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt
    configure_font(plt)
    fig, axes = plt.subplots(1, 2, figsize=(12, 5), sharey=True, layout="constrained")
    colors = ["#be5c24" if row["model"] == APP else "#386274" for row in rows]
    for ax, col, title in zip(axes, ["landing", "mixed"], ["착지 이벤트 F1 (±1프레임)", "4단계 혼합 평균"]):
        bars = ax.barh(range(len(rows)), [r[col] for r in rows], color=colors, height=.6)
        ax.bar_label(bars, fmt="%.4f", padding=4)
        ax.set(xlim=(0, 1.02), title=title, yticks=range(len(rows)), yticklabels=[r["model"] for r in rows])
    axes[0].invert_yaxis()
    fig.suptitle("Twente 109보폭 참조 비교 · 앱 미검출 1보폭 포함")
    fig.savefig(target, dpi=180)
    plt.close(fig)


def rescore():
    files = [RESULTS / "stride_details.csv", RESULTS / "paired_frames.csv.gz"]
    require_files(files, "먼저 score.py를 실행하거나 저장한 두 중간 파일을 private/results에 넣으세요.")
    import pandas as pd

    rows = [score_app(*(pd.read_csv(p) for p in files))]
    baseline = ARCHIVE / "pooled_109_landing_bands.csv"
    if baseline.is_file():
        rows.extend(score_baselines(baseline))
    else:
        print("기준 모델 집계가 없어 30 Hz 앱만 재채점합니다.")
    rows.sort(key=lambda row: -row["mixed"])
    output = RESULTS / ("comparison_8_models" if len(rows) == 8 else "comparison_app")
    with output.with_suffix(".csv").open("w", encoding="utf-8-sig", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=rows[0].keys())
        writer.writeheader()
        writer.writerows(rows)
    if len(rows) > 1:
        plot(rows, output.with_suffix(".png"))
    expected = published_rows()
    different = []
    for row in rows:
        scores = tuple(round(row[k], 4) for k in ("landing", "mixed", "mixed2"))
        print(row["model"], *(f"{n:.4f}" for n in scores))
        if scores != expected[row["model"]]:
            different.append(row["model"])
    require(not different, "공개표와 다른 결과가 있습니다. " + ", ".join(different))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--rescore", action="store_true", help="private/results의 보폭 및 프레임 자료로 재채점")
    args = parser.parse_args()
    try:
        if args.rescore:
            rescore()
        else:
            verify()
    except ModuleNotFoundError as exc:
        parser.error(f"패키지 {exc.name}이 필요합니다. 평가 안내에서 분석 환경을 확인하세요.")
    except (ValueError, KeyError, OSError, ZeroDivisionError, csv.Error) as exc:
        parser.error(str(exc))
