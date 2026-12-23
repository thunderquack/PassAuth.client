#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
[[ -f .env ]] || { echo "Missing .env" >&2; exit 1; }
docker buildx build --file docker/android-apk.Dockerfile --target export --secret id=passauth_env,src=.env --output type=local,dest=./dist/android-apk .
echo "APK ready: $(pwd)/dist/android-apk/out/passauth-debug.apk"
