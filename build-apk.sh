#!/usr/bin/env bash
# ELDOR AI — Linux/macOS'da APK yig'ish
set -euo pipefail
cd "$(dirname "$0")"
if [ ! -f local.properties ] && [ -n "${ANDROID_HOME:-}" ]; then
  echo "sdk.dir=${ANDROID_HOME}" > local.properties
fi
chmod +x gradlew
./gradlew testDebugUnitTest assembleDebug copyApks
echo "[OK] APK tayyor: $(pwd)/release/ELDOR-AI-debug.apk"
