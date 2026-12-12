import av
from fastapi import HTTPException


def inspect_video(video, limit):
    if video.size is None or video.size > limit * 1024**2:
        raise HTTPException(413, f"Maximum {limit} MiB")
    try:
        with av.open(video.file, mode="r", format="mov",
                     options={"protocol_whitelist":"file", "enable_drefs":"0"}) as media:
            if not media.streams.video:
                raise ValueError()
            stream = media.streams.video[0]
            first = next(media.decode(video=0))
            duration = media.duration / av.time_base if media.duration else None
            fps = float(stream.average_rate) if stream.average_rate else None
            if duration and duration >= 1:
                for fraction in (0.5, 0.9):
                    media.seek(int(media.duration * fraction), backward=True)
                    target = duration * fraction + (media.start_time or 0) / av.time_base
                    for frame in media.decode(video=0):
                        if frame.time is not None and frame.time >= target - 0.1:
                            break
                    else:
                        raise ValueError()
            return (video.size, first.width, first.height, fps, duration, stream.frames or None)
    except (ValueError, av.FFmpegError, StopIteration, OSError, OverflowError):
        raise HTTPException(422, "Expected a readable MP4 or MOV") from None
