#!/bin/sh
# Builds the launcher and its stub inside Docker (no Android SDK needed on the host). Usage: ./build.sh
# Optional: the icon packs in samples/ (see README, "Building"); without them the build still works.
set -e
cd "$(dirname "$0")"
docker image inspect candybar-build >/dev/null 2>&1 || docker build --platform linux/amd64 -t candybar-build docker
SAMPLES=${SAMPLES:-$PWD/samples}
mkdir -p "$SAMPLES"
docker run --rm --platform linux/amd64 -v "$PWD":/src -v "$SAMPLES":/samples:ro -v candybar-gradle-cache:/cache candybar-build \
  sh -c 'sh scripts/gen-assets.sh && gradle --no-daemon --no-watch-fs -q assembleDebug'
mkdir -p dist
cp app/build/outputs/apk/debug/app-debug.apk dist/CandybarLauncher.apk
cp phoneai/build/outputs/apk/debug/phoneai-debug.apk dist/CandybarStub.apk
ls -l dist
