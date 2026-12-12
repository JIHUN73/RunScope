"""Paired local Wi-Fi demo. Never broadcast credentials."""
import ipaddress
import json
import os
from pathlib import Path
import hashlib
import re
import socket
import subprocess
import sys
from tempfile import TemporaryDirectory
import threading

import uvicorn

from app.main import create_app
from app.platform_paths import team_home

HOME = team_home() / "pair"
CERT = HOME / "server.crt"
KEY = HOME / "server.key"
APPROVED = HOME / "approved.sha256"
BEACON = b"RunScope/1:8443"


def prepare():
    HOME.mkdir(parents=True,exist_ok=True)
    if not (KEY.exists() or CERT.exists()):
        default_exe = Path(os.environ["ProgramFiles"]) / "Git/usr/bin/openssl.exe" if os.name == "nt" else "openssl"
        exe = os.getenv("RUNSCOPE_OPENSSL") or str(default_exe)
        with TemporaryDirectory(dir=HOME) as tmp:
            work = Path(tmp)
            config = work / "openssl.cnf"
            config.write_text("[req]\ndistinguished_name = dn\n"
                              "prompt = no\nx509_extensions = extensions\n"
                              "[dn]\nCN = runscope.local\n"
                              "[extensions]\nsubjectAltName = DNS:runscope.local\n", encoding="ascii")
            temp_key, temp_cert = work / KEY.name, work / CERT.name
            subprocess.run([exe, "req", "-x509", "-newkey", "rsa:2048", "-nodes",
                            "-keyout", str(temp_key), "-out", str(temp_cert),
                            "-days", "730", "-config", str(config)], check=True, stderr=subprocess.PIPE)
            temp_key.replace(KEY)
            temp_cert.replace(CERT)
    if not KEY.exists() or not CERT.exists():
        raise RuntimeError("Incomplete PC certificate pair")


class Device:
    def __init__(self, path=APPROVED):
        self.path = path
        self.pending = False
        self.lock = threading.Lock()

    def authorize(self, key, peer, ready):
        if not re.fullmatch(r"[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}", key):
            return False
        digest = hashlib.sha256(key.encode()).hexdigest()
        with self.lock:
            if self.path.exists():
                return self.path.read_text(encoding="ascii").strip() == digest
            if ready and not self.pending:
                self.pending = True
                threading.Thread(target=self.ask,args=(digest,peer),daemon=True).start()
        return False

    def ask(self, digest, peer):
        try:
            reply = input(f"Allow your phone at {peer}? Only approve your current request [y/N]: ")
            if reply.strip().lower()=="y":
                with self.path.open("x",encoding="ascii") as f:
                    f.write(digest)
                print("Approved. Retry in app if needed.",flush=True)
        finally:
            with self.lock:
                self.pending = False


def network():
    command = """
    Get-NetIPConfiguration | Where-Object { $_.IPv4DefaultGateway -and $_.NetAdapter.Status -eq 'Up' } |
    ForEach-Object { $nic=$_; $_.IPv4Address | ForEach-Object {
      [pscustomobject]@{ip=$_.IPAddress; prefix=$_.PrefixLength; gw=$nic.IPv4DefaultGateway[0].NextHop;
       wifi=($nic.InterfaceAlias -match 'Wi-Fi|WLAN' -or $nic.NetAdapter.NdisPhysicalMedium -eq 9)}
    }} | ConvertTo-Json -Compress
    """
    data = json.loads(subprocess.check_output(["powershell.exe","-NoProfile","-Command",command]) or b"[]")
    options = []
    for item in data if isinstance(data,list) else [data]:
        addr = ipaddress.IPv4Interface(f"{item['ip']}/{item['prefix']}")
        gateway = ipaddress.IPv4Address(item["gw"])
        if gateway in addr.network and any(addr.ip in ipaddress.ip_network(n) for n in
                                            ("10.0.0.0/8","172.16.0.0/12","192.168.0.0/16")):
            options.append((item["wifi"],addr,gateway))
    choices = [r for r in options if r[0]] or options
    if len(choices) != 1:
        raise RuntimeError("Connect PC to one private Wi-Fi or phone hotspot and retry")
    return choices[0][1:]


def advertise(stop, addr, gateway):
    with socket.socket(socket.AF_INET,socket.SOCK_DGRAM) as sock:
        sock.setsockopt(socket.SOL_SOCKET,socket.SO_BROADCAST,1)
        sock.bind((str(addr.ip),0))
        while not stop.is_set():
            for target in {addr.network.broadcast_address, gateway}:
                try:
                    sock.sendto(BEACON,(str(target),38443))
                except OSError as exc:
                    print("Discovery failed:",exc)
            stop.wait(1)


def serve(addr,gateway):
    os.environ["ANALYSIS_MODE"] = "real"
    app=create_app()
    app.state.auth=True
    app.state.show_key=False
    app.state.device=Device()
    app.state.wifi_network=addr.network
    app.state.folder=app.state.folder.parent / "wifi-uploads-real"
    app.state.db=app.state.db.with_name("wifi.real.db")
    stop=threading.Event()
    thread=threading.Thread(target=advertise,args=(stop,addr,gateway),daemon=True)
    print("RunScope Wi-Fi",addr,"HTTPS 8443 / UDP 38443",flush=True)
    thread.start()
    try:
        uvicorn.run(app,host=str(addr.ip),port=8443,proxy_headers=False,
                    ssl_keyfile=str(KEY),ssl_certfile=str(CERT),access_log=False)
    finally:
        stop.set()
        thread.join(2)


if __name__=="__main__":
    prepare()
    if "--prepare" not in sys.argv:
        addr,gw=network()
        if "--check" in sys.argv:
            print(addr,gw)
        else:
            serve(addr,gw)
