from fastapi.testclient import TestClient
from app.main import create_app
from app import pc, gallery
from test_demo import video


def test_direct(tmp_path, monkeypatch, video):
    monkeypatch.setattr(pc,"folder",lambda:tmp_path)
    file=tmp_path/"sample.mp4"
    file.write_bytes(video)
    url="/api/v1/pc-videos"
    assert url not in create_app().openapi()["paths"]
    with TestClient(create_app(tmp_path/"db",emulator=True),base_url="https://10.0.2.2:8445",client=("127.0.0.1",33)) as c:
        row=next(r for r in c.get(url).json()["videos"] if r["name"]=="sample.mp4")
        endpoint=url+"/"+row["id"]
        assert c.get(endpoint).json()["width"]==64
        key=c.post(endpoint,json={"speed_kmh":10}).json()["video_id"]
        assert c.delete("/api/v1/analyses/"+key).status_code==204
        assert file.read_bytes()==video
        file.rename(tmp_path/"other.mp4")
        assert c.get(endpoint).status_code==404


def test_pending(monkeypatch):
    commands=[]
    def run(*args):
        cmd=args[-1]
        commands.append(cmd)
        if cmd.startswith("content query"):
            return "Row: 0 _id=1, _data=/storage/emulated/0/Download/test video.mp4, owner_package_name=com.android.shell, is_pending=1"
        return "100:100"
    monkeypatch.setattr(gallery,"run",run)
    old=gallery.scan("emulator-5554",{})
    assert len(commands)==2
    gallery.scan("emulator-5554",{k:v-10 for k,v in old.items()})
    assert any("is_pending:i:0" in cmd for cmd in commands)



def test_startup_folder(tmp_path, monkeypatch):
    cfg = tmp_path / "profile" / "video-folder.txt"
    monkeypatch.setattr(pc, "config", cfg)
    first = tmp_path / "영상 폴더"
    first.mkdir()
    second = tmp_path / "moved"
    choices = iter([str(first), "", str(second)])
    monkeypatch.setattr(pc, "pick_folder", lambda: next(choices))
    assert pc.configure_folder() == first
    assert pc.configure_folder() == first
    first.rename(second)
    assert pc.configure_folder() is None
    assert cfg.read_text(encoding="utf8") == str(first)
    assert pc.configure_folder() == second
    assert pc.saved_folder() == second


def test_invalid_config(tmp_path, monkeypatch):
    cfg = tmp_path / "video-folder.txt"
    monkeypatch.setattr(pc, "config", cfg)
    monkeypatch.setattr(pc, "pick_folder", lambda: "")
    for data in (b"", b".", b"\xff"):
        cfg.write_bytes(data)
        assert pc.configure_folder() is None
        assert cfg.read_bytes() == data
