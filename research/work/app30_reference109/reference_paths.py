"""Locations shared by the historical Twente comparison and its optional diagnostics."""
from pathlib import Path

HERE = Path(__file__).resolve().parent
RESEARCH = HERE.parents[1]
REPO = RESEARCH.parent
PC = REPO / "pc/runtime/RunScope-Python"
PRIVATE = HERE / "private"
RESULTS = PRIVATE / "results"
ARCHIVE = PRIVATE / "reference"
TRIALS = (("04", 81), ("04", 99), ("11", 63), ("11", 81))


def require_files(files, hint):
    missing = [p for p in files if not p.is_file()]
    if missing:
        names = "\n".join(f"  - {p.relative_to(REPO) if p.is_relative_to(REPO) else p.name}"
                          for p in missing)
        raise SystemExit(f"필요한 파일이 없습니다.\n{names}\n{hint}\n"
                         "공개 자료만 검산하려면 저장소 루트에서 "
                         "python3 research/work/app30_reference109/compare_test_one_frame.py 를 실행하세요.")


def configure_font(plt):
    from matplotlib import font_manager
    available = {font.name for font in font_manager.fontManager.ttflist}
    for name in ("Apple SD Gothic Neo", "Malgun Gothic", "Noto Sans CJK KR", "NanumGothic"):
        if name in available:
            plt.rcParams["font.family"] = name
            break
