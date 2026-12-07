#!/usr/bin/env bash
# Usage: scripts/ui-perf/jank.sh <repeat> <up|down>
# Resets gfxinfo for the app, performs <repeat> swipes, then prints the frame stats.
# Unlock the app and open the screen under test first. Honors ANDROID_SERIAL.
set -euo pipefail

PKG=com.mjolnir.tijori
repeat=${1:-}
dir=${2:-}
if [[ -z "$repeat" || ! "$repeat" =~ ^[0-9]+$ || ( "$dir" != up && "$dir" != down ) ]]; then
  echo "usage: $0 <repeat> <up|down>" >&2
  exit 2
fi

size=$(adb shell wm size | grep -Eo '[0-9]+x[0-9]+' | tail -n1 | tr -d '\r')
w=${size%x*}
h=${size#*x}
x=$((w / 2))
top=$((h * 3 / 10))
bottom=$((h * 7 / 10))
# "up" = finger moves upward = content scrolls down.
if [[ "$dir" == up ]]; then y1=$bottom; y2=$top; else y1=$top; y2=$bottom; fi

adb shell dumpsys gfxinfo "$PKG" reset >/dev/null
for ((i = 0; i < repeat; i++)); do
  adb shell input swipe "$x" "$y1" "$x" "$y2" 150
done
sleep 1
adb shell dumpsys gfxinfo "$PKG" | grep -E 'Total frames rendered|Janky frames|(50th|90th|95th|99th) percentile' | tr -d '\r'
