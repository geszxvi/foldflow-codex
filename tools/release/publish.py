"""Publish one signed beta APK from the private main branch. Python 3.11+."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess as sp
import sys
import time
import urllib.request
import zipfile

CHANNEL = "geszxvi/foldflow-codex-updates"
RAW = "https://raw.githubusercontent.com/" + CHANNEL + "/main/"
CERT = "e4260193164a1f62253c0cd1be700fb80c17c57688d23a27b6ee324fcbb1f5bd"
TOOLS = Path(os.environ["ANDROID_HOME"]) / "build-tools/35.0.0"
ROOT = Path(os.environ["RUNNER_TEMP"])
CHECKOUT = ROOT / "updates"
RELEASE = json.loads(Path("release.json").read_text())
CODE = RELEASE["versionCode"]
VERSION = RELEASE["versionName"]
if type(CODE) is not int or not re.fullmatch(r"[0-9]+(?:\.[0-9]+){2}", VERSION) or not RELEASE["notes"].strip():
    raise ValueError("Invalid release metadata")
NAME = f"FoldFlow-2-{VERSION}.apk"
APK = ROOT / NAME


def check(ok, message):
    if not ok:
        raise RuntimeError(message)


def sha(path):
    with open(path, "rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()


def git(*args):
    return sp.check_output(["git", "-C", CHECKOUT, *args], text=True).strip()


def verify(apk, signed):
    with zipfile.ZipFile(apk) as z:
        check(z.testzip() is None and len(z.namelist()) == len(set(z.namelist())), "Invalid ZIP")
        prefix = "assets/foldflow_beta/"
        required = {prefix + item + "_" + suffix for item in ("alloy_3","aurora_3","origami_3","resonance_1")
                    for suffix in ("cover.mp4","inner.mp4","phone.mp4","thumb.jpg","phone.jpg")}
        check({p for p in z.namelist() if p.startswith(prefix) and not p.endswith("/")} == required,
              "Embedded collection mismatch")
        check(all(z.getinfo(p).file_size > 0 for p in required), "Empty embedded media")
        for name, digest in {
            'magnetism_v1':'1faae3fb15938dd0be6b717cb00360bcd845c03ddb7582092beb272f521114e5',
            'resonance_v2':'2abaa0932302f32d8e969225cffdfc0c6ef6b21dff510cc324d033c4ea9da1ae'
        }.items():
            clip = z.getinfo("assets/launch/" + name + "_inner.mp4")
            check(clip.compress_type == zipfile.ZIP_STORED and hashlib.sha256(z.read(clip)).hexdigest() == digest,
                  "Wrong or compressed launch clip")
        check(any((RAW.encode() in z.read(p)) for p in z.namelist() if re.fullmatch(r"classes\d*\.dex",p)),
              "Missing public channel URL")
    badging = sp.check_output([TOOLS/"aapt","dump","badging",apk],text=True)
    check(f"name='com.foldflow.app.beta' versionCode='{CODE}' versionName='{VERSION}'" in badging
          and "application-label:'Fold Flow 2'" in badging, "Wrong application or version")
    if signed:
        certs = sp.check_output([TOOLS/"apksigner","verify","--verbose","--print-certs",apk], text=True)
        check(re.findall(r"^Signer #\d+ certificate SHA-256 digest: (\w+)$",certs,re.M) == [CERT],
              "Wrong signing certificate")
        print("Verified", NAME, CODE, CERT, sha(apk))


def live(path, expected):
    # Read as an anonymous client, including the canonical APK URL.
    for attempt in range(24):
        try:
            url = RAW + path
            if path == "beta-app.json":
                url += "?t=" + str(int(time.time()))
            with urllib.request.urlopen(url,timeout=60) as f:
                if hashlib.file_digest(f, "sha256").hexdigest() == expected:
                    print("Verified public bytes:", path)
                    return
        except OSError:
            pass
        time.sleep(8)
    raise RuntimeError("Public bytes do not match " + path)


def push(paths, message):
    git("add", "--", *paths)
    git("-c","user.name=Fold Flow 2", "-c","user.email=41898282+github-actions[bot]@users.noreply.github.com",
        "commit","-m",message,"--",*paths)
    git("push","origin","HEAD:refs/heads/main")
    print("Published", git("rev-parse","HEAD"), flush=True)


def await_public_ci():
    commit = git("rev-parse","HEAD")
    url = f"https://api.github.com/repos/{CHANNEL}/actions/workflows/publish-beta.yml/runs?head_sha={commit}&event=push"
    for _ in range(24):
        try:
            with urllib.request.urlopen(url,timeout=20) as r:
                runs = json.load(r)["workflow_runs"]
        except OSError:
            runs = []
        if runs and runs[0]["status"] == "completed":
            print(runs[0]["html_url"])
            check(runs[0]["conclusion"] == "success", "Public validation failed")
            return
        time.sleep(10)
    raise RuntimeError("Public CI status unavailable")


def publish():
    verify(APK, True)
    manifest = CHECKOUT / "beta-app.json"
    old = json.loads(manifest.read_text())
    target = CHECKOUT / NAME
    if old["versionCode"] >= CODE:
        check(old["versionCode"] == CODE and old["versionName"] == VERSION and old["apk"] == RAW + NAME
              and sha(target) == old["sha256"], "Stale or conflicting release")
        verify(target, True)
        live(NAME, old["sha256"])
        live("beta-app.json",sha(manifest))
        return
    uploaded = not target.exists()
    if not uploaded:
        # A previous attempt may have uploaded the APK and stopped before the feed.
        check(sha(target) == sha(APK), "Existing URL has different bytes. Do not overwrite.")
    else:
        with target.open("xb") as f:
            f.write(APK.read_bytes())
        push([NAME], "Publish signed " + NAME)
    digest = sha(APK)
    live(NAME, digest)
    if uploaded:
        await_public_ci()
    check(git("ls-remote","origin","refs/heads/main").split()[0] == git("rev-parse","HEAD"),
          "Public main changed, retry publication")
    data = {"versionCode":CODE, "versionName":VERSION, "apk":RAW+NAME, "notes":RELEASE["notes"],"sha256":digest}
    manifest.write_text(json.dumps(data,ensure_ascii=False,indent=2)+"\n")
    readme = CHECKOUT/"README.md"
    updated = re.sub(r"\[Скачать Fold Flow 2 [^\]]+\]\(https://raw\.githubusercontent\.com/geszxvi/foldflow-codex-updates/main/FoldFlow-2-[0-9.]+\.apk\)",
                     f"[Скачать Fold Flow 2 {VERSION}]({RAW}{NAME})",readme.read_text())
    readme.write_text(updated)
    push(["beta-app.json","README.md"], "Enable Fold Flow 2 " + VERSION)
    live("beta-app.json",sha(manifest))
    live(NAME,digest)
    await_public_ci()


if __name__ == "__main__":
    if sys.argv[1] == "publish":
        publish()
    elif sys.argv[1] == "check":
        verify(ROOT/"unsigned.apk", False)
        with open(os.environ["GITHUB_OUTPUT"], "a") as out:
            print("apk=" + str(APK),file=out)
    else:
        raise ValueError("Unknown command")
