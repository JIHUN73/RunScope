import json, os, shutil, subprocess, sys, tempfile
import signal
from pathlib import Path
import re
import sqlite3
import threading
import time
from contextlib import closing


from fastapi import HTTPException

from .analyzer import MockAnalyzer
from .database import query
from .guard import log


class Worker:
    def __init__(self, db, folder, mode="mock"):
        self.mode = mode
        self.analyzer = MockAnalyzer()
        self.db = db
        self.folder = folder
        self.lock = threading.RLock()
        self.stop = threading.Event()
        self.wake = threading.Event()
        self.thread = threading.Thread(target=self.run, daemon=True)

    def sql(self, statement, args=()):
        with closing(sqlite3.connect(self.db)) as conn, conn:
            return conn.execute(statement, args).fetchone()

    def start(self):
        query(self.db, "SELECT 1")
        self.folder.mkdir(parents=True, exist_ok=True)
        self.sql("""CREATE TABLE IF NOT EXISTS queue(
            id TEXT PRIMARY KEY, state TEXT, progress INTEGER, queued REAL, elapsed REAL)""")
        self.sql("UPDATE queue SET state='QUEUED', progress=0 WHERE state='PROCESSING'")
        for path in self.folder.glob("*.upload"):
            if re.fullmatch("[0-9a-f]{32}", path.stem) and not self.sql(
                "SELECT 1 FROM queue WHERE id=? AND state IN ('UPLOADED','QUEUED')", (path.stem,)
            ):
                path.unlink(missing_ok=True)
        self.expire()
        self.thread.start()

    def close(self):
        self.stop.set()
        self.wake.set()
        self.thread.join()

    def path(self, key):
        if not re.fullmatch("[0-9a-f]{32}", key):
            raise HTTPException(404, "Unknown ID")
        return self.folder / (key + ".upload")

    def save(self, key, speed, info, video):
        path = self.path(key)
        video.file.seek(0)
        try:
            with path.open("xb") as out:
                while chunk := video.file.read(1024 * 1024):
                    out.write(chunk)
            with closing(sqlite3.connect(self.db)) as conn, conn:
                conn.execute("INSERT INTO jobs VALUES(?,?,NULL)", (key, speed))
                conn.execute("INSERT INTO video_info VALUES(?,?,?,?,?,?,?)", (key, *info))
                conn.execute("INSERT INTO queue VALUES(?,'UPLOADED',0,NULL,NULL)", (key,))
        except Exception:
            path.unlink(missing_ok=True)
            raise

    def status(self, key):
        row = self.sql("""SELECT q.state,q.progress,q.elapsed,j.result IS NOT NULL
            FROM jobs j LEFT JOIN queue q USING(id) WHERE j.id=?""", (key,))
        if not row:
            raise HTTPException(404, "Unknown ID")
        state, progress, elapsed, done = row
        return dict(job_id=key, status=state or ("COMPLETED" if done else "REUPLOAD_REQUIRED"),
                    progress=100 if done else progress or 0, processing_time=elapsed)

    def enqueue(self, key):
        with self.lock:
            state = self.status(key)["status"]
            if state == "UPLOADED":
                self.sql("UPDATE queue SET state='QUEUED', queued=? WHERE id=?", (time.time(), key))
                self.wake.set()
            elif state not in ("QUEUED", "PROCESSING", "COMPLETED"):
                raise HTTPException(409, "Upload again")
            return self.status(key)

    def clear(self, key, delete=False):
        with self.lock:
            if delete and not self.sql("SELECT 1 FROM jobs WHERE id=?", (key,)):
                return
            state = self.status(key)["status"]
            if not delete and state not in ("UPLOADED","QUEUED","PROCESSING","CANCELLED"):
                raise HTTPException(409, "Cannot cancel this job")
            if self.sql("SELECT 1 FROM queue WHERE id=?", (key,)):
                self.path(key).unlink(missing_ok=True)
            with closing(sqlite3.connect(self.db)) as conn, conn:
                if delete:
                    for table in ("queue", "video_info", "jobs"):
                        conn.execute(f"DELETE FROM {table} WHERE id=?", (key,))
                else:
                    conn.execute("UPDATE queue SET state='CANCELLED' WHERE id=?", (key,))

    def expire(self):
        self.next_cleanup = time.monotonic() + 60
        with self.lock:
            with closing(sqlite3.connect(self.db)) as conn:
                rows = conn.execute("SELECT id FROM queue WHERE state='UPLOADED'").fetchall()
            for key, in rows:
                path = self.path(key)
                try:
                    if not path.exists() or time.time() - path.stat().st_mtime >= 300:
                        self.clear(key, delete=True)
                except OSError:
                    log.warning("Upload cleanup deferred")
            with closing(sqlite3.connect(self.db)) as conn:
                stale = conn.execute("SELECT id FROM queue WHERE state IN ('COMPLETED','FAILED','CANCELLED') AND queued < ?", (time.time()-900,)).fetchall()
            for key, in stale:
                self.clear(key, delete=True)

    def run(self):
        while not self.stop.is_set():
            self.wake.wait(0.5)
            self.wake.clear()
            while not self.stop.is_set():
                if time.monotonic() >= self.next_cleanup:
                    self.expire()
                with self.lock:
                    row = self.sql("SELECT id FROM queue WHERE state='QUEUED' ORDER BY queued,rowid LIMIT 1")
                    if not row:
                        break
                    key = row[0]
                    self.sql("UPDATE queue SET state='PROCESSING', progress=10 WHERE id=?", (key,))
                try:
                    self.process(key)
                except Exception:
                    log.exception("Analysis job failed")
                    with self.lock:
                        self.sql("UPDATE queue SET state='FAILED' WHERE id=? AND state='PROCESSING'", (key,))
                        try:
                            self.path(key).unlink(missing_ok=True)
                        except OSError:
                            log.warning("File cleanup deferred until restart")

    def process(self, key):
        started = time.monotonic()
        if self.mode == "real":
            return self.live(key, started)
        for progress in (35, 65, 90, 100):
            if self.stop.wait(0.5):
                return
            with self.lock:
                if not self.sql("SELECT 1 FROM queue WHERE id=? AND state='PROCESSING'", (key,)):
                    return
                if not self.path(key).is_file():
                    raise FileNotFoundError("Missing upload")
                if progress < 100:
                    self.sql("UPDATE queue SET progress=? WHERE id=?", (progress, key))
                    continue
                speed = self.sql("SELECT speed FROM jobs WHERE id=?", (key,))[0]
                result = self.analyzer.analyze(self.path(key), speed, key)
                elapsed = round(time.monotonic() - started, 3)
                with closing(sqlite3.connect(self.db)) as conn, conn:
                    conn.execute("UPDATE jobs SET result=? WHERE id=?", (json.dumps(result, allow_nan=False), key))
                    conn.execute("UPDATE queue SET state='COMPLETED', progress=100, elapsed=? WHERE id=?", (elapsed,key))
                self.path(key).unlink(missing_ok=True)
                log.info("Mock job completed in %.3fs", elapsed)

    def live(self, key, started):
        def active():
            return self.sql("SELECT 1 FROM queue WHERE id=? AND state='PROCESSING'", (key,))

        with tempfile.TemporaryDirectory(prefix="runscope-") as tmp:
            with self.lock:
                if not active():
                    return
                speed = self.sql("SELECT speed FROM jobs WHERE id=?", (key,))[0]
                shutil.copyfile(self.path(key), Path(tmp) / "input.mp4")
            script = Path(__file__).resolve().parents[1] / "live_job.py"
            with subprocess.Popen([sys.executable, "-X", "utf8", script, tmp, str(speed), key],
                                  start_new_session=os.name != "nt") as child:
                try:
                    while child.poll() is None:
                        if self.stop.wait(0.4) or not active():
                            return
                        if time.monotonic() - started > 600:
                            raise TimeoutError("Inference timeout")
                finally:
                    if child.poll() is None:
                        if os.name == "nt":
                            subprocess.run(["taskkill","/T","/F","/PID",str(child.pid)], capture_output=True)
                        else:
                            try:
                                os.killpg(child.pid, signal.SIGKILL)
                            except ProcessLookupError:
                                pass
                        if child.poll() is None:
                            child.kill()
                        child.wait()
                if child.returncode:
                    raise RuntimeError("Inference subprocess failed")
            result = (Path(tmp) / "result.json").read_text(encoding="utf8")
            with self.lock:
                if not active():
                    return
                elapsed = round(time.monotonic() - started, 3)
                with closing(sqlite3.connect(self.db)) as conn, conn:
                    conn.execute("UPDATE jobs SET result=? WHERE id=?", (result, key))
                    conn.execute("UPDATE queue SET state='COMPLETED', progress=100, elapsed=? WHERE id=?", (elapsed,key))
                self.path(key).unlink(missing_ok=True)
                log.info("AI job completed in %.3fs", elapsed)
