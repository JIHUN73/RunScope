"""Android Studio only. Keep the listener on PC loopback."""
import socket
import uvicorn
from app.main import create_app
from wifi import prepare, KEY, CERT

if __name__ == "__main__":
    import os
    os.environ["ANALYSIS_MODE"] = "real"
    listener = socket.socket()
    if os.name == "nt":
        listener.setsockopt(socket.SOL_SOCKET, socket.SO_EXCLUSIVEADDRUSE, 1)
    else:
        listener.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    try:
        listener.bind(("127.0.0.1", 8445))
    except OSError:
        listener.close()
        raise SystemExit("Port 8445 is already in use. Check the running emulator server.")
    from app.pc import configure_folder
    selected = configure_folder()
    if selected is None:
        print("Folder selection cancelled. Server not started.")
        raise SystemExit(0)
    prepare()
    import threading
    from app.gallery import watch
    print("PC videos:",selected,flush=True)
    stop = threading.Event()
    threading.Thread(target=watch,args=(stop,),daemon=True).start()
    app = create_app(emulator=True)
    @app.get("/team-ready")
    def ready():
        return {"team": True, "mode": app.state.mode, "worker": app.state.worker.thread.is_alive()}
    settings = uvicorn.Config(app, host="127.0.0.1", port=8445,
                proxy_headers=False, ssl_keyfile=str(KEY), ssl_certfile=str(CERT))
    uvicorn.Server(settings).run(sockets=[listener])
