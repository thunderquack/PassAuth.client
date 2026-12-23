#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
docker buildx build --file docker/android-apk.Dockerfile --target export --output type=local,dest=./dist/android-apk .
echo "APK ready: $(pwd)/dist/android-apk/out/passauth-debug.apk"
