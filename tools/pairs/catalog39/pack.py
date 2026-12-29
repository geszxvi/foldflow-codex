"""Rebuild one work's thumbnails and teasers locally after render.sh."""
import json
from pathlib import Path
import subprocess as sp
import sys

here = Path(__file__).resolve().parent
folder = Path.cwd()
item = json.loads((folder / "item.json").read_text(encoding="utf-8"))
assets = folder / "collection"
for key in ("cover", "inner", "phone"):
    if not (assets / item[key]).is_file():
        raise FileNotFoundError(item[key])

def still(inputs, filters, target):
    cmd = ["ffmpeg", "-v", "error", "-y"]
    for role in inputs:
        cmd.extend(["-sseof", "-0.05", "-i", item[role]])
    sp.run(cmd + filters + ["-frames:v", "1", "-q:v", "2", "-pix_fmt", "yuvj444p", item[target]],
           cwd=assets, check=True)

still(("cover", "inner"), ["-filter_complex",
      "[0]scale=300:700:flags=lanczos,pad=318:700:0:0:black[c];"
      "[1]scale=630:700:flags=lanczos[i];[c][i]hstack=inputs=2,setsar=1"], "thumb")
still(("phone",), ["-vf", "scale=540:1260:flags=lanczos"], "phone_thumb")
(folder / "input.json").write_text(json.dumps({"version": 38, "items": [item]}), encoding="utf-8")
sp.run([sys.executable, here.parent / "teasers.py", "", assets], check=True)
