"""Read-only inventory. Never launch applications, load plugins or modify preferences."""
import argparse
import json
import os
from pathlib import Path
import shutil
import sys

# Each override points directly to an executable, except the add-on and library.
TOOLS = {
    "BLENDER": ("blender", "Blender Foundation/Blender */blender.exe", "Blender*.app/Contents/MacOS/Blender"),
    "UNREAL": ("UnrealEditor", "Epic Games/UE_5*/Engine/Binaries/Win64/UnrealEditor.exe",
               "UE_5*/Engine/Binaries/Mac/UnrealEditor.app/Contents/MacOS/UnrealEditor"),
    "RESOLVE": ("resolve", "Blackmagic Design/DaVinci Resolve/Resolve.exe",
                "DaVinci Resolve/DaVinci Resolve.app/Contents/MacOS/Resolve"),
    "HOUDINI": ("houdini", "Side Effects Software/Houdini */bin/houdini*.exe",
                "Houdini/Houdini */Houdini*.app/Contents/MacOS/houdini*"),
    "FFMPEG": ("ffmpeg", "Lian-Li/L-Connect 3/x64/ffmpeg.exe"),
}


def candidates(roots):
    if sys.platform == "win32":
        roots += [Path(os.environ.get("ProgramFiles", "C:/Program Files"))]
        user = Path(os.environ.get("APPDATA", Path.home() / "AppData/Roaming")) / "Blender Foundation/Blender"
    else:
        roots += [Path("/Applications"), Path("/Users/Shared/Epic Games")]
        user = Path.home() / ("Library/Application Support/Blender" if sys.platform == "darwin" else ".config/blender")
    for key, (command, *patterns) in TOOLS.items():
        path = shutil.which(command)
        if path:
            yield key, Path(path)
        for root in roots:
            for pattern in patterns:
                for p in root.glob(pattern):
                    if key != "HOUDINI" or p.stem.lower() in ("houdini", "houdinifx", "houdinicore"):
                        yield key, p
    if sys.platform == "win32":
        manifest = Path(os.environ.get("ProgramData", "C:/ProgramData")) / "Epic/UnrealEngineLauncher/LauncherInstalled.dat"
        try:
            for item in json.loads(manifest.read_text(encoding="utf-8-sig"))["InstallationList"]:
                if item["AppName"].startswith("UE_5"):
                    yield "UNREAL", Path(item["InstallLocation"]) / "Engine/Binaries/Win64/UnrealEditor.exe"
        except (OSError, KeyError, TypeError, ValueError):
            pass
    for pattern in ("*/scripts/addons/blenderkit*/__init__.py",
                    "*/extensions/*/blenderkit*/__init__.py"):
        for p in user.glob(pattern):
            yield "BLENDERKIT", p
    yield "LIBRARY", Path("work/studio/assets/studio.blend")


def inventory(roots):
    found = {key: set() for key in (*TOOLS, "BLENDERKIT", "LIBRARY")}
    for key, path in candidates(list(roots)):
        if path.is_file():
            found[key].add(str(path.resolve()))
    report = {}
    for key, paths in found.items():
        override = os.getenv("FF_" + key) or (os.getenv("FFMPEG") if key == "FFMPEG" else None)
        if override:
            p = Path(override).expanduser()
            if key == "BLENDERKIT" and p.is_dir():
                p /= "__init__.py"
            if not p.is_file():
                report[key] = {"status": "invalid_override", "path": str(p)}
                continue
            paths = {str(p.resolve())}
        report[key] = {"status": "found_unverified" if paths else "not_found", "paths": sorted(paths)}
    return report


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", type=Path, action="append", default=[],
                        help="additional install base, e.g. D:/Program Files")
    print(json.dumps(inventory(parser.parse_args().root), ensure_ascii=False, indent=2))
