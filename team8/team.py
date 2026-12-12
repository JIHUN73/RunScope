import sys, os, subprocess as sp, shutil, time, ssl, json, http.client
import platform
from pathlib import Path

ROOT = Path(__file__).resolve().parent
SERVER = ROOT / "RunScope-Server"
APP = ROOT / "RunScope-Kotlin/android"
WINDOWS = os.name == "nt"
MAC = sys.platform == "darwin"
LOCAL = Path(os.environ.get("LOCALAPPDATA", Path.home()))
HOME = LOCAL / "RunScopeTeam" if WINDOWS else Path.home() / "Library/Application Support/RunScopeTeam"
PY = HOME / ("venv/Scripts/python.exe" if WINDOWS else "venv/bin/python")
EXE = ".exe" if WINDOWS else ""
START = "02_START.bat" if WINDOWS else "02_START.command"
SETUP = "01_SETUP.bat" if WINDOWS else "01_SETUP.command"
APK = APP / "app/build/outputs/apk/debug/app-debug.apk"
CERT = HOME / "pair/server.crt"
PORT = 8445


def run(*args, cwd=ROOT, capture=False, timeout=None):
    cmd = [str(a) for a in args]
    if capture:
        return sp.check_output(cmd, cwd=cwd, timeout=timeout).decode("utf8","replace").strip()
    sp.run(cmd, cwd=cwd, timeout=timeout, check=True)


def find(label, choices, valid):
    for choice in choices:
        if choice and valid(Path(choice)):
            print("[OK]",label, choice,flush=True)
            return Path(choice)
    raise RuntimeError(label+" 설치 또는 경로 설정을 확인하세요. README.md 참고")


def env():
    if not (WINDOWS or MAC):
        raise RuntimeError("이 배포본은 Windows와 macOS에서 실행하세요.")
    if MAC and (platform.machine() != "arm64" or int(platform.mac_ver()[0].split(".")[0]) < 14):
        raise RuntimeError("macOS 14 이상과 Apple Silicon용 arm64 Python이 필요합니다.")
    if sys.version_info[:2] != (3,13) or sys.maxsize <= 2**32:
        raise RuntimeError("64비트 Python 3.13을 설치하세요.")
    try:
        import tkinter
    except ImportError:
        raise RuntimeError("Tkinter가 포함된 Python 3.13을 설치하세요. README.md 참고") from None
    os.environ.update(PYTHONUTF8='1', ANALYSIS_MODE='real',AUTH_ENABLED='true',MAX_UPLOAD_MB='50')
    print("[OK] Python", sys.version.split()[0])
    default_sdks = [LOCAL/"Android/Sdk", "C:/Android/Sdk"] if WINDOWS else [Path.home()/"Library/Android/sdk"]
    sdk = find("Android SDK", [os.getenv("ANDROID_HOME"),os.getenv("ANDROID_SDK_ROOT"),
        *default_sdks], lambda d: all((d/x).is_file() for x in
        (f"platform-tools/adb{EXE}",f"emulator/emulator{EXE}","platforms/android-36/android.jar")))
    if not (sdk/f"build-tools/35.0.0/aapt2{EXE}").is_file():
        raise RuntimeError("Android SDK Build-Tools 설치 필요")
    os.environ.update(ANDROID_HOME=str(sdk),ANDROID_SDK_ROOT=str(sdk))
    java = shutil.which("javac")
    if WINDOWS:
        pf = Path(os.environ["ProgramFiles"])
        jdk_folders = [*(pf/"Java").glob("jdk*"), *(pf/"Eclipse Adoptium").glob("jdk*"),
                       pf/"Android/Android Studio/jbr"]
        git = shutil.which("git")
        openssl_candidates = [pf/"Git/usr/bin/openssl.exe", LOCAL/"Programs/Git/usr/bin/openssl.exe",
                              Path(git).parents[1]/"usr/bin/openssl.exe" if git else None]
    else:
        jdk_folders = [*Path("/Library/Java/JavaVirtualMachines").glob("*/Contents/Home"),
                       *(Path.home()/"Library/Java/JavaVirtualMachines").glob("*/Contents/Home"),
                       Path("/Applications/Android Studio.app/Contents/jbr/Contents/Home")]
        openssl_candidates = ["/usr/bin/openssl"]
    jdk = find("JDK 17/21", [os.getenv("JAVA_HOME"), *jdk_folders, *(Path.home()/".jdks").glob("*"),
                             Path(java).parent.parent if java else None],
        lambda d: (d/f"bin/javac{EXE}").is_file() and (d/"release").is_file() and
        any('JAVA_VERSION="'+v in (d/"release").read_text(errors="ignore") for v in ("17","21")))
    os.environ["JAVA_HOME"] = str(jdk)
    openssl = find("OpenSSL", [os.getenv("RUNSCOPE_OPENSSL"),*openssl_candidates,
        shutil.which("openssl")],lambda f:f.is_file())
    os.environ["RUNSCOPE_OPENSSL"]=str(openssl)
    adb,emu = sdk/f"platform-tools/adb{EXE}",sdk/f"emulator/emulator{EXE}"
    avds = run(emu,"-list-avds",capture=True,timeout=20).splitlines()
    if not avds:
        raise RuntimeError("Android Studio Device Manager에서 API 33 이상 가상 기기를 하나 만들어 주세요.")
    print("[OK] AVD:",", ".join(avds))
    return adb,emu,avds


