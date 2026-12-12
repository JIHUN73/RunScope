import av
from fastapi.testclient import TestClient as Client
from app.analyzer import sample
from app import main, routes
from app.database import query
import sqlite3
import pytest

import time


def TestClient(app):
    return Client(app, headers={"X-RunScope-Key":app.state.key})


@pytest.fixture
def video(tmp_path):
    p = tmp_path/"test.mp4"
    with av.open(str(p),"w") as out:
        s = out.add_stream("mpeg4",rate=25)
        s.width=s.height=64
        f=av.VideoFrame(64,64,"yuv420p")
        for plane in f.planes:
            plane.update(bytes(plane.buffer_size))
        out.mux(s.encode(f))
        out.mux(s.encode())
    return p.read_bytes()


def upload(c, video):
    return c.post("/api/v1/videos",files={"video":("t.mp4",video)},data={"speed_kmh":10})


def wait(c, url, state):
    for _ in range(100):
        data = c.get(url+"/status").json()
        if data["status"] == state:
            return data
        time.sleep(.05)
    pytest.fail(str(data))


def test_demo(tmp_path, video):
    db = tmp_path/"test.db"
    with TestClient(main.create_app(db)) as c:
        assert c.get("/health").json()["mode"]=="mock"
        assert upload(c,b"bad").status_code==422
        data = upload(c,video).json()
        key = data["video_id"]
        path = tmp_path/"uploads"/(key+".upload")
        assert path.read_bytes()==video
        url=routes.base+"/"+key
        assert query(db,"SELECT width,height,fps FROM video_info")== (64,64,25)
        assert c.get(url+"/result").status_code==409
        assert c.post(routes.base,json=data).json()["status"]=="QUEUED"
        wait(c,url,"PROCESSING")
    with TestClient(main.create_app(db)) as c:
        assert wait(c,url,"COMPLETED")["progress"]==100
        assert not path.exists()
        assert c.get(url+"/result").json()==dict(sample,job_id=key)
        assert c.delete(url).status_code==204
        assert c.delete(url).status_code==204
        assert c.get(url+"/result").status_code==404
        assert query(db,"SELECT count(*) FROM video_info")== (0,)


def test_cancel(tmp_path, video):
    with TestClient(main.create_app(tmp_path/"test.db")) as c:
        a,b = [upload(c,video).json() for _ in range(2)]
        u,v = [routes.base+"/"+x["video_id"] for x in (a,b)]
        c.post(routes.base,json=a)
        wait(c,u,"PROCESSING")
        c.post(routes.base,json=b)
        assert c.get(v+"/status").json()["status"]=="QUEUED"
        assert c.post(v+"/cancel").json()["status"]=="CANCELLED"
        assert c.post(u+"/cancel").json()["status"]=="CANCELLED"
        assert c.post(routes.base,json=a).status_code==409
        assert not list((tmp_path/"uploads").iterdir())


def test_delete_running(tmp_path, video):
    with TestClient(main.create_app(tmp_path/"test.db")) as c:
        a = upload(c,video).json()
        u = routes.base+"/"+a["video_id"]
        c.post(routes.base,json=a)
        wait(c,u,"PROCESSING")
        assert c.delete(u).status_code==204
        time.sleep(.6)
        assert c.get(u+"/status").status_code==404
        assert not list((tmp_path/"uploads").iterdir())


def test_legacy(tmp_path):
    db = tmp_path/"legacy.db"
    con = sqlite3.connect(db)
    con.execute("CREATE TABLE jobs(id TEXT PRIMARY KEY, speed REAL, result TEXT)")
    con.execute("INSERT INTO jobs VALUES(?,?,?)", ("old", 10, '{"schema":2}'))
    con.commit()
    con.close()
    c = TestClient(main.create_app(db))
    assert c.get(routes.base+"/old/result").json() == {"schema":2}


def test_invalid_mode(monkeypatch):
    monkeypatch.setenv("ANALYSIS_MODE","invalid")
    with pytest.raises(ValueError):
        main.create_app()


def test_limit(tmp_path,monkeypatch):
    monkeypatch.setenv("MAX_UPLOAD_MB","1")
    c = TestClient(main.create_app(tmp_path/"test.db"))
    r = c.post("/api/v1/videos",files={"video":("big.mp4",bytes(1048577))},data={"speed_kmh":10})
    assert r.status_code == 413


def test_expire(tmp_path, video):
    import os
    app = main.create_app(tmp_path/"test.db")
    with TestClient(app) as c:
        key = upload(c,video).json()["video_id"]
        path = app.state.worker.path(key)
        os.utime(path,(1,1))
        app.state.worker.expire()
        assert not path.exists()
        assert c.get(routes.base+"/"+key+"/status").status_code == 404


def test_real_rejects_short_video(tmp_path, video, monkeypatch):
    monkeypatch.setenv("ANALYSIS_MODE", "real")
    with TestClient(main.create_app(tmp_path/"real.db")) as c:
        key = upload(c, video).json()["video_id"]
        url = "/api/v1/analyses/" + key
        c.post("/api/v1/analyses", json={"video_id":key})
        for _ in range(240):
            state = c.get(url+"/status").json()["status"]
            if state not in ("PROCESSING", "QUEUED"):
                break
            time.sleep(.5)
        assert state == "COMPLETED"
        result = c.get(url+"/result").json()
        assert result["source"] == "live" and result["quality_gate"]["status"] == "hold"
        assert result["quality_gate"]["reason"] == "VIDEO_TOO_SHORT"
        assert "images" not in result and "score" not in result
        assert not list((tmp_path/"uploads").glob("*.upload"))


def test_live_requires_complete_stride():
    from live_job import report
    data = report({"strides":[], "best_id":None}, "test")
    assert data["quality_gate"]["status"] == "hold"
