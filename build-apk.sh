#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/android"
bash ./gradlew --no-daemon :app:assembleDebug
echo "APK ready: $(pwd)/app/build/outputs/apk/debug/app-debug.apk"
