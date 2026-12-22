#!/usr/bin/env python3
"""Build a Fold Flow v2 collection manifest from a local media commit. Never publishes."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import subprocess


def require(ok, label):
    if not ok:
        raise ValueError(f"Invalid collection field or file: {label}")


def unique(pairs):
    out = {}
    for key, value in pairs:
        require(key not in out, key)
        out[key] = value
    return out


def read_blob(repo, commit, name, limit):
    cmd = ["git", "-C", str(repo), "cat-file", "blob", f"{commit}:collection/{name}"]
    with subprocess.Popen(cmd, stdout=subprocess.PIPE) as proc:
        digest, size = hashlib.sha256(), 0
        while chunk := proc.stdout.read(1024 * 1024):
            size += len(chunk)
            if size > limit:
                proc.kill()
                raise ValueError(f"Asset exceeds size limit: {name}")
            digest.update(chunk)
        require(proc.wait() == 0 and size > 0, name)
    return {"bytes": size, "sha256": digest.hexdigest()}


def build(source, commit, inspect):
    require(re.fullmatch(r"[a-f0-9]{40}", commit), "media_commit")
    version = source["version"]
    require(type(version) is int and 30 <= version <= 2147483647, "version")
    live, items = source.get("live", []), source["items"]
    require(isinstance(live, list) and isinstance(items, list) and 0 < len(live + items) <= 512, "items")
    files = {}
    seen = {key: set() for key in ("id", "work", "revision")}
    for is_live, rows in [(True, live), (False, items)]:
        for row in rows:
            for field, values in seen.items():
                key = row[field]
                require(re.fullmatch(r"[a-zA-Z0-9_][a-zA-Z0-9_-]{0,95}", key) and key not in values, field)
                values.add(key)
            for key in ("name", "name_en"):
                value = row[key]
                require(isinstance(value, str) and value.strip() and len(value.encode("utf-16-le")) <= 360
                        and not re.search(r"[\x00-\x1f\x7f-\x9f]", value), key)
            require(row["cover"] != row["inner"], "cover/inner")
            roles = ["cover", "inner", "thumb"]
            if is_live:
                require(row["kind"] == "live" and row["scene"] in ("rift", "rift2", "rift3", "mercury"), "scene")
                require(not any(k.startswith("phone") for k in row), "live.phone")
            else:
                require(row.get("kind", "video") == "video" and "scene" not in row, "kind")
                roles.extend(["phone", "phone_thumb"])
            require(("cover_preview" in row) == ("inner_preview" in row), "previews")
            roles.extend(k for k in ("preview", "phone_preview", "cover_preview", "inner_preview") if k in row)
            for role in roles:
                name = row[role]
                image = "thumb" in role or (is_live and role in ("cover", "inner"))
                suffix = ".jpg" if image else ".mp4"
                require(re.fullmatch(r"[a-zA-Z0-9_][a-zA-Z0-9_-]{0,159}" + re.escape(suffix), name), role)
                limit = (8 if image else 256) * 1024 * 1024
                if name not in files:
                    record = inspect(name, limit)
                    require(0 < record["bytes"] <= limit and re.fullmatch(r"[0-9a-f]{64}", record["sha256"]), name)
                    files[name] = record
                if role in ("cover", "inner", "phone"):
                    row[role + "_bytes"] = files[name]["bytes"]
    result = {"version": version, "items": items}
    if live:
        result["live"] = live
    result.update(schema=2, media_commit=commit, files=dict(sorted(files.items())))
    data = (json.dumps(result, indent=2, ensure_ascii=False, allow_nan=False) + "\n").encode("utf-8")
    require(len(data) <= 1024 * 1024, "manifest size")
    return data


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--repo", type=Path, required=True, help="Local foldflow-codex-updates repository")
    parser.add_argument("--media-commit", required=True, help="Full 40-character commit SHA")
    parser.add_argument("--source", type=Path, required=True, help="Candidate collection.json")
    parser.add_argument("--output", type=Path, required=True, help="New local file, must not exist")
    args = parser.parse_args()
    source = json.loads(args.source.read_bytes(), object_pairs_hook=unique)
    data = build(source, args.media_commit,
                 lambda name, limit: read_blob(args.repo, args.media_commit, name, limit))
    with args.output.open("xb") as target:
        target.write(data)
    print(f"Version {source['version']}, {len(data)} bytes. Nothing published.")


if __name__ == "__main__":
    main()
