import logging
import secrets
import time
from logging.handlers import RotatingFileHandler

from fastapi import Security
from fastapi.security import APIKeyHeader
from starlette.datastructures import Headers
from starlette.responses import JSONResponse

header = APIKeyHeader(name="X-RunScope-Key", auto_error=False)
log = logging.getLogger("runscope")


def documented_key(key=Security(header)):
    """Authentication is enforced before multipart parsing by Guard."""


def open_log(folder):
    folder.mkdir(parents=True, exist_ok=True)
    handler = RotatingFileHandler(folder / "server.log", maxBytes=1000000,
                                  backupCount=3, encoding="utf8")
    handler.setFormatter(logging.Formatter("%(asctime)s %(levelname)s %(message)s"))
    log.setLevel(logging.INFO)
    log.addHandler(handler)
    return handler


def error(status, code, detail):
    return JSONResponse({"error_code": code, "detail": detail, "message": detail,
                         "retryable": status >= 500}, status_code=status)


class Guard:
    def __init__(self, app):
        self.app = app

    async def __call__(self, scope, receive, send):
        if scope["type"] != "http":
            return await self.app(scope, receive, send)
        state = scope["app"].state
        network = getattr(state, "wifi_network", None)
        if network is not None:
            from ipaddress import ip_address
            if not scope.get("client") or ip_address(scope["client"][0]) not in network:
                return await error(403,"LAN_ONLY","Local network only")(scope,receive,send)
        headers = Headers(scope=scope)
        start = time.monotonic()

        async def record(message):
            if message["type"] == "http.response.start":
                route = getattr(scope.get("route"), "path", "request")
                log.info("%s %s %s %.3fs", scope["method"], route,
                         message["status"], time.monotonic()-start)
            await send(message)

        if scope["path"].startswith("/api/"):
            if network is not None:
                if not state.device.authorize(headers.get("X-RunScope-Key",""), scope["client"][0],
                                              scope["path"]=="/api/v1/wifi-ready"):
                    return await error(401,"NOT_PAIRED","Approve device on PC")(scope,receive,record)
            elif not state.auth:
                port = (scope.get("server") or ("",8000))[1]
                peer = (scope.get("client") or ("",))[0]
                allowed_hosts = {f"127.0.0.1:{port}", f"localhost:{port}"}
                if getattr(state, "emulator", False) and port == 8445:
                    allowed_hosts.add("10.0.2.2:8445")
                if peer not in ("127.0.0.1", "::1") or headers.get("origin") not in (
                    None, "http://127.0.0.1:8000", "http://localhost:8000"
                ) or headers.get("host") not in allowed_hosts:
                    return await error(403,"LOCAL_ONLY","Local requests only")(scope, receive, record)
            elif not secrets.compare_digest(headers.get("X-RunScope-Key","").encode(), state.key.encode()):
                return await error(401, "UNAUTHORIZED", "Check connection key")(scope, receive, record)
            if scope["method"] in ("POST","PUT","PATCH"):
                size = headers.get("content-length","")
                if not size.isascii() or not size.isdigit() or len(size)>18 or "transfer-encoding" in headers:
                    return await error(411,"LENGTH_REQUIRED","Send Content-Length")(scope, receive, record)
                limit = state.limit*1024**2+65536 if scope["path"].rstrip("/")=="/api/v1/videos" else 65536
                if int(size)>limit:
                    return await error(413,"TOO_LARGE","Request too large")(scope, receive, record)
        await self.app(scope, receive, record)
