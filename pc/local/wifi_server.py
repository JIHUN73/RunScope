"""RunScope PC. Temporary HTTPS on a single private IPv4 interface."""
import asyncio
import hashlib
import hmac
import ipaddress
import json
import os
from pathlib import Path
import re
import secrets
import signal
import socket
import ssl
import subprocess
import sys
import tempfile
import time

from usb_host import ROOT, RUNTIME, WINDOWS, exclusive, openssl_path
from usb_server import certificate, clean_sessions

PORT, DISCOVERY = 18764, 38443
MAGIC = b"RunScope2\x00"
ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ"
PRIVATE = [ipaddress.ip_network(s) for s in ("10.0.0.0/8","172.16.0.0/12","192.168.0.0/16")]


def private_link(ip, prefix):
    addr = ipaddress.IPv4Interface(f"{ip}/{prefix}")
    if (addr.network.prefixlen >= 31 or addr.ip in (addr.network.network_address, addr.network.broadcast_address)
            or not any(addr.network.subnet_of(block) for block in PRIVATE)):
        raise ValueError("Not a private LAN")
    return addr


def interfaces():
    def run(*args):
        return subprocess.check_output(args, stderr=subprocess.DEVNULL, timeout=12).decode().strip()
    if WINDOWS:
        script = """$ErrorActionPreference='Stop'
        $rows = @(Get-NetIPConfiguration | Where-Object {$_.NetAdapter.Status -eq 'Up' -and
          $_.IPv4DefaultGateway -and $_.NetAdapter.HardwareInterface} | ForEach-Object {
          foreach($a in $_.IPv4Address){[PSCustomObject]@{ip=$a.IPAddress;prefix=$a.PrefixLength}}
        }); ConvertTo-Json -InputObject $rows -Compress"""
        rows = json.loads(run("powershell.exe", "-NoProfile", "-NonInteractive", "-Command",script))
        values = [(row["ip"],row["prefix"]) for row in rows]
    else:
        values = []
        for name in run("/sbin/ifconfig","-l").split():
            if not re.fullmatch(r"en\d+", name):
                continue
            info = run("/sbin/ifconfig", name)
            if "status: active" not in info:
                continue
            for addr, mask in re.findall(r"inet ([\d.]+) netmask (0x[\da-fA-F]+)",info):
                values.append((addr,str(ipaddress.IPv4Address(int(mask,16)))))
    links = []
    for ip, prefix in values:
        try:
            addr = private_link(ip,prefix)
        except ValueError:
            continue
        if addr not in links:
            links.append(addr)
    return links


def select(links):
    if not links:
        raise RuntimeError("Wi-Fi 또는 공유기에 연결된 사설 IPv4 주소가 없습니다.")
    if len(links)==1:
        return links[0]
    for n,link in enumerate(links,1):
        print(n,link.ip)
    reply = input("휴대폰과 같은 네트워크의 PC 주소 번호를 선택하세요. ").strip()
    if reply not in [str(i+1) for i in range(len(links))]:
        raise RuntimeError("선택을 취소했습니다.")
    return links[int(reply)-1]


class Pairing:
    """Only a proof bound to this certificate may claim the session."""
    def __init__(self, code, der):
        self.key = hashlib.pbkdf2_hmac('sha256', code.encode('ascii'), hashlib.sha256(der).digest(), 100000)
        self.beacon = MAGIC + hmac.digest(self.key,b"pc","sha256") + der
        self.paired = None
        self.last = time.monotonic()

    def expired(self):
        return time.monotonic()-self.last > (1800 if self.paired else 300)

    def authorize(self, token, ip, ready):
        if self.expired() or not re.fullmatch(r"[0-9a-f]{32}\.[0-9a-f]{64}",token):
            return False
        if self.paired is None:
            if not ready:
                return False
            nonce,proof = token.split(".")
            expected = hmac.digest(self.key, b"phone:"+nonce.encode("ascii"), "sha256").hex()
            if not hmac.compare_digest(expected,proof):
                return False
            self.paired = token
            self.key = self.beacon = None
        if not hmac.compare_digest(self.paired,token):
            return False
        self.last = time.monotonic()
        return True


