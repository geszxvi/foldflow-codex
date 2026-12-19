"""Additional NASA textures. Run after tools/pairs/orbit.py."""
import os
from pathlib import Path
from urllib.request import urlretrieve
from PIL import Image
root=Path(os.environ.get("ORBIT_DATA",Path(__file__).resolve().parents[1]/"data"))
root.mkdir(exist_ok=True,parents=True)
assets={"jup.png":"https://assets.science.nasa.gov/content/dam/science/missions/hubble/releases/2019/08/STScI-01EVSV9A3VN7VYXN5H6Z1GDG93.tif/jcr:content/renditions/Full%20Res.png"}
for code in ("19048","00407"):
    assets[code+".jpg"]=f"https://images-assets.nasa.gov/image/PIA{code}/PIA{code}~orig.jpg"
for file,url in assets.items():
    if not (root/file).exists():urlretrieve(url,root/file)
Image.MAX_IMAGE_PIXELS=240000000
for file,w,mode in [("land.jpg",12288,"RGB"),("cloud.tif",8192,"L")]:
    target=root/f"{file}.{w}.png"
    if not target.exists():
        Image.open(root/file).convert(mode).resize((w,w//2),Image.Resampling.LANCZOS).save(target,compress_level=1)
