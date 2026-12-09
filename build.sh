#!/bin/sh
# Builds the launcher and its stub inside Docker (no Android SDK needed on the host). Usage: ./build.sh
# Optional: the icon packs in samples/ (see README, "Building"); without them the build still works.
set -e
cd "$(dirname "$0")"
# ortak derleme ortamı (~/projects/derleme-ortami): imaj android-derleme, Gradle 8.5
docker image inspect android-derleme >/dev/null 2>&1 || "${DERLEME_ORTAMI:-$HOME/projects/derleme-ortami}/kur.sh" android
SAMPLES=${SAMPLES:-$PWD/samples}
mkdir -p "$SAMPLES"
docker run --rm --platform linux/amd64 -v "$PWD":/src -v "$SAMPLES":/samples:ro -v derleme-gradle:/root/.gradle -v derleme-android-sdk:/opt/android-sdk -e GRADLE_SURUM=8.5 android-derleme \
  sh -c 'sh scripts/gen-assets.sh && gradle --no-daemon --no-watch-fs -q assembleDebug'
mkdir -p dist
cp app/build/outputs/apk/debug/app-debug.apk dist/CandybarLauncher.apk
cp phoneai/build/outputs/apk/debug/phoneai-debug.apk dist/CandybarStub.apk
ls -l dist
