"""Create three H.264 clips from the master and the eased cover frames."""
import os
from pathlib import Path
import re
import struct
import subprocess as sp
import sys

FF = os.environ.get("FFMPEG", "ffmpeg")
LENGTHS = {"cover": 120, "inner": 210, "phone": 330}
SIZES = {"cover": (1080, 2520), "inner": (2256, 2504), "phone": (1080, 2520)}


def sequence(role):
    for i in range(1, LENGTHS[role]+1):
        if role == "cover" and 90 <= i < 113:
            yield f"c{i:03}.png"
        else:
            t = min(113, i) if role == "cover" else min(321, i + (112 if role == "inner" else 0))
            yield f"m{t:03}.png"


def preflight(folder):
    sizes = set()
    for name in set().union(*(sequence(k) for k in LENGTHS)):
        with (folder / name).open("rb") as f:
            data = f.read(26)
        if data[:8] != b"\x89PNG\r\n\x1a\n" or data[24:26] != bytes([16, 2]):
            raise ValueError(f"{name}: expected RGB16 PNG")
        sizes.add(struct.unpack(">II", data[16:24]))
    if len(sizes) != 1:
        raise ValueError(f"Inconsistent frames: {sizes}")
    w, h = sizes.pop()
    if w < 2256 or w * 2520 != h * 2256:
        raise ValueError(f"Wrong master size: {w}x{h}")


def encode(folder, target, role):
    w, h = SIZES[role]
    vf = ("scale=2256:2520:flags=lanczos+accurate_rnd+full_chroma_int:out_color_matrix=bt709,"
          f"format=yuv420p,crop={w}:{h},setsar=1")
    cmd = [FF, "-v", "error", "-n", "-xerror", "-threads", "4", "-f", "image2pipe",
           "-framerate", "60", "-vcodec", "png", "-i", "-", "-filter_threads", "4",
           "-vf", vf, "-an", "-c:v", "libx264", "-threads", "6", "-preset", "fast",
           "-crf", "17", "-maxrate", "32M", "-bufsize", "40M", "-colorspace", "bt709",
           "-color_primaries", "bt709", "-color_trc", "bt709", "-movflags", "+faststart", str(target)]
    with sp.Popen(cmd, stdin=sp.PIPE) as p:
        with p.stdin:
            for name in sequence(role):
                p.stdin.write((folder / name).read_bytes())
        if p.wait():
            raise sp.CalledProcessError(p.returncode, cmd)


def run(folder, dest, name):
    if not re.fullmatch("[a-z0-9_]+", name):
        raise ValueError("Invalid asset ID")
    preflight(folder)
    dest.mkdir(exist_ok=True, parents=True)
    for role in LENGTHS:
        target = dest / f"{name}_{role}.mp4"
        tmp = target.with_suffix(".partial.mp4")
        if target.exists() or tmp.exists():
            raise FileExistsError(target)
        encode(folder, tmp, role)
        tmp.rename(target)
        print(target, target.stat().st_size, flush=True)


if __name__ == "__main__":
    run(Path(sys.argv[1]), Path(sys.argv[2]), sys.argv[3])
