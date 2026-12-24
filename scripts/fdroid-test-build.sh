#!/usr/bin/env bash
# Run the local F-Droid recipe (ADR 0002 R-FDROID-2 and R-FDROID-3).
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
work="$root/build/fdroid"
venv="$work/venv"
data="$work/data"
lib="${MUSICINDEX_LIB:-$root/../musicindex-lib}"
appid=org.musicindex.rainbrook
phase="Read the error output. Correct the paths and install the required tools."

fail() {
    echo "error: ADR 0002: $*" >&2
    exit 1
}

trap 'fail "$phase"' ERR

command -v python3 >/dev/null || fail "Install python3 and its venv module."
command -v git >/dev/null || fail "Install git."
[ -n "${ANDROID_HOME:-}" ] && [ -d "$ANDROID_HOME" ] || fail "Set ANDROID_HOME to the Android SDK folder."
lib="$(cd "$lib" && pwd)" || fail "Set MUSICINDEX_LIB to the musicindex-lib checkout."
git -C "$lib" rev-parse --git-dir >/dev/null || fail "Clone musicindex-lib into MUSICINDEX_LIB."
commit="$(git -C "$root" rev-parse --verify HEAD)" || fail "Run this script from a Git checkout with a commit."

mkdir -p "$data/metadata" "$data/srclibs" "$work/tmp"
export TMPDIR="$work/tmp"
phase="Install python3 and its venv module, then run this script again."
python3 -m venv "$venv"
phase="Check the Python package index connection, then install fdroidserver==2.4.6 in build/fdroid/venv."
"$venv/bin/python" -m pip install --no-cache-dir fdroidserver==2.4.6

phase="Check the recipe files and the local checkout paths."
"$venv/bin/python" - "$root" "$lib" "$data" "$ANDROID_HOME" "$commit" <<'PY'
import sys
from pathlib import Path

import yaml

root, lib, data, sdk, commit = sys.argv[1:]
root, data = Path(root), Path(data)
recipe = yaml.safe_load((root / "scripts/fdroid/org.musicindex.rainbrook.yml").read_text())
recipe["Repo"] = str(root)
# PyYAML reads the word yes as a Boolean. fdroidserver then looks for the build flavor "True".
recipe["Builds"][0]["gradle"] = ["yes"]
recipe["Builds"][0]["commit"] = commit
# musicindex ADR 0083 R-VERSION-8 item 1: the recipe gives the build values of its commit as Gradle properties.
import subprocess
def git(*arguments):
    return subprocess.run(["git", "-C", str(root), *arguments], check=True, capture_output=True, text=True,
                          env={"TZ": "UTC", "PATH": "/usr/bin:/bin"}).stdout.strip()
recipe["Builds"][0]["gradleprops"] = [
    "RAINBROOK_GIT_REVISION=" + git("rev-parse", "--short", commit),
    "RAINBROOK_BUILT_AT=" + git("log", "-1", "--date=format-local:%Y-%m-%dT%H:%M:%SZ", "--format=%cd", commit),
]
srclib = yaml.safe_load((root / "scripts/fdroid/srclibs/musicindex-lib.yml").read_text())
srclib["Repo"] = lib
config = {
    "sdk_path": str(Path(sdk).resolve()),
    "build_server_always": False,
    # The scanner keeps its signature files here, in build/, and not in the cache folder of the home folder.
    "cachedir": str(data.parent / "cache"),
    # The PyPI package of fdroidserver has no gradlew-fdroid, and fdroid build removes the wrapper of the source copy.
    # The wrapper of this checkout starts the same Gradle version as gradlew-fdroid on the F-Droid server.
    "gradle": str(root / "gradlew"),
    # fdroiddata has the full category list. The local lint accepts only the categories of this config.
    "categories": recipe["Categories"],
}
for path, content in (
    (data / "config.yml", config),
    (data / "metadata/org.musicindex.rainbrook.yml", recipe),
    (data / "srclibs/musicindex-lib.yml", srclib),
):
    path.write_text(yaml.safe_dump(content, sort_keys=False))
PY

export PATH="$venv/bin:$PATH"
cd "$data"
phase="Correct the draft recipe with the fdroid lint output, then run this script again."
fdroid lint "$appid"

stop_gradle() {
    # F-Droid removes the wrapper from its source copy. Use this repository's wrapper to stop the same Gradle version.
    (cd "$root" && ./gradlew --stop) || fail "Run './gradlew --stop' in $root to stop Gradle."
}

phase="Correct the build error with the F-Droid log, then run this script again."
trap stop_gradle EXIT
# fdroidserver 2.4.6 reads the commit date of build/<appid> before it clones the source. Thus a first run without the
# folder stops with a TypeError. Clone the source before the build.
[ -d "build/$appid" ] || git clone -q "$root" "build/$appid"
# fdroid build skips a version that has an APK in unsigned/. Remove the APK of an earlier run, so that HEAD builds.
rm -f "unsigned/${appid}_1.apk" "unsigned/${appid}_1_src.tar.gz"
# The host build is the default. The -l flag selects the latest version. fdroid build scans the source before it builds.
# The sandbox of this machine stops the Kotlin daemon. The in-process compiler gives the same result.
env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' fdroid build -v -l "$appid:1"
stop_gradle
trap - EXIT

apk="$data/unsigned/${appid}_1.apk"
[ -f "$apk" ] || fail "Find the missing unsigned APK in the F-Droid build log."
phase="Correct the APK scan findings, then run this script again."
# fdroidserver 2.4.6 checks known non-free classes and APK signing blocks.
fdroid scanner --exit-code "$apk"
echo "Unsigned APK: $apk"
