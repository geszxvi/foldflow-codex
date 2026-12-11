#!/usr/bin/env bash
# Run in an authenticated GitHub Codespace or on a machine with git, gh and python3.
# No PAT is stored in either repository. Original repositories are READ ONLY.
set -euo pipefail

src=geszxvi/foldflow
old_updates=geszxvi/foldflow-updates
dst=geszxvi/foldflow-codex
updates=geszxvi/foldflow-codex-updates
snapshot=b11f957676dd1638f0d493227fed22a3c93063e6

if ! gh api "repos/$src" >/dev/null 2>&1 || ! gh api "repos/$dst" --jq '.permissions.push' | grep -qx true || ! gh api "repos/$updates" --jq '.permissions.push' | grep -qx true; then
  unset GH_TOKEN GITHUB_TOKEN
  gh auth login --hostname github.com --web --git-protocol https --scopes repo
fi
gh auth setup-git --hostname github.com
for repo in "$dst" "$updates"; do
  test "$(gh api "repos/$repo" --jq '.permissions.push')" = true
done
test "$(gh api "repos/$dst" --jq '.private')" = true
test "$(gh api "repos/$updates" --jq '.private')" = false
gh api "repos/$src" >/dev/null

work=$(mktemp -d)
echo "Working directory: $work"
git init -q "$work/source"
git -C "$work/source" remote add origin "https://github.com/$src.git"
git -C "$work/source" fetch --depth=1 origin "$snapshot"
test "$(git -C "$work/source" rev-parse FETCH_HEAD)" = "$snapshot"
git clone --depth=1 --branch main "https://github.com/$dst.git" "$work/new"
cd "$work/new"
test ! -e app/build.gradle.kts || { echo "Already migrated; stopping to avoid overwrite"; exit 1; }
git -C "$work/source" archive "$snapshot" | tar -xf - -C "$work/new"
rm -rf .gradle

python3 - <<'PY'
from pathlib import Path
p = Path("app/build.gradle.kts")
s = p.read_text()
assert "versionCode = 153" in s and 'versionName = "12.8-beta.3"' in s
p.write_text(s.replace("versionCode = 153", "versionCode = 154").replace('versionName = "12.8-beta.3"', 'versionName = "12.8.4"'))
for p in Path("app/src/main").rglob("*"):
    if p.suffix not in (".xml", ".java", ".kt"):
        continue
    s = p.read_text()
    t = s.replace("Fold Flow Beta", "Fold Flow 2").replace('"Fold Flow"', '"Fold Flow 2"')
    if p.name == "Updater.java":
        t = t.replace("geszxvi/foldflow-beta-updates", "geszxvi/foldflow-codex-updates").replace("geszxvi/foldflow-updates", "geszxvi/foldflow-codex-updates")
    if t != s:
        p.write_text(t)
p = Path(".github/workflows/build.yml")
s = p.read_text()
assert "codex/abstract-trio-beta" in s
s = s.replace("codex/abstract-trio-beta", "main").replace("Fold Flow Beta - procedural trio", "Fold Flow 2").replace("FoldFlow-Beta", "FoldFlow-2").replace("foldflow-beta-", "foldflow-2-").replace("Fold Flow Beta $version", "Fold Flow 2 $version")
s = s.replace('          "$AAPT" dump badging beta-output/FoldFlow-2.apk | head -n 1 | tee beta-output/package.txt', '          "$AAPT" dump badging beta-output/FoldFlow-2.apk > beta-output/badging.txt\n          head -n 1 beta-output/badging.txt > beta-output/package.txt\n          grep -q "application-label:\x27Fold Flow 2\x27" beta-output/badging.txt\n          "$(dirname "$AAPT")/apksigner" verify beta-output/FoldFlow-2.apk')
assert "apksigner" in s and "application-label:" in s
p.write_text(s)
Path("README.md").write_text("# Fold Flow 2\n\nIndependent private Android project. Package: com.foldflow.app.beta. Updates and collection: geszxvi/foldflow-codex-updates.\n")
PY

# Verify that every original tracked file is present. Binary source and signing
# material must match the source snapshot exactly; only text edits are allowed.
python3 - "$work/source" "$snapshot" <<'PY'
import os, pathlib, subprocess, sys
source, snapshot = sys.argv[1:]
data = subprocess.check_output(["git", "-C", source, "ls-tree", "-rz", snapshot])
for row in data.split(b"\0"):
    if not row:
        continue
    meta, name = row.split(b"\t", 1)
    mode, kind, sha = meta.decode().split()
    path = pathlib.Path(os.fsdecode(name))
    if str(path).startswith(".gradle/") or kind != "blob":
        continue
    assert path.is_file(), f"Missing source file: {path}"
    current = subprocess.check_output(["git", "hash-object", str(path)], text=True).strip()
    if current != sha:
        assert str(path) in ("app/build.gradle.kts", ".github/workflows/build.yml") or (str(path).startswith("app/src/main/") and path.suffix in (".xml", ".java", ".kt")), f"Unexpected changed file: {path}"
    if mode == "100755":
        assert os.access(path, os.X_OK), f"Lost executable mode: {path}"