async def serve(folder, link):
    os.environ.update(AUTH_ENABLED="true", ANALYSIS_MODE="real", MAX_UPLOAD_MB="50",
                      MPLCONFIGDIR=str(ROOT/"mpl"), TMPDIR=str(folder), TEMP=str(folder), TMP=str(folder))
    tempfile.tempdir = str(folder)
    sys.path.insert(0,str(RUNTIME/"RunScope-Server"))
    import uvicorn
    from app.main import create_app
    from starlette.responses import Response

    app = create_app(folder/"session.db")
    if not app.state.auth or app.state.mode != "real":
        raise RuntimeError("분석 서버의 인증 설정을 확인하세요.")
    host = str(link.ip)
    key, cert = certificate(folder,host,openssl_path())
    code = ''.join(secrets.choice(ALPHABET) for _ in range(12))
    pair = Pairing(code,ssl.PEM_cert_to_DER_cert(cert.read_text(encoding="ascii")))
    app.state.wifi_network = link.network
    app.state.device = pair

    async def private(scope,receive,send):
        if scope["type"] == "http" and (not scope["path"].startswith("/api/v1/") or
                any(k==b"origin" for k,_ in scope["headers"])):
            return await Response(status_code=403)(scope,receive,send)
        await app(scope,receive,send)

    config = uvicorn.Config(private,host=host,port=PORT,ssl_keyfile=str(key),ssl_certfile=str(cert),
                            proxy_headers=False,access_log=False,log_level="warning",ws="none",
                            limit_concurrency=12,timeout_graceful_shutdown=10)
    server = uvicorn.Server(config)
    def connected():
        try:
            with socket.socket(socket.AF_INET,socket.SOCK_DGRAM) as probe:
                probe.bind((host,0))
            return True
        except OSError:
            print("PC 네트워크가 변경되어 연결을 종료합니다.",flush=True)
            server.should_exit = True
            return False

    async def watch():
        while not server.started and not server.should_exit:
            await asyncio.sleep(.1)
        if not server.started:
            return
        print(f"RunScope Wi-Fi · PC 주소 {host}",flush=True)
        print("앱에서 Wi-Fi를 선택하고 5분 안에 연결 코드를 입력하세요.",flush=True)
        print("연결 코드  " + " ".join(code[i:i+4] for i in range(0,12,4)),flush=True)
        print("코드는 다른 사람에게 공유하지 마세요. 종료는 Ctrl+C",flush=True)
        with socket.socket(socket.AF_INET,socket.SOCK_DGRAM) as udp:
            udp.setsockopt(socket.SOL_SOCKET,socket.SO_BROADCAST,1)
            udp.bind((host,DISCOVERY))
            udp.setblocking(False)
            while not server.should_exit and not pair.paired and not pair.expired() and connected():
                # The public certificate and proof contain neither the code nor a usable client key.
                try:
                    udp.sendto(pair.beacon,(str(link.network.broadcast_address),DISCOVERY))
                except OSError:
                    pass
                until = time.monotonic()+1
                while time.monotonic()<until and not pair.paired:
                    try:
                        data,source = udp.recvfrom(1200)
                        if (len(data)==1100 and data.startswith(MAGIC) and
                                ipaddress.IPv4Address(source[0]) in link.network):
                            udp.sendto(pair.beacon,source)
                    except BlockingIOError:
                        pass
                    await asyncio.sleep(.1)
        if pair.paired:
            print("휴대폰 한 대가 인증되었습니다. 분석이 끝날 때까지 창을 유지하세요.",flush=True)
        while not server.should_exit and not pair.expired() and connected():
            await asyncio.sleep(1)
        if pair.expired():
            print("연결 시간이 만료되었습니다. 다시 사용하려면 실행기를 재시작하세요.",flush=True)
            server.should_exit=True

    monitor = asyncio.create_task(watch())
    server_task = asyncio.create_task(server.serve())
    try:
        done,_ = await asyncio.wait((monitor,server_task),return_when=asyncio.FIRST_COMPLETED)
        if monitor in done:
            server.should_exit=True
            await monitor
        await server_task
    finally:
        monitor.cancel()
        server.should_exit=True
        await asyncio.gather(monitor,server_task,return_exceptions=True)


def main():
    signal.signal(signal.SIGTERM,signal.default_int_handler)
    with exclusive():
        link = select(interfaces())
        clean_sessions()
        with tempfile.TemporaryDirectory(dir=ROOT,prefix="session-") as tmp:
            asyncio.run(serve(Path(tmp),link))
