import json
from .guard import documented_key
from uuid import uuid4

from fastapi import APIRouter, Depends, UploadFile, HTTPException, Form, Request
from pydantic import BaseModel

from .database import query
from .quality import inspect_video

router = APIRouter()
private = APIRouter(dependencies=[Depends(documented_key)])
base = "/api/v1/analyses"


class Start(BaseModel):
    video_id: str


@router.get("/health")
def health(request: Request):
    query(request.app.state.db, "SELECT 1")
    return {"mode": request.app.state.mode, "database": "ok"}


@private.get("/api/v1/wifi-ready")
def wifi_ready():
    return {"service": "RunScope"}


@private.post("/api/v1/videos", status_code=201)
def upload(request: Request, video: UploadFile, speed_kmh: float = Form(gt=0, le=40)):
    info = inspect_video(video, request.app.state.limit)
    key = uuid4().hex
    try:
        request.app.state.worker.save(key, speed_kmh, info, video)
    except OSError:
        raise HTTPException(507, "Cannot store video") from None
    return {"video_id": key}


def get(db, key):
    row = query(db, "SELECT result FROM jobs WHERE id=?", (key,))
    if not row:
        raise HTTPException(404, "Unknown ID")
    return row[0]


@private.post(base)
def start(request: Request, body: Start):
    return request.app.state.worker.enqueue(body.video_id)


@private.post(base+"/{job_id}/cancel")
def cancel(request: Request, job_id: str):
    worker = request.app.state.worker
    worker.clear(job_id)
    return worker.status(job_id)


@private.get(base+"/{job_id}/status")
def status(request: Request, job_id: str):
    return request.app.state.worker.status(job_id)


@private.get(base+"/{job_id}/result")
def result(request: Request, job_id: str, include_strides: bool = False):
    data = get(request.app.state.db, job_id)
    if not data:
        raise HTTPException(409, "Start analysis first")
    result = json.loads(data)
    if not include_strides:
        result.pop("stride_book", None)
        result.pop("stride_images", None)
    return result


@private.delete(base+"/{job_id}", status_code=204)
def delete(request: Request, job_id: str):
    request.app.state.worker.clear(job_id, delete=True)


router.include_router(private)
