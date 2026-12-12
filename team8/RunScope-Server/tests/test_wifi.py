import uuid
from wifi import Device


def test_pair_once(tmp_path, monkeypatch):
    path = tmp_path / "approved"
    device = Device(path)
    key = str(uuid.uuid4())
    assert not device.authorize(key,"127.0.0.1",False)
    assert not device.authorize("bad","127.0.0.1",True)
    monkeypatch.setattr("builtins.input", lambda _: "Y")
    # Exercise approval directly without a live console.
    import hashlib
    device.ask(hashlib.sha256(key.encode()).hexdigest(),"127.0.0.1")
    assert key not in path.read_text()
    assert Device(path).authorize(key,"127.0.0.1",True)
    assert not Device(path).authorize(str(uuid.uuid4()),"127.0.0.1",True)
