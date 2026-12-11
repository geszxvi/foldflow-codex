Historical notes from the beta branch. See README.md for the current app, signing process and update channel.

# Fold Flow Beta — abstract trio

Branch-only experiment, based on version 12.8. Package com.foldflow.app.beta, versionCode 152, versionName 12.8-beta.2. Production source, production release and existing remote collection remain unchanged. The beta includes three additional items in the same Fold Flow collection, using local packaged assets with the existing video workflow.

Original programmatic GLSL scenes: Liquid Chrome Blobs, Iridescent Silk Flow, Chrome Ribbon Bloom. 1080×2520 cover, 2256×2504 inner, H.264, 60 fps, 145 + 181 frames; shared story=1 and same pixel scale. The renderer verifies shared-frame central overlap before compression. Artwork is inspired by the references, not a copy. Real device playback and artistic quality require validation.

Build: GitHub Actions on this branch renders all assets, signs with the existing key (package is separate), verifies package id and publishes a prerelease in the private source repository. The beta updater uses only the codex-beta branch in the public updates repository and beta-app.json; public distribution of future beta APKs is a separate explicit publication step. Production BASE remains unchanged for existing remote content. Never publish beta packages or manifests to main. Android allows separate installs, but selecting beta live wallpaper can change the active system wallpaper; switching back to the original app restores selection.

Revision 2: revised analytic 3D surface normals, depth-ordered twisted ribbon surfaces, directional softbox reflections and geometry expansion throughout inner-screen story. End frames previewed using local EGL; final video and APK validation by CI.
