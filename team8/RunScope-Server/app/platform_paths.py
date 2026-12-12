import os
from pathlib import Path
import sys


def team_home():
    if sys.platform == "darwin":
        return Path.home() / "Library/Application Support/RunScopeTeam"
    return Path(os.getenv("LOCALAPPDATA", Path.home())) / "RunScopeTeam"
