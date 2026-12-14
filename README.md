# Fold Flow 2

Independent Android live wallpapers for folding phones. The initial source snapshot is `b11f957676dd1638f0d493227fed22a3c93063e6`. The app uses `com.foldflow.app.beta` so owners of the experimental version can keep their data.

The build workflow validates [three packaged 3D wallpaper pairs](tools/final/README.md), their display transitions and phone clips, then produces an unsigned release APK. Release signing happens on the maintainer's workstation with the existing beta signing identity. The SHA-256 of its public certificate is `e4260193164a1f62253c0cd1be700fb80c17c57688d23a27b6ee324fcbb1f5bd`. Publish the signed APK to `geszxvi/foldflow-codex-updates`, verify the public bytes, then update `beta-app.json` with the package version and actual SHA-256.

Catalog, collection and idea files are served from the new public repository. AI generation still uses the configured backend. Server sources are included for reference and separate deployment.
