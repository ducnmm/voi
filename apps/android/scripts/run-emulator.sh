#!/usr/bin/env bash
set -euo pipefail

export JAVA_HOME="${JAVA_HOME:-/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home}"
export PATH="$JAVA_HOME/bin:$PATH"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Library/Android/sdk}"
AVD_NAME="${VOI_AVD_NAME:-Voi_Pixel_8_API_35}"
ADB="$ANDROID_HOME/platform-tools/adb"

if ! "$ADB" devices | grep -q "emulator-"; then
  echo "Starting AVD $AVD_NAME..."
  nohup "$ANDROID_HOME/emulator/emulator" -avd "$AVD_NAME" -no-audio -gpu host >/tmp/voi-emulator.log 2>&1 </dev/null &
  "$ADB" wait-for-device
  until [ "$("$ADB" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; do
    sleep 2
  done
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR/.."

./gradlew assembleDebug
"$ADB" install -r app/build/outputs/apk/debug/app-debug.apk
"$ADB" shell am start -n com.voi.app/.MainActivity
echo "Voi Android launched on emulator."
