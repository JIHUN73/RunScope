"""Poll only shell-owned pending video drops on Android emulators."""
import logging
import os
from pathlib import Path
import re
import shlex
import subprocess
import sys
import threading
import time

default_sdk = Path.home() / "Library/Android/sdk" if sys.platform == "darwin" else Path(r"C:\Android\Sdk")
adb = str(Path(os.environ.get("ANDROID_HOME", default_sdk)) / "platform-tools" /
          ("adb.exe" if os.name == "nt" else "adb"))
log = logging.getLogger("runscope")


def run(*args):
    return subprocess.check_output([adb,*args],timeout=8,encoding="utf8",errors="replace",
                                   stderr=subprocess.DEVNULL,
                                   creationflags=subprocess.CREATE_NO_WINDOW if os.name == "nt" else 0)


def scan(serial, old):
    def shell(cmd):
        return run("-s",serial,"shell",cmd)
    rows = shell("content query --uri content://media/external/video/media "
                 "--projection _id:_data:owner_package_name:is_pending")
    now = {}
    for line in rows.splitlines():
        m = re.fullmatch(r"Row: \d+ _id=(\d+), _data=(/storage/emulated/0/(?:Download|Movies)/[^/]+\.(?:mp4|mov)), owner_package_name=com.android.shell, is_pending=1",line,re.I)
        if not m:
            continue
        ident,path = m.groups()
        quoted = shlex.quote(path)
        stat = shell("stat -c '%s:%Y' "+quoted).strip()
        if not re.fullmatch(r"[1-9]\d*:\d+",stat):
            continue
        signature = (ident,path,stat)
        start = old.get(signature,time.monotonic())
        now[signature] = start
        if time.monotonic()-start < 6:
            continue
        shell("content update --uri content://media/external/video/media/"+ident+" --bind is_pending:i:0")
        shell("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "+shlex.quote("file://"+path.replace(" ","%20")))
        log.info("Registered emulator video %s",ident)
    return now


def watch(stop):
    previous = {}
    while not stop.is_set():
        try:
            devices = re.findall(r"^(emulator-\d+)\s+device\s*$",run("devices"),re.M)
            previous = {d:scan(d,previous.get(d,{})) for d in devices}
        except (OSError,subprocess.SubprocessError):
            previous = {}
        stop.wait(3)