print("Source snapshot verified")
PY

git config user.name "$(gh api user --jq .login)"
git config user.email "$(gh api user --jq '.id|tostring')+$(gh api user --jq .login)@users.noreply.github.com"
git add -A
git commit -m "Migrate verified independent Fold Flow 2 source"
commit=$(git rev-parse HEAD)
git push origin HEAD:main

echo "Preparing independent copies of original content (read-only source)"
git clone --depth=1 --filter=blob:none --sparse --branch main "https://github.com/$old_updates.git" "$work/content"
git -C "$work/content" sparse-checkout set catalog collection ai_ideas
git clone --depth=1 --branch main "https://github.com/$updates.git" "$work/publish"
for dir in catalog collection ai_ideas; do
  test -d "$work/content/$dir"
  cp -a "$work/content/$dir" "$work/publish/"
  diff -qr "$work/content/$dir" "$work/publish/$dir"
done

echo "Waiting for the Fold Flow 2 build"
run=""
for attempt in $(seq 1 60); do
  run=$(gh run list --repo "$dst" --workflow build.yml --commit "$commit" --json databaseId --jq '.[0].databaseId // empty' 2>/dev/null || true)
  test -z "$run" || break
  sleep 5
done
test -n "$run"
gh run watch "$run" --repo "$dst" --exit-status
gh run download "$run" --repo "$dst" --name FoldFlow-2 --dir "$work/artifact"
test -f "$work/artifact/FoldFlow-2.apk"
cd "$work/publish"

python3 - "$work/artifact" <<'PY'
import hashlib, json, pathlib, re, shutil, sys, zipfile
art = pathlib.Path(sys.argv[1])
apk = art / "FoldFlow-2.apk"
package = (art / "package.txt").read_text()
assert re.search(r"name='com\.foldflow\.app\.beta' versionCode='154' versionName='12\.8\.4'", package), package
with zipfile.ZipFile(apk) as z:
    assert z.testzip() is None
    cover = {n.removesuffix("_2_cover.mp4") for n in z.namelist() if n.startswith("assets/foldflow_beta/") and n.endswith("_2_cover.mp4")}
    inner = {n.removesuffix("_2_inner.mp4") for n in z.namelist() if n.startswith("assets/foldflow_beta/") and n.endswith("_2_inner.mp4")}
    assert len(cover) == 3 and cover == inner, "Missing animation pairs"
for d in ("catalog", "collection", "ai_ideas"):
    for p in pathlib.Path(d).rglob("*.json"):
        s = p.read_text()
        t = s.replace("geszxvi/foldflow-updates", "geszxvi/foldflow-codex-updates").replace("geszxvi/w27-unfold-updates", "geszxvi/foldflow-codex-updates")
        if t != s:
            json.loads(t)
            p.write_text(t)
filename = "FoldFlow-2-12.8.4.apk"
shutil.copyfile(apk, filename)
manifest = {"versionCode": 154, "versionName": "12.8.4", "apk": "https://raw.githubusercontent.com/geszxvi/foldflow-codex-updates/main/" + filename, "notes": "Fold Flow 2: независимый канал обновлений и три переработанные пары анимированных обоев.", "sha256": hashlib.sha256(apk.read_bytes()).hexdigest()}
pathlib.Path("beta-app.json").write_text(json.dumps(manifest, ensure_ascii=False, indent=2) + "\n")
pathlib.Path("README.md").write_text("# Fold Flow 2 Updates\n\nSigned APKs, update manifest and independent copies of the content catalog. No source code or signing keys.\n")
print(manifest)
PY
git config user.name "$(gh api user --jq .login)"
git config user.email "$(gh api user --jq '.id|tostring')+$(gh api user --jq .login)@users.noreply.github.com"
git add -- README.md beta-app.json FoldFlow-2-12.8.4.apk catalog collection ai_ideas
git commit -m "Publish Fold Flow 2 12.8.4 and independent content catalog"
git push origin HEAD:main

echo "Published Fold Flow 2. Original repositories unchanged."
echo "https://raw.githubusercontent.com/geszxvi/foldflow-codex-updates/main/FoldFlow-2-12.8.4.apk"
