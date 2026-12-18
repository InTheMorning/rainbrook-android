#!/usr/bin/env bash
# Runs the checks that must pass before a commit. ADR 0001 R-ANDROID-7 owns this procedure.
# Usage: scripts/check.sh
#
# It needs python3, a JDK, the Android SDK in ANDROID_HOME and the project-baseline skill. It also needs the tools
# that scripts/build-musicindex-ffi.sh names.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
cd "$root"

fail() {
    echo "error: $*" >&2
    exit 1
}

echo "==> ADR links (project-baseline skill)"
adr_check="$HOME/.agents/skills/project-baseline/scripts/check_adr_links.py"
[ -f "$adr_check" ] || fail "$adr_check is missing. Install the project-baseline skill, then run this script again."
python3 "$adr_check" --bar-from 0001 "$root" || fail "project-baseline §A Binding Rule Lives In A Decision Record: \
correct the ADR links, the Bar line or the AGENTS.md text that the lines above name."

echo "==> Entity tokens (musicindex ADR 0032 R-DOT-2)"
assets="${MUSICINDEX_ASSETS:-$root/../musicindex-assets}"
[ -f "$assets/tokens/tokens.json" ] || fail "musicindex ADR 0032 R-DOT-2: tokens/tokens.json is missing. Clone musicindex-assets at $assets."
cmp -s "$assets/tokens/tokens.json" app/src/test/resources/musicindex-assets/tokens.json || fail "musicindex ADR 0032 R-DOT-2: the tokens.json copy differs from musicindex-assets. Copy tokens/tokens.json of musicindex-assets to app/src/test/resources/musicindex-assets/tokens.json again, then update ui/EntityColors.kt."

echo "==> Asset copies (musicindex ADR 0147 R-ASSETS-4 item 3)"
# The folders that hold copies of musicindex-assets files. The adaptive icon is vector XML, so compare cannot examine
# it (R-ASSETS-2 item 3).
asset_copies="app/src/test/resources/musicindex-assets"
[ -f "$assets/scripts/check.py" ] || fail "musicindex ADR 0147 R-ASSETS-4: scripts/check.py is missing. Clone \
musicindex-assets at $assets, or set MUSICINDEX_ASSETS to its folder."
for folder in $asset_copies; do
    python3 "$assets/scripts/check.py" compare "$folder" || fail "musicindex ADR 0147 R-ASSETS-4: a copy in $folder \
differs from musicindex-assets. Copy the asset that the line above names from $assets again. Do not change the asset \
in this repository."
done

echo "==> musicindex-ffi binding (musicindex ADR 0117 R-CORE-2 item 3)"
scripts/build-musicindex-ffi.sh || fail "musicindex ADR 0117 R-CORE-3: the binding of musicindex-lib did not build. \
Correct the error above, then run this script again."

echo "==> Build, unit tests and lint (ADR 0001 R-ANDROID-7)"
[ -n "${ANDROID_HOME:-}" ] || fail "ADR 0001 R-ANDROID-4: ANDROID_HOME is not set. Set it to the Android SDK folder, \
then run this script again."
./gradlew --console=plain assembleDebug testDebugUnitTest lintDebug </dev/null || fail "ADR 0001 R-ANDROID-7: the \
build, a unit test or lint failed. Correct the error above, then run this script again."

echo "==> All checks passed"
