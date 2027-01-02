#!/usr/bin/env bash
# GoreeCloud Dialer: a simulated call on a disposable GitHub Actions emulator.
# Checks what a drawn state cannot: Android Telecom starts the call screen, the screen finds the
# contact and its photo by number, it opens over a locked phone, and Answer and End reach the call.
# Called only by capture-emulator.sh after its emulator check. The person, number and face are invented.
set -euo pipefail

serial="${1:?}"; api="${2:?}"; screens="${3:?}"
[[ "$serial" == "emulator-5554" ]] || { printf 'Only the disposable CI emulator.\n' >&2; exit 2; }
root="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
adb_target() { command adb -s "$serial" "$@"; }
package=com.goreecloud.dialer
number=3125550142

shot() { adb_target exec-out screencap -p > "$screens/real-$1-android-$api.png"; }
tree() {
  adb_target shell uiautomator dump /sdcard/window.xml >/dev/null 2>&1 || return 0
  adb_target shell cat /sdcard/window.xml 2>/dev/null || true
}
# Waits until every given text is on screen.
expect() {
  local step="$1" xml="" want missing; shift
  for _ in {1..20}; do
    xml="$(tree)"; missing=""
    for want in "$@"; do [[ "$xml" == *"$want"* ]] || missing="$want"; done
    if [[ -z "$missing" ]]; then printf 'Seen in %s: %s\n' "$step" "$*"; return 0; fi
    sleep 1
  done
  shot "failure-$step" || true
  adb_target logcat -d -s AndroidRuntime:E | tail -40 >&2 || true
  printf 'Not on screen in %s: %s\n' "$step" "$missing" >&2
  printf '%s\n' "$xml" | tr '>' '\n' | grep -o 'text="[^"]\+"' | head -40 >&2 || true
  exit 1
}
tap() {
  local bounds
  bounds="$(tree | python3 -c '
import re, sys
label = sys.argv[1]
for node in re.findall(r"<node [^>]*>", sys.stdin.read()):
    if f"text=\"{label}\"" in node or f"content-desc=\"{label}\"" in node:
        a, b, c, d = map(int, re.search(r"bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"", node).groups())
        print((a + c) // 2, (b + d) // 2)
        break
' "$1")"
  [[ "$bounds" =~ ^[0-9]+\ [0-9]+$ ]] || { printf 'No button named %s\n' "$1" >&2; exit 1; }
  # shellcheck disable=SC2086
  adb_target shell input tap $bounds
}
# Pulls the green part of the slider from its place to the right end, as a thumb does.
slide_answer() {
  local bounds a b y
  bounds="$(tree | python3 -c '
import re, sys
for node in re.findall(r"<node [^>]*>", sys.stdin.read()):
    if "content-desc=\"Answer\"" in node:
        print(*re.search(r"bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"", node).groups())
        break
')"
  read -r a t b u <<< "$bounds"
  [[ "$a" =~ ^[0-9]+$ ]] || { printf 'No slider to answer\n' >&2; exit 1; }
  y=$(( (t + u) / 2 ))
  adb_target shell input swipe $(( a + 120 )) "$y" $(( b - 20 )) "$y" 500
}
notices() { adb_target shell dumpsys notification --noredact | tr -d '\r' | awk -v own="pkg=$package " '/NotificationRecord\(/ { inside = index($0, own) > 0 } inside'; }
hang_up() { adb_target emu gsm cancel "$number" >/dev/null 2>&1 || true; }
unlock() { adb_target shell locksettings clear --old 2580 >/dev/null 2>&1 || true; }
trap 'hang_up; unlock' EXIT

adb_target shell settings put system screen_off_timeout 1800000
for permission in READ_CONTACTS READ_CALL_LOG CALL_PHONE READ_PHONE_STATE; do
  adb_target shell pm grant "$package" "android.permission.$permission"
done
if (( api >= 33 )); then adb_target shell pm grant "$package" android.permission.POST_NOTIFICATIONS; fi
adb_target shell cmd role add-role-holder android.app.role.DIALER "$package"
[[ "$(adb_target shell cmd role get-role-holders android.app.role.DIALER)" == *"$package"* ]]

# Saves the invented contact, and checks that a lookup finds the large photo.
adb_target logcat -c
made="$(adb_target shell am instrument -w -e people invented -e class com.goreecloud.dialer.InventedContactTest \
  com.goreecloud.dialer.test/androidx.test.runner.AndroidJUnitRunner)"
printf '%s\n' "$made"
grep -q '^OK (1 test)' <<< "$made"
adb_target logcat -d -s DialerTest:I | grep 'Photo from Android' || true
colors() { python3 "$root/dialer/ci/picture-colors.py" "$screens/real-$1-android-$api.png" "${@:2}"; }

# 1. Locked phone.
adb_target shell am force-stop "$package"
adb_target shell locksettings set-pin 2580 >/dev/null
adb_target shell input keyevent KEYCODE_SLEEP
sleep 2
adb_target emu gsm call "$number" >/dev/null
expect locked "Nora Field" "Decline" "Answer" "Silence"
sleep 2; shot locked; colors locked --photo
hang_up; sleep 6

# Android hands the missed call to Dialer, which names the caller. The number stays out of sight.
adb_target shell locksettings clear --old 2580 >/dev/null
adb_target shell input keyevent KEYCODE_WAKEUP
adb_target shell wm dismiss-keyguard
missed=""
for _ in {1..15}; do missed="$(notices)"; [[ "$missed" == *"Nora called"* ]] && break; sleep 1; done
[[ "$missed" == *"Nora called"* ]] || { shot failure-missed; printf 'No notification about the missed call.\n' >&2; head -c 2500 <<< "$missed" >&2; exit 1; }
[[ "$missed" != *"$number"* ]] || { printf 'The missed call shows the number.\n' >&2; exit 1; }
adb_target shell input keyevent KEYCODE_HOME; sleep 1
adb_target shell cmd statusbar expand-notifications; sleep 2; shot missed; adb_target shell cmd statusbar collapse; sleep 1
printf 'The missed call names Nora and shows no number\n'

# 2. Phone in use on the home screen: Android shows its own banner.
adb_target shell input keyevent KEYCODE_HOME
sleep 2
adb_target emu gsm call "$number" >/dev/null
# The banner belongs to Android, outside the app's own window, so ask the notification service.
for _ in {1..20}; do
  banner="$(notices)"
  [[ "$banner" == *"Nora Field"* && "$banner" == *"category=call"* ]] && break
  banner=""; sleep 1
done
[[ -n "$banner" ]] || { shot failure-banner; printf 'The banner does not name the caller.\n' >&2; exit 1; }
[[ "$banner" != *"$number"* ]] || { printf 'The banner shows the number.\n' >&2; exit 1; }
printf 'The banner names Nora Field and shows no number\n'
sleep 1
shot banner; colors banner
# From Android 12 on it has the style of a call, and the service of the phone app keeps it.
if (( api >= 31 )); then
  [[ "$banner" == *"CallStyle"* && "$banner" == *"FOREGROUND_SERVICE"* ]] || { printf 'The banner has no call style or no service.\n' >&2; head -c 3000 <<< "$banner" >&2; exit 1; }
  adb_target logcat -d -s Dialer:W | tail -5
fi

# 3. The same call in full screen, answered, used and ended with our own buttons.
# Opened from the launcher, as a person would, while it still rings.
adb_target shell am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$package/.DialerActivity" >/dev/null
expect ringing "Nora Field" "Decline" "Answer"
sleep 1; shot ringing; colors ringing --photo
# The banner has gone, so that it does not cover the call screen.
opened="$(notices)"
[[ "$opened" == *"calls_opened"* ]] || { printf 'The banner stays over the open call screen.\n' >&2; head -c 2000 <<< "$opened" >&2; exit 1; }
slide_answer
expect active "Nora Field" "Mute" "End call"
sleep 2; shot active; colors active --photo
# The running call stays in the notifications, with buttons that reach the call.
running="$(notices)"
[[ "$running" == *"FOREGROUND_SERVICE"* && "$running" == *"Nora Field"* ]] || { printf 'The running call has no lasting notification.\n' >&2; head -c 3000 <<< "$running" >&2; adb_target logcat -d -s Dialer:W | tail -5 >&2; exit 1; }
[[ "$running" == *"calls_opened"* ]] || { printf 'The running call can cover the call screen with a banner.\n' >&2; exit 1; }
[[ "$running" != *"$number"* ]] || { printf 'The running call shows the number.\n' >&2; exit 1; }
[[ "$running" != *"ranker_group"* ]] || { printf 'Android bundles the call with another notification.\n' >&2; exit 1; }
adb_target shell cmd statusbar expand-notifications; sleep 3
shot running; colors running
read -r x y state <<< "$(python3 "$root/dialer/ci/notice-buttons.py" "$screens/real-running-android-$api.png")"
[[ "$state" == off ]] || { printf 'The notification does not show Mute, switched off.\n' >&2; exit 1; }
adb_target shell input tap "$x" "$y"; sleep 3
shot running-muted
read -r x y state <<< "$(python3 "$root/dialer/ci/notice-buttons.py" "$screens/real-running-muted-android-$api.png")"
[[ "$state" == on ]] || { printf 'Mute in the notification did nothing.\n' >&2; exit 1; }
adb_target shell input tap "$x" "$y"; sleep 2
adb_target shell cmd statusbar collapse; sleep 2
printf 'The running call has a notification, and Mute works there\n'
expect running "End call" "Keypad"
tap "Keypad"
expect keypad "Hide keypad"
sleep 1; shot keypad; colors keypad
tap "Hide keypad"
expect back "End call"
tap "End call"
for _ in {1..10}; do
  if [[ "$(tree)" != *"End call"* ]]; then
    crashes="$(adb_target logcat -d -s AndroidRuntime:E)"
    if [[ "$crashes" == *"Process: $package"* ]]; then
      tail -40 <<< "$crashes" >&2
      printf 'The app stopped during the call.\n' >&2
      exit 1
    fi
    printf 'A simulated call worked on Android API %s\n' "$api"
    exit 0
  fi
  sleep 1
done
printf 'The call did not end.\n' >&2
exit 1
