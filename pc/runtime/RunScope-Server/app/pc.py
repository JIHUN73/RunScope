import hashlib
import os
from pathlib import Path
from uuid import uuid4

from fastapi import APIRouter, HTTPException, Request, UploadFile
from pydantic import BaseModel, Field

from .quality import inspect_video
from .platform_paths import team_home

router = APIRouter(prefix="/api/v1/pc-videos")
config = team_home() / "video-folder.txt"


def saved_folder():
    try:
        path = Path(config.read_text(encoding="utf-8-sig").strip())
        if path.is_absolute() and path.is_dir():
            with os.scandir(path):
                return path
    except (OSError, UnicodeError, ValueError):
        pass
    return None


def folder():
    return saved_folder() or Path.home() / "Videos" / "RunScope"


def pick_folder():
    import tkinter as tk
    from tkinter.filedialog import askdirectory
    root = tk.Tk()
    try:
        root.withdraw()
        root.attributes("-topmost", True)
        return askdirectory(parent=root, title="RunScope · 분석할 영상 폴더 선택", mustexist=True)
    finally:
        root.destroy()


def configure_folder(force=False):
    current = saved_folder()
    if current and not force:
        return current
    choice = pick_folder()
    if not choice:
        return None
    path = Path(choice)
    if not path.is_absolute() or not path.is_dir():
        raise ValueError("영상 폴더를 확인해 주세요.")
    with os.scandir(path):
        pass
    config.parent.mkdir(parents=True, exist_ok=True)
    temp = config.with_name(uuid4().hex + ".tmp")
    try:
        temp.write_text(str(path), encoding="utf8")
        temp.replace(config)
    finally:
        temp.unlink(missing_ok=True)
    return path


def files():
    root = folder()
    if root.is_dir():
        for path in root.iterdir():
            if path.suffix.lower() not in (".mp4",".mov") or path.is_symlink() or not path.is_file():
                continue
            st = path.stat()
            if getattr(st, "st_file_attributes", 0) & 0x400:
                continue
            key = hashlib.sha256(f"{path}|{st.st_size}|{st.st_mtime_ns}".encode()).hexdigest()
            yield key, path, st.st_size


@router.get("")
def listing(request: Request):
    limit = request.app.state.limit * 1024**2
    return {"videos": sorted([dict(id=k,name=p.name,size=n) for k,p,n in files()
                              if 0<n<=limit], key=lambda r:r["name"])}


class Selection(BaseModel):
    speed_kmh: float = Field(gt=0,le=40)


@router.get("/{item}")
def metadata(item: str, request: Request):
    for key,path,size in files():
        if key == item:
            with path.open("rb") as src:
                info = inspect_video(UploadFile(file=src,size=size),request.app.state.limit)
            _,w,h,fps,duration,count = info
            if not duration:
                raise HTTPException(422,"Missing duration")
            return dict(name=path.name,size=size,width=w,height=h,fps=fps,duration=round(duration*1000))
    raise HTTPException(404,"Refresh the PC video list")


@router.post("/{item}", status_code=201)
def select(item: str, body: Selection, request: Request):
    for key,path,size in files():
        if key != item:
            continue
        with path.open("rb") as src:
            video = UploadFile(file=src,size=size,filename=path.name)
            info = inspect_video(video,request.app.state.limit)
            job = uuid4().hex
            request.app.state.worker.save(job,body.speed_kmh,info,video)
            return {"video_id":job}
    raise HTTPException(404,"Refresh the PC video list")


if __name__ == "__main__":
    configure_folder(force=True)
