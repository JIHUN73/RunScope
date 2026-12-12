"""Estimate cadence from consecutive contacts of the same foot, independent of form scoring."""
from math import isfinite
from statistics import mean, median

# Quality gates for a short constant-speed treadmill recording. These are
# engineering tolerances, not targets for a runner or validated error bounds.
MIN_VISIBILITY = 0.50
MIN_PER_FOOT = 2
MAX_RELATIVE_DEVIATION = 0.12
MAX_SIDE_DIFFERENCE = 0.08


def estimate_cadence(strides):
    """Each accepted interval spans two steps. Ignore unreliable or duplicate intervals."""
    samples = []
    seen = set()
    for row in strides:
        side = getattr(row, "side", None)
        if side not in ("left", "right"):
            continue
        try:
            start = float(row.detected_start_source_time_s)
            duration = float(row.detected_stride_duration_s)
            visibility = float(row.mean_tracked_foot_visibility)
        except (AttributeError, TypeError, ValueError, OverflowError):
            # Incomplete timing data must not discard an otherwise valid form report.
            continue
        if not (isfinite(start) and start >= 0 and 0.45 <= duration <= 1.20
                and MIN_VISIBILITY <= visibility <= 1):
            continue
        identity = (side, start)
        if identity not in seen:
            samples.append((side, duration))
            seen.add(identity)

    def withheld(reason):
        return dict(cadence_spm=None, cadence_status=reason, cadence_intervals=0)

    if len(samples) < 2 * MIN_PER_FOOT:
        return withheld("insufficient")
    center = median(duration for _, duration in samples)
    kept = [(side, value) for side, value in samples
            if abs(value - center) <= center * MAX_RELATIVE_DEVIATION]
    if len(kept) * 3 < len(samples) * 2:
        return withheld("unstable")
    by_side = [[v for foot, v in kept if foot == side] for side in ("left", "right")]
    if min(map(len, by_side)) < MIN_PER_FOOT:
        return withheld("insufficient")
    if abs(mean(by_side[0]) - mean(by_side[1])) > center * MAX_SIDE_DIFFERENCE:
        return withheld("unstable")
    # Average periods before inversion to reduce frame quantization error.
    spm = round(120.0 / mean(v for _, v in kept), 1)
    return dict(cadence_spm=spm, cadence_status="estimated", cadence_intervals=len(kept))
