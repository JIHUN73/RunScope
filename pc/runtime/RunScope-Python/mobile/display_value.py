"""Use bounded labels for measurements very close to a checklist threshold."""


def display_value(value, unit, rule):
    boundary = 0
    if rule == "수직에서 8° 이하":
        boundary = 8
    elif rule == "최대 굽힘 40° 이상":
        boundary = 40
    if value != boundary and round(value, 1) == boundary:
        if boundary == 0:
            return f"0{unit} ~ +0.05{unit} 사이" if value > 0 else f"-0.05{unit} ~ 0{unit} 사이"
        return f"{boundary}{unit} " + ("초과" if value > boundary else "미만")
    return f"{value:+.1f}{unit}"