def build():
    run(PY,"wifi.py","--prepare",cwd=SERVER)
    gradle = [APP/"gradlew.bat"] if WINDOWS else ["/bin/sh", APP/"gradlew"]
    os.environ["RUNSCOPE_PAIR_CERT"] = str(CERT)
    run(*gradle,"--max-workers=2","assembleDebug",cwd=APP)
    if not APK.is_file():
        raise RuntimeError("APK 빌드 결과를 찾을 수 없습니다.")
    import zipfile
    with zipfile.ZipFile(APK) as z:
        if z.read("assets/pc.crt") != CERT.read_bytes():
            raise RuntimeError("APK 인증서 불일치")
    print("[OK] RunScope Team APK")


def install():
    if not PY.exists():
        run(sys.executable,"-m","venv",HOME/"venv")
    run(PY,"-m","pip","install","--disable-pip-version-check","--no-cache-dir","-q","-r",SERVER/"requirements.txt","-r",ROOT/"RunScope-Python/requirements.txt")
    run(PY,"check_models.py",cwd=SERVER)
    run(PY,"-m","pip","check")
    sp.run([PY,"-m","pytest","-q"],cwd=SERVER,env=dict(os.environ,ANALYSIS_MODE="mock"),check=True)
    build()
    (HOME/"phase3.ready").touch()
    print(f"설치 완료. {START}을 실행하세요.")


def ready():
    c=http.client.HTTPSConnection("127.0.0.1",PORT,timeout=2,context=ssl._create_unverified_context())
    try:
        c.connect()
        if c.sock.getpeercert(True)!=ssl.PEM_cert_to_DER_cert(CERT.read_text()):
            raise RuntimeError("8445 포트에 다른 인증서의 서버가 있습니다.")
        c.request("GET","/team-ready")
        return json.loads(c.getresponse().read())==dict(team=True,worker=True,mode="real")
    except (OSError,http.client.HTTPException):
        return False
    finally:
        c.close()


def start_server():
    if ready():
        print("[OK] 기존 팀 서버 사용")
        return
    print("영상 폴더 선택 창이 나오면 각자 테스트할 폴더를 선택하세요.",flush=True)
    options = {"creationflags": sp.CREATE_NEW_CONSOLE} if WINDOWS else {"start_new_session": True}
    proc = sp.Popen([str(PY),"emulator_server.py"],cwd=SERVER,**options)
    try:
        for _ in range(300):
            if proc.poll() is not None:
                raise RuntimeError("서버 종료됨. 폴더 선택 취소 또는 8445 포트 사용 여부를 확인하세요.")
            if ready():
                print("[OK] HTTPS 8445")
                return proc
            time.sleep(1)
        raise RuntimeError("서버 준비 시간 초과")
    except (Exception, KeyboardInterrupt):
        stop_server(proc)
        raise


def stop_server(proc):
    if proc.poll() is None:
        proc.terminate()
        try:
            proc.wait(timeout=15)
        except sp.TimeoutExpired:
            proc.kill()
            proc.wait()


def launch(adb,emu,avds):
    def devices():
        return [line.split()[0] for line in run(adb,"devices",capture=True,timeout=15).splitlines()
                if line.startswith("emulator-") and line.split()[1]=="device"]
    active=devices()
    if len(active)>1:
        raise RuntimeError("사용할 에뮬레이터 한 대만 실행하세요.")
    if not active:
        chosen=avds[0]
        if len(avds)>1:
            for i,name in enumerate(avds,1): print(i,name)
            n=int(input("가상 기기 번호: "))
            if not 1<=n<=len(avds): raise ValueError("잘못된 기기 번호")
            chosen=avds[n-1]
        print("가상 기기 부팅 중...",flush=True)
        options = {"creationflags": sp.CREATE_NEW_PROCESS_GROUP} if WINDOWS else {"start_new_session": True}
        sp.Popen([str(emu),"-avd",chosen],cwd=emu.parent,**options)
    for _ in range(180):
        active=devices()
        if len(active)==1:
            cmd=[adb,"-s",active[0]]
            if run(*cmd,"shell","getprop","sys.boot_completed",capture=True,timeout=15)=="1":
                break
        time.sleep(2)
    else: raise RuntimeError("에뮬레이터 부팅 실패. Device Manager에서 가상 기기를 실행하세요.")
    run(*cmd,"install","-r",APK,timeout=180)
    output=run(*cmd,"shell","am","start","-W","-n","app.runscope.mobile.team/app.runscope.mobile.MainActivity",capture=True,timeout=60)
    if "Status: ok" not in output: raise RuntimeError(output)
    print("[OK] RunScope Team 실행 완료. 서버 창 종료는 Ctrl+C")


def main(action):
    if action=="folder":
        if not PY.exists(): raise RuntimeError(f"{SETUP}을 먼저 실행하세요.")
        return run(PY,"-m","app.pc",cwd=SERVER)
    context=env()
    if action=="check": return
    if action=="setup": return install()
    if not (HOME/"phase3.ready").exists() or not PY.exists() or not APK.exists() or not CERT.exists():
        install()
    else:
        import zipfile
        with zipfile.ZipFile(APK) as z:
            rebuild = z.read("assets/pc.crt") != CERT.read_bytes()
        if rebuild:
            build()
    server = start_server()
    try:
        launch(*context)
        if MAC and server is not None:
            exit_code = server.wait()
            if exit_code != 0:
                raise RuntimeError(f"서버가 종료됐습니다 (종료 코드 {exit_code}).")
    except KeyboardInterrupt:
        pass
    finally:
        if MAC and server is not None:
            stop_server(server)


if __name__=="__main__":
    try:
        main(sys.argv[1])
    except Exception as exc:
        print("[ERROR]",exc)
        sys.exit(1)
