"""Fetch the two pinned Poly Haven assets to a local directory. No API key."""
import hashlib
from pathlib import Path
import sys
import urllib.request

URL = "https://dl.polyhaven.org/file/ph-assets/"
FILES = {
    "HDRIs/hdr/2k/studio_small_09_2k.hdr": "36724313c0fc66dab126ff90f081b85a0b1ef47be65eda1417bd20b033f0573f",
    "Textures/jpg/4k/metal_plate/metal_plate_diff_4k.jpg": "400ca39b8a01084ad23b2a0754e7efe84cad24bf415f25f318f450298e54bd4b",
    "Textures/jpg/4k/metal_plate/metal_plate_metal_4k.jpg": "7ccd60080e0cf6983824bc4c2205209c2cbd3a84958527770e8a76014b458646",
    "Textures/jpg/4k/metal_plate/metal_plate_rough_4k.jpg": "20a839c3f98e0ef8181a5914d99db689c13a7744f5f9cb615eaa873ac41a382c",
    "Textures/jpg/4k/metal_plate/metal_plate_nor_gl_4k.jpg": "d36d2ec0f3b1980286758adea50ca7205f712209bbb1baa8c25bada35398b502",
}


def fetch(folder):
    folder.mkdir(exist_ok=True, parents=True)
    for path, digest in FILES.items():
        dest = folder / Path(path).name
        if dest.exists():
            data = dest.read_bytes()
        else:
            req = urllib.request.Request(URL + path, headers={"User-Agent": "FoldFlowStudio/1.0"})
            with urllib.request.urlopen(req, timeout=60) as response:
                data = response.read(32 * 1024 * 1024)
        if hashlib.sha256(data).hexdigest() != digest:
            raise ValueError(f"Checksum mismatch: {dest}")
        if not dest.exists():
            with dest.open("xb") as f:
                f.write(data)
        print("OK", dest.name)


if __name__ == "__main__":
    fetch(Path(sys.argv[1]))
