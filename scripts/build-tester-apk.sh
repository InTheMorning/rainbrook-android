#!/usr/bin/env bash
# Build the tester APK and sign it with the developer key (ADR 0002 R-FDROID-4).
# Usage: scripts/build-tester-apk.sh
#
# The operator runs this script on the host. Gradle makes the unsigned release APK and does not get the key.
# apksigner then asks for the password in the terminal. The script does not read, store or show the password.
#
# RAINBROOK_KEYSTORE names a different keystore. ANDROID_HOME, ANDROID_NDK_HOME and MUSICINDEX_LIB select the tools,
# as in scripts/check.sh and scripts/build-musicindex-ffi.sh.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
keystore="${RAINBROOK_KEYSTORE:-$HOME/.rainbrook-signing/rainbrook-release.p12}"
key_alias=rainbrook
export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
export ANDROID_NDK_HOME="${ANDROID_NDK_HOME:-/opt/android-ndk}"
# The build tools of ADR 0001 R-ANDROID-4.
apksigner="$ANDROID_HOME/build-tools/37.0.0/apksigner"

fail() {
    echo "error: ADR 0002 R-FDROID-4: $*" >&2
    exit 1
}

[ -x "$apksigner" ] || fail "$apksigner is missing. Install the Android build tools 37.0.0, or set ANDROID_HOME."
[ -f "$keystore" ] || fail "$keystore is missing. Make the key with the keytool command of docs/runbooks/tester-apk.md."
case "$(realpath "$keystore")" in
    "$(realpath "$root")"/*) fail "The keystore is in the repository. Move it to $HOME/.rainbrook-signing." ;;
esac

cd "$root"
# The version line of the APK names one commit (musicindex ADR 0083). A tester report must agree with that commit.
[ -z "$(git --no-optional-locks status --porcelain --untracked-files=no)" ] \
    || fail "A tracked file has a change that is not in a commit. Commit the change, then run this script again."
revision="$(git rev-parse --short HEAD)"
git merge-base --is-ancestor HEAD refs/remotes/origin/main \
    || echo "warning: origin/main does not have $revision. Push it before you send the APK, so that the source is public." >&2

scripts/build-musicindex-ffi.sh
unsigned="$root/app/build/outputs/apk/release/app-release-unsigned.apk"
rm -f "$unsigned"
./gradlew :app:assembleRelease
[ -f "$unsigned" ] || fail "Gradle did not write $unsigned. Read the Gradle output above."

version="$(sed -n 's/^ *versionName = "\(.*\)"$/\1/p' app/build.gradle.kts)"
[ -n "$version" ] || fail "app/build.gradle.kts has no versionName line."
signed="$root/build/tester/rainbrook-$version-$revision.apk"
mkdir -p "$(dirname "$signed")"
rm -f "$signed"
"$apksigner" sign --ks "$keystore" --ks-key-alias "$key_alias" --v4-signing-enabled false --out "$signed" "$unsigned"
"$apksigner" verify --print-certs "$signed"
echo "Tester APK: $signed"
