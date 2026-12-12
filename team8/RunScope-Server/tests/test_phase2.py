from copy import deepcopy
import json

import av
from fastapi.testclient import TestClient
import pytest

from app.analyzer import PythonAnalyzer, sample
from app.main import create_app
from app.result_adapter import PHASES, validate


def test_key_and_log(tmp_path):
    app = create_app(tmp_path/"db")
    with TestClient(app) as client:
        spec = client.get("/openapi.json").json()
        assert spec["paths"]["/api/v1/videos"]["post"]["security"]
        assert client.get("/health").status_code == 200
        for key in ("", "incorrect"):
            r = client.post("/api/v1/videos", headers={"X-RunScope-Key":key})
            assert r.status_code == 401
            assert r.json()["error_code"] == "UNAUTHORIZED"
        client.headers["X-RunScope-Key"] = app.state.key
        r = client.post("/api/v1/videos", headers={"content-length":"999999999"},content=b"x")
        assert r.status_code == 413
        assert client.post("/api/v1/analyses",json={}).json()["error_code"] == "INVALID_INPUT"
    log = (tmp_path/"logs/server.log").read_text()
    assert "401" in log and app.state.key not in log
    assert create_app(tmp_path/"db").state.key != app.state.key


def test_multiframe(tmp_path):
    path = tmp_path/"movie.mp4"
    with av.open(str(path),"w") as out:
        stream = out.add_stream("mpeg4",rate=10)
        stream.width = stream.height = 64
        for _ in range(20):
            frame = av.VideoFrame(64,64,"yuv420p")
            for plane in frame.planes:
                plane.update(bytes(plane.buffer_size))
            out.mux(stream.encode(frame))
        out.mux(stream.encode())
    app = create_app(tmp_path/"db")
    with TestClient(app, headers={"X-RunScope-Key":app.state.key}) as client:
        r = client.post("/api/v1/videos",files={"video":("movie.mp4",path.read_bytes())},data={"speed_kmh":10})
        assert r.status_code == 201
        assert client.delete("/api/v1/analyses/"+r.json()["video_id"]).status_code==204


def test_bridge(tmp_path):
    calls = []
    def fake(path, speed, folder):
        assert path == tmp_path and speed == 10 and folder.is_dir()
        calls.append(folder)
        scenes = [dict(stage=i,frame=i,ms=i*100) for i in range(1,5)]
        return dict(best_id=1, valid=5, passed=4, score=80,
                    strides=[dict(id=i,scenes=scenes) for i in range(1,6)])
    hold = PythonAnalyzer(fake).analyze(tmp_path,10,"key")
    assert hold["quality_gate"]["status"]=="hold"
    assert not calls[0].exists()
    result = PythonAnalyzer(fake,lambda raw:sample["phases"]).analyze(tmp_path,10,"key")
    assert result["source"]=="live" and result["score"] is None
    assert result["phases"]["landing"]["value"]==80
    assert result["phases"]["recovery"]["time_ms"]==400


@pytest.mark.parametrize("phase",PHASES)
def test_v2_bounds(phase):
    data=deepcopy(sample)
    data["phases"][phase]["value"]=101 if phase=="landing" else 181
    with pytest.raises(ValueError):
        validate(data,"demo")

def test_local_mode(tmp_path, monkeypatch):
    monkeypatch.setenv("AUTH_ENABLED","false")
    app = create_app(tmp_path/"db")
    with TestClient(app, base_url="http://127.0.0.1:8000", client=("127.0.0.1", 50123)) as c:
        spec=c.get("/openapi.json").json()
        assert "security" not in spec["paths"]["/api/v1/videos"]["post"]
        assert c.post("/api/v1/analyses",json={"video_id":"unknown"}).status_code==404
        assert c.post("/api/v1/videos",headers={"origin":"https://example.org"}).status_code==403
        assert c.post("/api/v1/videos",headers={"host":"untrusted"}).status_code==403
    with TestClient(create_app(tmp_path/"other.db"),base_url="http://127.0.0.1:8000",client=("192.168.0.5",1234)) as c:
        assert c.get("/api/v1/analyses/abc/status").status_code==403
