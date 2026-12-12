"""One authenticated HTTPS session over a single USB transport."""
import asyncio
import os
from pathlib import Path
import shutil
import signal
import subprocess as sp
import sys
import tempfile

os.umask(0o077)
sys.path.insert(0, str(Path(__file__).resolve().parent))
from usb_host import ROOT, RUNTIME, tools, exclusive, connected, choose, registered, remember
PACKAGE = "app.runscope.mobile.usb"
PORT = 18763
ADB = OPENSSL = None


def command(*args, data=None):
    return sp.run([str(ADB), *args], input=data, stdout=sp.PIPE, stderr=sp.PIPE,
                  check=True, timeout=10).stdout

def certificate(folder, host, openssl):
    key, cert=folder/"server.key",folder/"server.crt"
    config_path = folder/"tls.conf"
    config_path.write_text(f"""[req]
prompt=no
distinguished_name=dn
x509_extensions=server
[dn]
CN={host}
[server]
subjectAltName=IP:{host}
basicConstraints=critical,CA:FALSE
keyUsage=critical,digitalSignature,keyEncipherment
extendedKeyUsage=serverAuth
subjectKeyIdentifier=hash
""")
    sp.run([str(openssl),"req","-x509","-nodes","-newkey","rsa:2048",
            "-days","1","-config",config_path.name,"-keyout",key.name,"-out",cert.name], cwd=folder,
           stdout=sp.DEVNULL, stderr=sp.DEVNULL,check=True)
    return key, cert


async def serve(folder, device):
    os.environ.update(AUTH_ENABLED="true", ANALYSIS_MODE="real", MAX_UPLOAD_MB="50",
                      MPLCONFIGDIR=str(ROOT/"mpl"), TMPDIR=str(folder), TEMP=str(folder), TMP=str(folder))
    tempfile.tempdir = str(folder)
    sys.path.insert(0, str(RUNTIME/"RunScope-Server"))
    import uvicorn
    from app.main import create_app

    if device not in connected(command):
        raise RuntimeError("USB 연결이 변경되었습니다. 실행기를 다시 시작하세요.")
    tid = device.tid
    def adb(*args, data=None):
        return command("-t",tid,*args,data=data)
    def private(script, data=None):
        return adb("shell","-T",f"run-as {PACKAGE} sh -c '{script}'",data=data)
    try:
        private("mkdir -p no_backup")
    except sp.CalledProcessError:
        raise RuntimeError("휴대폰에 RunScope 디버그 APK를 설치하고 USB 디버깅을 허용하세요.") from None
    key, cert = certificate(folder, "127.0.0.1", OPENSSL)
    app=create_app(folder/"session.db")
    if not app.state.auth or app.state.mode != "real":
        raise RuntimeError("인증 또는 분석 모드를 확인하세요.")
    config=uvicorn.Config(app,host="127.0.0.1",port=PORT,ssl_keyfile=str(key),
                          ssl_certfile=str(cert),proxy_headers=False,access_log=False,
                          log_level="warning",timeout_graceful_shutdown=10)
    server=uvicorn.Server(config)
    port=f"tcp:{PORT}"
    if port.encode() in adb("reverse","--list").split():
        raise RuntimeError("USB 포트가 이미 사용 중입니다. 이전 실행 창을 확인해 주세요.")
    adb("reverse","--no-rebind",port,port)
    try:
        private("umask 077; cat > no_backup/pair.tmp && mv no_backup/pair.tmp no_backup/usb-session",
                data=app.state.key.encode()+b"\n"+cert.read_bytes())
        async def watch():
            while not server.started and not server.should_exit:
                await asyncio.sleep(0.1)
            if server.started:
                try:
                    remember(device)
                except OSError:
                    print("기기 등록 정보를 저장할 수 없습니다. 다음 연결에서 다시 확인합니다.")
                print(f"RunScope USB · {device.name} 연결됨. 이 창을 유지하세요. 종료는 Ctrl+C", flush=True)
            while not server.should_exit:
                await asyncio.sleep(2)
                try:
                    if device not in await asyncio.to_thread(connected, command): break
                except (OSError, sp.SubprocessError): break
            server.should_exit=True
        monitor=asyncio.create_task(watch())
        try:
            await server.serve()
        finally:
            monitor.cancel()
    finally:
        for action in [lambda: private("rm -f no_backup/usb-session no_backup/pair.tmp"),
                       lambda: adb("reverse","--remove",port)]:
            try: action()
            except (OSError, sp.SubprocessError): pass

def clean_sessions():
    """Called only under the shared PC lock after an interrupted session."""
    for old in ROOT.glob("session-*"):
        if old.is_dir() and not old.is_symlink() and not old.is_junction():
            shutil.rmtree(old)


def main():
    global ADB, OPENSSL
    ADB, OPENSSL = tools()
    signal.signal(signal.SIGTERM, signal.default_int_handler)
    with exclusive():
        device = choose(connected(command), registered())
        clean_sessions()
        with tempfile.TemporaryDirectory(dir=ROOT, prefix="session-") as tmp:
            asyncio.run(serve(Path(tmp), device))


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        pass
    except BlockingIOError:
        sys.exit("이미 RunScope USB 서버가 실행 중입니다.")
    except sp.SubprocessError:
        sys.exit("USB 연결, 디버깅 허용 상태 및 OpenSSL 설치를 확인하세요.")
    except (RuntimeError, EOFError) as error:
        sys.exit(str(error))
