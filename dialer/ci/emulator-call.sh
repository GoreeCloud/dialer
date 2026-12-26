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
hang_up() { adb_target emu gsm cancel "$number" >/dev/null 2>&1 || true; }
trap hang_up EXIT

for permission in READ_CONTACTS READ_CALL_LOG CALL_PHONE READ_PHONE_STATE; do
  adb_target shell pm grant "$package" "android.permission.$permission"
done
if (( api >= 33 )); then adb_target shell pm grant "$package" android.permission.POST_NOTIFICATIONS; fi
adb_target shell cmd role add-role-holder android.app.role.DIALER "$package"
adb_target shell cmd role get-role-holders android.app.role.DIALER | grep -q "$package"

adb_target shell content insert --uri content://com.android.contacts/raw_contacts --bind account_type:n: --bind account_name:n:
raw="$(adb_target shell content query --uri content://com.android.contacts/raw_contacts --projection _id |
  tr -d '\r' | sed -n 's/^Row: [0-9]* _id=\([0-9]*\).*/\1/p' | sort -n | tail -1)"
[[ "$raw" =~ ^[0-9]+$ ]] || { printf 'The invented contact was not created.\n' >&2; exit 1; }
adb_target shell "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$raw --bind mimetype:s:vnd.android.cursor.item/name --bind data1:s:'Nora Field'"
adb_target shell "content insert --uri content://com.android.contacts/data --bind raw_contact_id:i:$raw --bind mimetype:s:vnd.android.cursor.item/phone_v2 --bind data1:s:'(312) 555-0142' --bind data2:i:2"
adb_target push "$root/dialer/app/src/androidTest/assets/nora.jpg" /data/local/tmp/nora.jpg >/dev/null
adb_target shell "content write --uri content://com.android.contacts/raw_contacts/$raw/display_photo < /data/local/tmp/nora.jpg"
sleep 3

# 1. Locked phone.
adb_target shell am force-stop "$package"
adb_target shell input keyevent KEYCODE_SLEEP
sleep 2
adb_target emu gsm call "$number" >/dev/null
expect locked "Nora Field" "Incoming call, phone locked" "Decline" "Answer"
sleep 2; shot locked
hang_up; sleep 3

# 2. Phone in use on the home screen: Android shows its own banner.
adb_target shell input keyevent KEYCODE_WAKEUP
adb_target shell wm dismiss-keyguard
adb_target shell input keyevent KEYCODE_HOME
sleep 2
adb_target emu gsm call "$number" >/dev/null
sleep 5; shot banner

# 3. The same call in full screen, answered, used and ended with our own buttons.
adb_target shell am start -n "$package/.DialerActivity" --ez com.goreecloud.dialer.extra.CALL_SCREEN true >/dev/null
expect ringing "Nora Field" "Incoming call" "Answer"
sleep 1; shot ringing
tap Answer
expect active "Nora Field" "Mute" "End call"
sleep 2; shot active
tap "Keypad"
expect keypad "Hide keypad"
sleep 1; shot keypad
tap "Hide keypad"
expect back "End call"
tap "End call"
for _ in {1..10}; do
  if [[ "$(tree)" != *"End call"* ]]; then
    printf 'A simulated call worked on Android API %s\n' "$api"
    exit 0
  fi
  sleep 1
done
printf 'The call did not end.\n' >&2
exit 1
