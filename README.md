# Fold Flow 2

Independent Android live wallpapers for folding phones. The initial source snapshot is `b11f957676dd1638f0d493227fed22a3c93063e6`. The app uses `com.foldflow.app.beta` so owners of the experimental version can keep their data.

The [workflow](.github/workflows/build.yml) validates four packaged video pairs and two alternate inner videos for Magnetism and Resonance, then builds an unsigned APK. On private main, a versionCode in [release.json](release.json) higher than the public feed requests publication. A separate job verifies the APK, signs it with the existing beta identity, checks the certificate and uploads to the updates repository. It verifies the public APK before changing the feed. Published versions are never overwritten. The SHA-256 of the public certificate is `e4260193164a1f62253c0cd1be700fb80c17c57688d23a27b6ee324fcbb1f5bd`.

Catalog, collection and idea files are served from the new public repository. AI generation still uses the configured backend. Server sources are included for reference and separate deployment.
