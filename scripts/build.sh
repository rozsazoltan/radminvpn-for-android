#!/usr/bin/env bash
# Builds the debug APK. Usage: ./scripts/build.sh
set -euo pipefail
cd "$(dirname "$0")/.."

if [ -z "${ANDROID_HOME:-}" ] && [ -z "${ANDROID_SDK_ROOT:-}" ] && [ ! -f local.properties ]; then
  echo "ERROR: Android SDK not found. Run first: ./scripts/setup-android-sdk.sh" >&2
  exit 1
fi

if [ ! -x ./gradlew ]; then
  echo "ERROR: gradlew not found. Install Gradle or regenerate the wrapper." >&2
  exit 1
fi

./gradlew :app:assembleDebug
echo "APK: app/build/outputs/apk/debug/app-debug.apk"
