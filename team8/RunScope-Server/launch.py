"""Reserve the local port before starting the database worker."""
import socket
import uvicorn


def main():
    with socket.socket() as listener:
        listener.setsockopt(socket.SOL_SOCKET, socket.SO_EXCLUSIVEADDRUSE, 1)
        try:
            listener.bind(("127.0.0.1", 8000))
        except OSError as exc:
            if exc.winerror not in (10048, 10013):
                raise
            print("Port 8000 is unavailable. Stop the previous RunScope server with Ctrl+C and retry.")
            return 1
        server = uvicorn.Server(uvicorn.Config("app.main:app", host="127.0.0.1", port=8000, proxy_headers=False))
        server.run(sockets=[listener])
        return 0 if server.started else 1


if __name__ == "__main__":
    raise SystemExit(main())
