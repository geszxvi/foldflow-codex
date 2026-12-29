"""Measure encoded deliverables without relying on a catalog ID allowlist."""
from pathlib import Path
import re
import subprocess as sp
import sys
import numpy as np
import os
FF = os.environ.get("FFMPEG","ffmpeg")
LENGTHS = dict(cover=180,inner=300,phone=480)
SIZES = dict(cover=(1080,2520),inner=(2256,2504),phone=(1080,2520))


def decode(path, vf):
    return sp.run([FF, "-hide_banner", "-nostats", "-xerror", "-threads", "4", "-i", path,
                   "-filter_threads", "3", "-vf", vf, "-fps_mode", "passthrough",
                   "-pix_fmt", "rgb24", "-f", "rawvideo", "-"], capture_output=True, check=True)


def require(ok, msg):
    if not ok:
        raise ValueError(msg)


def measure(path, role):
    p = decode(path, "scale=180:336:flags=area")
    log = p.stderr.decode(errors="replace").split("Output #")[0]
    line = next((s for s in log.splitlines() if "Video: h264" in s), "")
    w, h = SIZES[role]
    require(all(v in line for v in (f"{w}x{h}", "yuv420p", "bt709")) and
            re.search(r"\b60 fps\b", line) and "Audio:" not in log, f"{path}: stream {line}")
    video = np.frombuffer(p.stdout, np.uint8).reshape(-1, 336, 180, 3)
    require(len(video) == LENGTHS[role], f"{role}: {len(video)} frames")
    d = np.abs(np.diff(video.astype(np.int16), axis=0)).mean(axis=(1, 2, 3))
    print(role, len(video), "frames, peak %.3f, end %.3f" % (d.max(), d[-12:].mean()))
    require(d.max() > .25, f"{role}: insufficient motion")
    require(d[-12:].mean() < max(.2, d.max() * .08) and
            np.abs(video[-4].astype(float) - video[-1]).mean() < .35, f"{role}: abrupt end")
    if role == "inner":
        start = np.abs(video[6].astype(float) - video[0]).mean()
        print("inner first 100 ms MAE %.3f" % start)
        require(start > .35, "inner: delayed opening")
    if role == "phone":
        windows = np.convolve(d, np.ones(8)/8, "valid")[40:-50]
        print("phone minimum 8-frame motion %.3f" % windows.min())
        require(windows.min() > .10, f"phone: pause around frame {windows.argmin()+41}")
        require(d[-24:-12].mean() < d[-36:-24].mean(), "phone: missing deceleration")


def check(folder, name):
    paths = {k: folder / f"{name}_{k}.mp4" for k in LENGTHS}
    for role, path in paths.items():
        measure(path, role)
    def pose(role, frame, x, y):
        p = decode(paths[role], f"trim=start_frame={frame}:end_frame={frame+1},crop=1080:2504:{x}:{y}")
        require(len(p.stdout) == 1080*2504*3, f"{role}: missing junction")
        return np.frombuffer(p.stdout, np.uint8).astype(np.int16)
    a = pose("cover", 179, 0, 8)
    b = pose("inner", 0, 588, 0)
    seam = np.abs(a-b).mean()
    print("junction MAE %.3f" % seam)
    require(seam < 5, "cover and inner do not align")


if __name__ == "__main__":
    check(Path(sys.argv[1]), sys.argv[2])
