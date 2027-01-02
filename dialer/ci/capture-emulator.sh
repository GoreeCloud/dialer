#!/usr/bin/env bash
# GoreeCloud Dialer: evidence capture on a disposable GitHub Actions emulator.
# The emulator runner invokes each workflow script line in a separate shell.
# Keep all conditional logic inside this checked-in file, not in YAML lines.
set -euo pipefail

api="${1:?Android API level is required}"
if [[ ! "$api" =~ ^(26|35|36)$ ]]; then
  printf 'Unsupported disposable emulator API level.\n' >&2
  exit 2
fi
# Verify the one disposable CI emulator before any ADB install, pull or input.
source "$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)/ci/emulator-only.sh"
serial="$(goreecloud_require_disposable_emulator "$api")" || exit 2
adb_target() { command adb -s "$serial" "$@"; }
repo_root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
cd "$repo_root"
screens="$repo_root/dialer/build/emulator-screenshots"
mkdir -p "$screens"

cleanup() {
  adb_target shell settings put system font_scale 1.0 >/dev/null 2>&1 || true
  if (( api >= 29 )); then
    adb_target shell cmd uimode night no >/dev/null 2>&1 || true
  fi
}
trap cleanup EXIT

# Instrumentation cleanup may remove the application's external files directory.
# A missing screenshot directory is not a test failure. All exported images
# here come from empty-state emulator UIs with no user contacts or call logs.
adb_target pull /sdcard/Android/data/com.goreecloud.dialer/files/screenshots "$screens/android-$api" || true
adb_target install -r "$repo_root/dialer/app/build/outputs/apk/debug/app-debug.apk"

launch() {
  # CI navigation tests may leave a restorable Contacts/Settings task behind.
  # CLEAR_TASK | NEW_TASK resets *only this disposable emulator's task*, so
  # screenshot validation reliably starts from the dialer keypad.
  adb_target shell am start -S -f 0x10008000 -n com.goreecloud.dialer/.DialerActivity >/dev/null
}

ensure_rendered_keypad() {
  # Each uiautomator dump may be delayed by cold-start animations. Capture
  # the whole XML before inspecting it: grep -q + pipefail can incorrectly
  # fail when adb cat receives SIGPIPE after an early grep match.
  # Avoid restarting the app after every poll, which can repeatedly capture
  # a splash instead of the actual Activity on slower Android 35 runners.
  local attempt xml
  for attempt in {1..12}; do
    xml=""
    if adb_target shell uiautomator dump /sdcard/window.xml >/dev/null 2>&1; then
      xml="$(adb_target shell cat /sdcard/window.xml 2>/dev/null || true)"
    fi
    if [[ "$xml" == *"Phone number"* && "$xml" == *"Place phone call"* ]]; then
      sleep 1
      return 0
    fi
    # API 35/36 evidence has shown Pixel Launcher or System UI ANRs over
    # a rendered Dialer. Close only the known launcher ANR, or choose Wait
    # only for the exact Android-owned System UI ANR on this CI emulator.
    # A successful fresh accessibility tree is still required.
    local tap_coords cx cy
    tap_coords="$(printf '%s' "$xml" | python3 "$repo_root/dialer/ci/dismiss-launcher-anr.py" || true)"
    if [[ "$tap_coords" =~ ^[0-9]+[[:space:]][0-9]+$ ]]; then
      read -r cx cy <<< "$tap_coords"
      adb_target shell input tap "$cx" "$cy" >/dev/null 2>&1 || true
      sleep 2
      continue
    fi
    if (( attempt % 4 == 0 )); then
      # Retry the Dialer task only. Unknown dialogs remain a failed gate.
      launch
    fi
    sleep 2
  done
  # Keep synthetic visual failure evidence without silently counting it as
  # an acceptance screenshot. No real contacts or call history in CI images.
  adb_target exec-out screencap -p > "$screens/capture-failure-android-$api.png" || true
  printf 'Dialer keypad and primary Call action never both appeared in Android accessibility tree.\n' >&2
  exit 1
}

