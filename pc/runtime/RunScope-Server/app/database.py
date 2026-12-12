from contextlib import closing
import sqlite3


def query(db, sql, args=()):
    db.parent.mkdir(exist_ok=True)
    with closing(sqlite3.connect(db)) as conn, conn:
        conn.execute("CREATE TABLE IF NOT EXISTS jobs(id TEXT PRIMARY KEY, speed REAL, result TEXT)")
        conn.execute("""CREATE TABLE IF NOT EXISTS video_info(
            id TEXT PRIMARY KEY, size_bytes INTEGER, width INTEGER,
            height INTEGER, fps REAL, duration_sec REAL, frame_count INTEGER
        )""")
        return conn.execute(sql, args).fetchone()
