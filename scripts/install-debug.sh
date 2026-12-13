#!/usr/bin/env bash
# Installs the debug APK on the connected device or emulator. Usage: ./scripts/install-debug.sh
set -euo pipefail
cd "$(dirname "$0")/.."
APK="app/build/outputs/apk/debug/app-debug.apk"
if [ ! -f "$APK" ]; then
  echo "APK not found, building..."
  ./scripts/build.sh
fi
adb install -r "$APK"
