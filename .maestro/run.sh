#!/usr/bin/env bash
# Runs the Maestro flows with the watch's screen kept on, on the charger or
# off it, and puts its settings back at the end, whichever way that comes.
#
#   .maestro/run.sh [-s <serial>] [flow or folder, or anything `maestro test` takes]
#
# Without -s (or ANDROID_SERIAL) it takes the one watch that adb sees.
set -uo pipefail

serial=${ANDROID_SERIAL:-}
if [ "${1:-}" = "-s" ]; then
  serial=${2:?"-s needs a serial: see adb devices"}
  shift 2
fi
[ $# -gt 0 ] || set -- "$(cd "$(dirname "$0")" && pwd)"

for tool in adb maestro; do
  command -v "$tool" >/dev/null || { echo "$tool is not on the PATH" >&2; exit 1; }
done

if [ -z "$serial" ]; then
  found=0
  while IFS= read -r device; do
    case $(adb -s "$device" shell getprop ro.build.characteristics </dev/null) in
      *watch*) serial=$device; found=$((found + 1)) ;;
    esac
  done < <(adb devices | awk -F'\t' '$2 ~ /^device/ { print $1 }')
  if [ "$found" -ne 1 ]; then
    echo "$found watches on adb: choose one with -s <serial>" >&2
    adb devices >&2
    exit 1
  fi
fi

on_watch() { adb -s "$serial" shell "$@" </dev/null; }

# How to put a setting back as it is now; "null" is one that was never set.
undo() {
  local value
  value=$(on_watch settings get "$1" "$2" | tr -d '\r') || return 1
  case $value in
    null) echo "settings delete $1 $2" ;;
    '' | *[!0-9-]*) return 1 ;;
    *) echo "settings put $1 $2 $value" ;;
  esac
}

timeout_back=$(undo system screen_off_timeout) &&
  plugged_back=$(undo global stay_on_while_plugged_in) ||
  { echo "Cannot read the settings of $serial" >&2; exit 1; }
restore="$timeout_back; $plugged_back"

awake=
finish() {
  local status=$?
  trap - EXIT
  trap '' INT TERM HUP
  [ -n "$awake" ] && kill "$awake" 2>/dev/null
  if ! on_watch "$restore" >/dev/null; then
    echo "The watch is out of reach and its screen settings are still changed. Once it is back:" >&2
    echo "  adb -s '$serial' shell '$restore'" >&2
  fi
  exit "$status"
}
trap finish EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
trap 'exit 129' HUP

# A day before the screen goes off, and never on a charger (any kind of it).
on_watch "settings put system screen_off_timeout 86400000; settings put global stay_on_while_plugged_in 15" ||
  { echo "Cannot change the settings of $serial" >&2; exit 1; }

# Some watches cap the timeout: a wake-up key now and then counts as someone
# being there, and no app sees it.
(
  while kill -0 $$ 2>/dev/null; do
    on_watch input keyevent KEYCODE_WAKEUP >/dev/null 2>&1
    sleep 5
  done
) &
awake=$!

maestro --device "$serial" test "$@"
