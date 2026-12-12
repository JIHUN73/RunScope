"""PC paths, per-user lock and USB selection. Uses only the standard library."""
from contextlib import contextmanager
from dataclasses import dataclass
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess as sp

WINDOWS = os.name == "nt"
PROJECT = Path(__file__).resolve().parents[1]
HOME = Path.home()
LOCAL = Path(os.environ.get("LOCALAPPDATA") or HOME / "AppData/Local")
ROOT = (LOCAL if WINDOWS else HOME / "Library/Application Support") / "RunScopeLocal"
RUNTIME = PROJECT / "runtime" if (PROJECT / "runtime").is_dir() else ROOT / "runtime"
PYTHON = ROOT / ("venv/Scripts/python.exe" if WINDOWS else "venv/bin/python")


def locate(label, variable, candidates):
    override = os.getenv(variable)
    for path in ([override] if override else candidates):
        if path and Path(path).is_file() and os.access(path, os.X_OK):
            return Path(path).resolve()
    raise RuntimeError(f"{label} 실행 파일을 찾을 수 없습니다. {variable}에 전체 경로를 지정하세요.")


def tools(windows=WINDOWS):
    sdks = [os.getenv("ANDROID_HOME"), os.getenv("ANDROID_SDK_ROOT")]
    sdks += [LOCAL/"Android/Sdk", "C:/Android/Sdk"] if windows else [HOME/"Library/Android/sdk"]
    binary = "adb.exe" if windows else "adb"
    adb = locate("Android SDK Platform-Tools", "RUNSCOPE_ADB",
                 [Path(s)/"platform-tools"/binary for s in sdks if s] + [shutil.which(binary)])
    return adb, openssl_path(windows)

def openssl_path(windows=WINDOWS):
    if windows:
        git = shutil.which("git.exe")
        paths = [Path(os.environ.get("ProgramFiles", "C:/Program Files"))/"Git",
                 LOCAL/"Programs/Git"]
        if git:
            paths.append(Path(git).parents[1])
        ssl = [p/"usr/bin/openssl.exe" for p in paths] + [shutil.which("openssl.exe")]
    else:
        ssl = ["/usr/bin/openssl", shutil.which("openssl")]
    return locate("OpenSSL", "RUNSCOPE_OPENSSL", ssl)


@contextmanager
def exclusive(root=ROOT):
    root.mkdir(parents=True, exist_ok=True, mode=0o700)
    with (root/"session.lock").open("a+b") as handle:
        if WINDOWS:
            import msvcrt
            if handle.tell() == 0:
                handle.write(b"0")
                handle.flush()
            handle.seek(0)
            try:
                msvcrt.locking(handle.fileno(), msvcrt.LK_NBLCK, 1)
            except OSError as exc:
                raise BlockingIOError from exc
        else:
            import fcntl
            fcntl.flock(handle, fcntl.LOCK_EX | fcntl.LOCK_NB)
        yield  # Closing the handle releases the OS lock on either platform.


@dataclass(frozen=True)
class Device:
    tid: str
    name: str
    digest: str


def connected(command):
    rows = []
    for line in command("devices", "-l").splitlines():
        fields = line.split()
        if len(fields) < 3 or fields[1] != b"device":
            continue
        info = dict(part.split(b":", 1) for part in fields[2:] if b":" in part)
        tid = info.get(b"transport_id", b"")
        if not tid.isdigit() or fields[0].startswith(b"emulator-"):
            continue
        rows.append((fields[0], info, tid.decode()))
    # Some Windows ADB drivers omit the USB path. Only accept ADB's own
    # unambiguous physical-device selection in that case.
    physical = None
    if any(b"usb" not in info for _, info, _ in rows):
        try:
            physical = command("-d", "get-serialno").strip()
        except sp.CalledProcessError:
            pass
    result = []
    for serial, info, tid in rows:
        if not info.get(b"usb") and (serial != physical or sum(r[0] == serial for r in rows) != 1):
            continue
        name = re.sub(r"[^\w.()-]", " ", info.get(b"model", b"Android").decode("utf8", "replace"))[:48]
        result.append(Device(tid, name, hashlib.sha256(serial+b"\n").hexdigest()))
    return result


def registered(root=ROOT):
    keys = set()
    for name in ("device.sha256", "devices.sha256"):
        path = root/name
        if path.is_file():
            keys.update(v.strip() for v in path.read_text(encoding="ascii").splitlines()
                        if re.fullmatch("[0-9a-f]{64}", v.strip()))
    return keys


def remember(device, root=ROOT):
    known = registered(root)
    if device.digest not in known:
        path = root/"devices.sha256"
        tmp = path.with_suffix(".tmp")
        tmp.write_text("".join(d+"\n" for d in sorted(known | {device.digest})), encoding="ascii")
        tmp.replace(path)


def choose(devices, known, ask=input):
    if not devices:
        raise RuntimeError("USB 디버깅을 허용한 Android 기기 한 대를 데이터 케이블로 연결하세요. 여러 대가 연결됐다면 사용할 기기만 남겨 주세요.")
    if len(devices) == 1:
        device = devices[0]
    else:
        for index, item in enumerate(devices, 1):
            status = "등록됨" if item.digest in known else "새 기기"
            print(f"{index}. {item.name} ({status}, USB #{item.tid})")
        n = ask("사용할 기기 번호를 입력하세요. 같은 모델을 구별하기 어려우면 다른 기기를 분리한 뒤 다시 실행하세요. ").strip()
        if n not in map(str, range(1, len(devices)+1)):
            raise RuntimeError("기기 선택을 취소했습니다.")
        device = devices[int(n)-1]
    if device.digest not in known and ask(f"{device.name} 기기를 이 PC에 등록할까요? [y/N] ").strip().lower() != "y":
        raise RuntimeError("등록하지 않고 종료했습니다.")
    return device
