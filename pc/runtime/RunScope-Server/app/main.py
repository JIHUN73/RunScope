from contextlib import asynccontextmanager
import secrets
from fastapi import FastAPI, HTTPException
from fastapi.exceptions import RequestValidationError
from .guard import Guard, open_log, error, log

from .config import ROOT, settings
from .platform_paths import team_home
from .routes import router
from .worker import Worker


@asynccontextmanager
async def lifespan(app):
    worker = Worker(app.state.db, app.state.folder, app.state.mode)
    app.state.worker = worker
    handler = open_log(app.state.folder.parent / "logs")
    try:
        worker.start()
        log.info("Worker ready")
        if not app.state.auth:
            print("Local server, localhost only, API key disabled", flush=True)
        elif app.state.show_key:
            print("Swagger Authorize / X-RunScope-Key:", app.state.key, flush=True)
        yield
    finally:
        if worker.thread.is_alive():
            worker.close()
        log.removeHandler(handler)
        handler.close()


def create_app(db=None, *, emulator=False):
    server = FastAPI(title="RunScope · Local Server", lifespan=lifespan)
    server.state.db = db or ROOT / "storage" / "jobs.db"
    server.state.folder = (db.parent / "uploads" if db else
                           team_home() / "uploads")
    server.state.mode, server.state.limit, server.state.auth = settings()
    server.state.emulator = emulator
    if emulator:
        server.state.auth = False
        server.state.folder = server.state.folder.parent / "emulator-uploads"
        if db is None:
            server.state.db = server.state.folder.parent / "emulator.db"
    if db is None and server.state.mode == "real":
        server.state.db = server.state.db.with_suffix(".real.db")
        server.state.folder = server.state.folder.with_name(server.state.folder.name + "-real")
    server.state.key = secrets.token_urlsafe(18)
    server.state.show_key = db is None
    server.add_middleware(Guard)
    server.include_router(router)
    if emulator:
        from .pc import router as pc_router
        server.include_router(pc_router)
    if not server.state.auth:
        schema = server.openapi()
        for path in schema["paths"].values():
            for operation in path.values():
                operation.pop("security", None)
        schema["components"].pop("securitySchemes", None)

    @server.exception_handler(HTTPException)
    async def http_error(request, exc):
        codes = {404:"UNKNOWN_ID",409:"STATE_CONFLICT",413:"TOO_LARGE",
                 422:"INVALID_VIDEO",507:"STORAGE_ERROR"}
        return error(exc.status_code, codes.get(exc.status_code,"REQUEST_ERROR"), str(exc.detail))

    @server.exception_handler(RequestValidationError)
    async def invalid(request, exc):
        return error(422,"INVALID_INPUT","Check required fields and speed (0, 40]")

    @server.exception_handler(Exception)
    async def internal(request, exc):
        log.error("Internal failure: %s", type(exc).__name__)
        return error(500,"SERVER_ERROR","Internal server error")
    return server


app = create_app()
