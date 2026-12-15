#!/usr/bin/env bash
# Saves the evidence of a "Rainbrook isn't responding" dialog from the connected device or emulator.
# Usage: scripts/capture-anr.sh OUTPUT-FOLDER
#
# Run it while the dialog shows, and before the emulator stops. A start with -wipe-data deletes the evidence.
# It needs adb and one connected device. ANDROID_SERIAL selects a device when there are more.
# A device without root does not give /data/anr. Then dropbox.txt has the trace of the system.
# docs/tasks/not-responding-task-001.md gives the meaning of each file.
set -euo pipefail

[ $# -eq 1 ] || { echo "usage: scripts/capture-anr.sh OUTPUT-FOLDER" >&2; exit 2; }
out="$1"
app="org.musicindex.rainbrook"
mkdir -p "$out"
[ -z "$(ls -A "$out")" ] || { echo "error: $out is not empty. Give a new folder, so that no evidence is lost." >&2; exit 1; }
[ "$(adb get-state 2>/dev/null)" = device ] || { echo "error: adb finds no device, or more than one. Set ANDROID_SERIAL." >&2; exit 1; }

# One failed part must not stop the subsequent parts.
save() {
    local name="$1"
    shift
    timeout 60 adb shell "$@" </dev/null >"$out/$name" 2>&1 || echo "warning: $name is not complete" >&2
}

# The host load changes fast, so it is first.
{ date; uptime; } >"$out/host-load.txt"
save device-load.txt "date; uptime; for f in cpu io memory; do echo \$f; cat /proc/pressure/\$f; done; top -b -H -n 1 -m 40"
save log.txt "logcat -d -v threadtime -b main,system,events,crash"
save frames.txt "dumpsys gfxinfo $app framestats"
save dropbox.txt "dumpsys dropbox --print data_app_anr"
save exit-info.txt "dumpsys activity exit-info $app"

# The system writes the trace for many seconds after the dialog.
sleep 10
if adb root >/dev/null 2>&1 && adb wait-for-device && [ "$(adb shell id -u | tr -d '\r')" = 0 ]; then
    timeout 120 adb pull /data/anr "$out/anr" >/dev/null 2>&1 || echo "warning: /data/anr is not complete" >&2
else
    echo "warning: no root, so /data/anr is missing. Use dropbox.txt." >&2
fi

# The lines of the system with the reason, the load, the pressure and the processor time of each process.
{ grep -hE " am_anr +:" "$out/log.txt" || true
  grep -h -A 60 "ANR in $app" "$out/log.txt" || echo "No ANR block in the log."; } >"$out/anr-block.txt"
echo "Saved in $out:"
ls "$out"
