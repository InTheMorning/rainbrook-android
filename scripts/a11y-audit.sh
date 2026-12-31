#!/bin/bash
# The accessibility audit of the UI tests (musicindex ADR 0148 R-UICHECK-5 item 2).
#
# The script runs AccessibilityAuditTest on an emulator or a device at API 34 or higher. ATF reads Compose content
# only there, so the Robolectric tests of scripts/check.sh cannot run the audit.
#
# The gate is a ratchet (R-UICHECK-4, operator choice of 2026-12-18). scripts/a11y-baseline.tsv lists the known
# results. The exit code is 1 when a result is not in the list, or when a line of the list has no result. The exit
# code is 3 when the script cannot run the tests. This script is not a part of scripts/check.sh.
#
# Use:
#   scripts/a11y-audit.sh            Uses the device that adb shows. With no device, it starts the AVD
#                                    $RAINBROOK_AVD (default "test") with no window and stops it at the end.
#   RAINBROOK_A11Y_NO_BUILD=1 ...    Uses the APKs of an earlier build.
#
# Use a screen of 420 dpi and 1080 px or more in width. At 160 dpi, ATF reads small text from few pixels and gives
# incorrect contrast results (docs/tasks/talkback-task-001.md). On an emulator, "wm size" and "wm density" set these.
#
# Output in build/reports/a11y/:
#   findings.tsv   One line for each result: screen, result type, check class, element, bounds, message.
#   counts.txt     The count of results for each result type and check class.
#   instrument.txt The output of the test runner.
set -u
# sort and comm must use the same byte order.
export LC_ALL=C
ROOT=$(cd "$(dirname "$0")/.." && pwd)
OUT=$ROOT/build/reports/a11y
PKG=org.musicindex.rainbrook
RUNNER=$PKG.test/androidx.test.runner.AndroidJUnitRunner
ADB_BIN=$ANDROID_HOME/platform-tools/adb
EMU=
ADB() { timeout "${ADB_LIMIT:-30}" "$ADB_BIN" "$@"; }
fail() { echo "a11y-audit: $*" >&2; exit 3; }
halt() {
  if [ -n "$EMU" ]; then
    timeout 15 "$ADB_BIN" emu kill >/dev/null 2>&1
    for _ in $(seq 1 15); do kill -0 "$EMU" 2>/dev/null || break; sleep 2; done
    kill -9 "$EMU" 2>/dev/null; wait "$EMU" 2>/dev/null
    echo "a11y-audit: emulator stopped"
  fi
}
trap halt EXIT
trap 'exit 4' INT TERM

mkdir -p "$OUT"
rm -f "$OUT/findings.tsv" "$OUT/counts.txt" "$OUT/instrument.txt"

if [ -z "${RAINBROOK_A11Y_NO_BUILD:-}" ]; then
  (cd "$ROOT" && ./gradlew --console=plain -q assembleDebug assembleDebugAndroidTest </dev/null) \
    || fail "the build of the APKs failed. Correct the error above, then run this script again."
fi
APP=$ROOT/app/build/outputs/apk/debug/app-debug.apk
TEST=$ROOT/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
[ -f "$APP" ] && [ -f "$TEST" ] || fail "an APK is missing. Run this script without RAINBROOK_A11Y_NO_BUILD."

if [ "$(ADB_LIMIT=5 ADB get-state 2>/dev/null)" != device ]; then
  "$ANDROID_HOME/emulator/emulator" -avd "${RAINBROOK_AVD:-test}" -no-window -no-audio -no-snapshot-save \
    -no-boot-anim -gpu swiftshader_indirect > "$OUT/emulator.log" 2>&1 &
  EMU=$!
  booted=
  # A cold boot can take 280 s.
  for _ in $(seq 1 180); do
    kill -0 "$EMU" 2>/dev/null || { tail -5 "$OUT/emulator.log"; fail "the emulator stopped at boot."; }
    [ "$(ADB_LIMIT=5 ADB shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && { booted=1; break; }
    sleep 2
  done
  [ -n "$booted" ] || fail "the emulator did not boot in 360 s."
fi

API=$(ADB shell getprop ro.build.version.sdk | tr -d '\r')
[ "${API:-0}" -ge 34 ] || fail "the device has API $API. ATF reads Compose content only at API 34 or higher."

ADB_LIMIT=180 ADB install -r -t "$APP" >/dev/null || fail "the install of the app APK failed."
ADB_LIMIT=180 ADB install -r -t "$TEST" >/dev/null || fail "the install of the test APK failed."
ADB logcat -c
ADB_LIMIT=900 ADB shell am instrument -w -e class org.rainbrook.rainbrook.ui.AccessibilityAuditTest "$RUNNER" \
  > "$OUT/instrument.txt" 2>&1
ADB logcat -d -v raw -s RainbrookA11y:I | tr -d '\r' | grep -v '^-----' > "$OUT/findings.all"
grep -v $'\tDONE$' "$OUT/findings.all" > "$OUT/findings.tsv"
awk -F'\t' '{ n[$2 "\t" $3]++ } END { for (k in n) print n[k] "\t" k }' "$OUT/findings.tsv" | sort -t$'\t' -k2,2 -k1,1nr \
  > "$OUT/counts.txt"
screens=$(grep -c $'\tDONE$' "$OUT/findings.all")
rm -f "$OUT/findings.all"

grep -qE '^OK \(' "$OUT/instrument.txt" || { cat "$OUT/instrument.txt"; fail "a test of AccessibilityAuditTest failed."; }
echo "a11y-audit: $screens screen states, $(wc -l < "$OUT/findings.tsv") results. Counts by result type and check class:"
cat "$OUT/counts.txt"

# The ratchet: compare the results with the baseline list.
BASE=$ROOT/scripts/a11y-baseline.tsv
grep -v -e '^#' -e '^$' "$BASE" | sort -u > "$OUT/baseline.keys"
cut -f1-4 "$OUT/findings.tsv" | sort -u > "$OUT/result.keys"
comm -23 "$OUT/result.keys" "$OUT/baseline.keys" > "$OUT/new.tsv"
comm -13 "$OUT/result.keys" "$OUT/baseline.keys" > "$OUT/fixed.tsv"
rm -f "$OUT/baseline.keys" "$OUT/result.keys"
status=0
if [ -s "$OUT/new.tsv" ]; then
  echo "musicindex ADR 0148 R-UICHECK-4: these results are not in scripts/a11y-baseline.tsv. Correct the screen. If" \
    "the result must stay, add its line to the list with a comment that gives the cause." >&2
  cat "$OUT/new.tsv" >&2
  status=1
fi
if [ -s "$OUT/fixed.tsv" ]; then
  echo "musicindex ADR 0148 R-UICHECK-4: these lines of scripts/a11y-baseline.tsv have no result. Remove each line" \
    "and its comment in the commit of the fix." >&2
  cat "$OUT/fixed.tsv" >&2
  status=1
fi
[ "$status" = 0 ] && echo "a11y-audit: each result is in the baseline list."
exit "$status"
