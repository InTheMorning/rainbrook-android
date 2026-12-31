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

echo "==> Service hosts (ADR 0015 R-NODEAPP-3)"
python3 - <<'PY'
import sys
from pathlib import Path

hosts = (b"api.musicindex.org", b"musicindex.org/art", b"musicindex.org/v1",
         b"musicindex.org/podcast", b'"https://musicindex.org"')
found = False
for path in sorted(Path("app/src/main").rglob("*")):
    if not path.is_file():
        continue
    for line_number, line in enumerate(path.read_bytes().splitlines(), 1):
        if any(host in line for host in hosts):
            print(f"ADR 0015 R-NODEAPP-3 (musicindex ADR 0157 Check 3): {path}:{line_number} holds a fixed "
                  "service host. Read the base from NodeCenter, or use defaultNode() of musicindex-lib.",
                  file=sys.stderr)
            found = True
raise SystemExit(found)
PY

echo "==> Plain glyphs (musicindex ADR 0154 R-GLYPH-1)"
python3 - <<'PY' || fail "musicindex ADR 0154 R-GLYPH-1 and ADR 0140 R-LIVETAB-5 item 7: a slide button, the state icon, the selection bar, a round header button, the … button and Add of a Live row use a plain glyph. Use the plain Material Symbol, for example add in place of add_circle."
import re
from pathlib import Path

ui = Path("app/src/main/java/org/rainbrook/rainbrook/ui")
surfaces = ["TrackRowSlide.kt", "LibraryStateIcon.kt", "LibrarySelectionBar.kt", "PageHeader.kt",
            "FeedPageScreen.kt", "TrackRows.kt", "LiveRoot.kt", "LiveSegmentRow.kt"]
allowed_circles = {"LibrarySelectionBar.kt": "check_circle_fill1", "PageHeader.kt": "check_circle_default"}
found = False
for name in surfaces:
    path = ui / name
    for line_number, line in enumerate(path.read_text().splitlines(), 1):
        for icon in re.findall(r"\bR\.drawable\.(\w*circle\w*)", line):
            if icon == allowed_circles.get(name):
                continue
            print(f"{path}:{line_number}: {icon}")
            found = True
raise SystemExit(found)
PY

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
./gradlew --console=plain assembleDebug testDebugUnitTest compileDebugAndroidTestKotlin lintDebug </dev/null \
    || fail "ADR 0001 R-ANDROID-7: the build, a unit test, the compile of the androidTest code or lint failed. \
Correct the error above, then run this script again."

echo "==> All checks passed"
