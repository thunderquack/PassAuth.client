#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
[[ -f .env ]] || { echo "Missing .env" >&2; exit 1; }
set -a; source .env; set +a
cd android
bash ./gradlew --no-daemon :app:assembleDebug
echo "APK ready: $(pwd)/app/build/outputs/apk/debug/app-debug.apk"
