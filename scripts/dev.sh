#!/usr/bin/env bash
# Developer helper for emulator testing.
#   scripts/dev.sh build            assemble debug phone + wear
#   scripts/dev.sh install          install both on emulators
#   scripts/dev.sh shot NAME [dev]  screenshot (dev: phone|wear) to qa/screens/NAME.png
#   scripts/dev.sh tap X Y [dev]    tap
set -e
export JAVA_HOME="${JAVA_HOME:-/c/Program Files/Android/Android Studio/jbr}"
ADB="${ADB:-$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe}"
PHONE="${PHONE:-emulator-5554}"
WEAR="${WEAR:-emulator-5556}"
dev() { if [ "$1" = "wear" ]; then echo "$WEAR"; else echo "$PHONE"; fi; }
case "$1" in
  build) ./gradlew assembleDebug --console=plain -q 2>&1 | grep -E "^e: |FAILED|error" || true ;;
  install)
    "$ADB" -s "$PHONE" install -r app/build/outputs/apk/debug/app-debug.apk | tail -1
    "$ADB" -s "$WEAR" install -r wear/build/outputs/apk/debug/wear-debug.apk | tail -1 ;;
  shot) mkdir -p qa/screens; "$ADB" -s "$(dev "$3")" exec-out screencap -p > "qa/screens/$2.png" ;;
  tap) "$ADB" -s "$(dev "$4")" shell input tap "$2" "$3" ;;
  *) echo "usage: $0 build|install|shot|tap" ;;
esac