# The very first opening shows the setup guide. After that, mark it and the tips as seen, as they are for everybody else.
if ! adb_target shell run-as com.goreecloud.dialer ls shared_prefs/first_use.xml 2>/dev/null | grep -q first_use; then
  launch
  guide=""
  for _ in {1..12}; do
    adb_target shell uiautomator dump /sdcard/window.xml >/dev/null 2>&1 || true
    guide="$(adb_target shell cat /sdcard/window.xml 2>/dev/null || true)"
    [[ "$guide" == *"Hello."* ]] && break
    coords="$(printf '%s' "$guide" | python3 "$repo_root/dialer/ci/dismiss-launcher-anr.py" || true)"
    if [[ "$coords" =~ ^[0-9]+[[:space:]][0-9]+$ ]]; then read -r cx cy <<< "$coords"; adb_target shell input tap "$cx" "$cy" >/dev/null 2>&1 || true; fi
    sleep 2
  done
  [[ "$guide" == *"Hello."* ]] || { printf 'The setup guide did not open on first use.\n' >&2; exit 1; }
  sleep 1
  adb_target exec-out screencap -p > "$screens/real-setup-android-$api.png"
  adb_target shell am force-stop com.goreecloud.dialer
fi
printf '%s\n' '<?xml version="1.0" encoding="utf-8" standalone="yes" ?>' '<map><boolean name="setup_done" value="true" /><boolean name="tips_done" value="true" /></map>' |
  adb_target shell "run-as com.goreecloud.dialer sh -c 'mkdir -p shared_prefs && cat > shared_prefs/first_use.xml'"

# Base visual evidence.
launch
ensure_rendered_keypad
adb_target exec-out screencap -p > "$screens/keypad-android-$api.png"

# Font scale 1.5 is representative, not exhaustive accessibility acceptance.
adb_target shell settings put system font_scale 1.5
adb_target shell am force-stop com.goreecloud.dialer
launch
ensure_rendered_keypad
actual_scale="$(adb_target shell settings get system font_scale | tr -d '\r')"
if [[ "$actual_scale" != "1.5" ]]; then
  printf 'Expected font scale 1.5, Android reported %s\n' "$actual_scale" >&2
  exit 1
fi
adb_target exec-out screencap -p > "$screens/keypad-large-text-android-$api.png"

# Android 10+ system night mode; skip unsupported Android 8.0 API 26.
if (( api >= 29 )); then
  adb_target shell settings put system font_scale 1.0
  adb_target shell cmd uimode night yes
  adb_target shell am force-stop com.goreecloud.dialer
  launch
  ensure_rendered_keypad
  adb_target exec-out screencap -p > "$screens/keypad-dark-android-$api.png"
fi

# The call screen and the main screens in every state, with invented people. Gradle removes the test app and its
# pictures after its own run, so this repeats these three test classes and keeps the pictures.
if (( api >= 29 )); then adb_target shell cmd uimode night no >/dev/null; fi
adb_target install -r "$repo_root/dialer/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
states="$(adb_target shell am instrument -w -e class com.goreecloud.dialer.CallScreenTest,com.goreecloud.dialer.MainScreensTest,com.goreecloud.dialer.WidgetsTest \
  com.goreecloud.dialer.test/androidx.test.runner.AndroidJUnitRunner)"
printf '%s\n' "$states"
grep -q '^OK (' <<< "$states"
adb_target pull /sdcard/Android/data/com.goreecloud.dialer/files/screenshots "$screens/call-states-android-$api" || true
while IFS= read -r picture; do
  python3 "$repo_root/dialer/ci/picture-colors.py" "$picture"
done < <(find "$screens/call-states-android-$api" \( -name 'call-*.png' -o -name 'main-*.png' \) | sort)

# A simulated call from the emulator's own modem, from an invented contact with a drawn face.
if (( api >= 29 )); then
  bash "$repo_root/dialer/ci/emulator-call.sh" "$serial" "$api" "$screens"
fi

printf 'Captured offline Dialer keypad evidence for Android API %s\n' "$api"
