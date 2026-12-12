"""Start the PC runtime, preparing dependencies once per PC."""
import os
from pathlib import Path
import platform
import subprocess as sp
import sys

sys.path.insert(0, str(Path(__file__).resolve().parent))
from usb_host import WINDOWS, ROOT, RUNTIME, PROJECT, PYTHON, tools, exclusive, openssl_path


def prepare(wifi=False):
    if sys.version_info[:2] != (3, 13) or sys.maxsize < 2**32:
        raise RuntimeError("64비트 Python 3.13을 설치하세요.")
    if not WINDOWS and (sys.platform != "darwin" or platform.machine() != "arm64" or
                        int(platform.mac_ver()[0].split(".")[0]) < 14):
        raise RuntimeError("macOS 14 이상과 Apple Silicon용 Python 3.13이 필요합니다.")
    for program in ([openssl_path()] if wifi else tools()):
        sp.run([str(program), "version"], check=True, timeout=15, stdout=sp.DEVNULL)
    if RUNTIME == ROOT / "runtime" and not (RUNTIME/"RunScope-Server/app/stride_book.py").exists():
        sp.run([sys.executable, "-I", "-B", "-X", "utf8", PROJECT/"local/prepare_runtime.py"], check=True)
    server = RUNTIME/"RunScope-Server"
    reqs = [server/"requirements.txt", RUNTIME/"RunScope-Python/requirements.txt"]
    if not PYTHON.is_file():
        print("분석용 Python 환경을 준비합니다.")
        sp.run([sys.executable, "-I", "-m", "venv", ROOT/"venv"], check=True)
    python = [str(PYTHON), "-I", "-B", "-X", "utf8"]
    check = """from importlib.metadata import distributions
import sys
from pathlib import Path
def norm(s): return s.lower().replace('_','-')
installed={norm(d.name):d.version for d in distributions() if d.name}
for f in sys.argv[1:]:
    for line in Path(f).read_text(encoding='utf8').splitlines():
        if not line.strip() or line.startswith('#'): continue
        name, version=line.split('==')
        if installed.get(norm(name))!=version: sys.exit(1)
"""
    if sp.run([*python, "-c", check, *reqs]).returncode:
        print("분석 패키지를 설치합니다. 최초 설치에는 인터넷 연결이 필요합니다.")
        sp.run([*python, "-m", "pip", "install", "--disable-pip-version-check",
                "-r", reqs[0], "-r", reqs[1]], check=True)
        sp.run([*python, "-m", "pip", "check"], check=True)
    sp.run([*python, server/"check_models.py"], check=True)
    return python


def launch():
    os.umask(0o077)
    args = sys.argv[1:]
    wifi = args[:1] == ["--wifi"]
    checks = args[1:] if wifi else args
    if checks not in ([], ["--check"]):
        raise RuntimeError("지원하지 않는 옵션입니다.")
    with exclusive():
        python = prepare(wifi)
    if checks:
        print("실행 환경과 모델 확인 완료")
        return
    if not Path(sys.prefix).samefile(ROOT/"venv"):
        # The first launch created the environment. Subsequent starts already use it.
        args = [*python, "-u", str(PROJECT/"local/launch_usb.py"), *args]
        if WINDOWS:
            sys.exit(sp.call(args))
        os.execv(python[0], args)
    if wifi:
        import wifi_server
        wifi_server.main()
    else:
        import usb_server
        usb_server.main()


if __name__ == "__main__":
    try:
        launch()
    except KeyboardInterrupt:
        pass
    except BlockingIOError:
        sys.exit("이미 RunScope PC 실행기가 실행 중입니다. 기존 실행 창을 확인하세요.")
    except sp.SubprocessError:
        sys.exit("실행에 실패했습니다. 설치 상태, 연결 방식 및 실행 중인 서버를 확인하세요.")
    except EOFError:
        sys.exit("입력할 수 없습니다. 터미널에서 실행하세요.")
    except (RuntimeError, OSError, ImportError) as exc:
        sys.exit(str(exc))
