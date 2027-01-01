#!/usr/bin/env bash
# Builds the Kotlin binding of musicindex-ffi (musicindex ADR 0117 R-CORE-2 item 3 and R-CORE-3 item 3).
# Usage: scripts/build-musicindex-ffi.sh
#
# The script reads the revision below from the musicindex-lib checkout with `git archive`. A change in the checkout
# does not change the build. The script writes vendor/musicindex-ffi/, which .gitignore excludes:
# - jniLibs/arm64-v8a and jniLibs/x86_64: the shared library for the APK (ADR 0001 R-ANDROID-5).
# - host/libmusicindex_ffi.so: the shared library for the JVM unit tests on Linux.
# - notices/: the Rust notices and the two license files.
# - kotlin/: the Kotlin file that UniFFI generates.
# - cases/: the case files of the same revision: boost settings-cases.json, limit-cases.json, override-cases.json,
#   song-record-cases.json, record-cases.json and relay live-value-cases.json. Also three audio files of the moodbar.
#
# It needs a musicindex-lib checkout at ../musicindex-lib (or in MUSICINDEX_LIB), the Rust toolchain 1.99.1 with
# the targets aarch64-linux-android and x86_64-linux-android, cargo-ndk, and the NDK in ANDROID_NDK_HOME.
set -euo pipefail

# The musicindex-lib revision of the binding. Change it only in this line.
lib_revision=c4f0d1b2f632239609ae7f24d3c8f61785f69e2c

root="$(cd "$(dirname "$0")/.." && pwd)"
lib="${MUSICINDEX_LIB:-$root/../musicindex-lib}"
out="$root/vendor/musicindex-ffi"
work="$root/build/musicindex-ffi"
toolchain=1.99.1
# ADR 0001 R-ANDROID-4: the minimum API level.
min_api=26

fail() {
    echo "error: $*" >&2
    exit 1
}

[ -d "$lib/.git" ] || fail "musicindex ADR 0117 R-CORE-3: $lib is not a git checkout. Clone musicindex-lib next to \
this repository, or set MUSICINDEX_LIB to its folder, then run this script again."
commit="$(git -C "$lib" rev-parse --verify "$lib_revision^{commit}" 2>/dev/null)" || fail "musicindex ADR 0117 \
R-CORE-3: musicindex-lib has no commit $lib_revision. Run git fetch in $lib, then run this script again."
[ -n "${ANDROID_NDK_HOME:-}" ] && [ -d "$ANDROID_NDK_HOME" ] || fail "ADR 0001 R-ANDROID-4: ANDROID_NDK_HOME does \
not name the NDK folder. Set it, then run this script again."
cargo "+$toolchain" ndk --version >/dev/null 2>&1 || fail "ADR 0001 R-ANDROID-5: cargo-ndk is not installed. Run 'cargo install \
cargo-ndk', then run this script again."
for target in aarch64-linux-android x86_64-linux-android; do
    rustup +"$toolchain" target list --installed 2>/dev/null | grep -qx "$target" || fail "ADR 0001 R-ANDROID-5: \
the Rust toolchain $toolchain has no $target. Run 'rustup target add --toolchain $toolchain $target', then run this \
script again."
done

# musicindex ADR 0145 R-ABOUT-4: the Rust notices file names the rustc of the Rust standard library in the binary.
# That rustc must be the toolchain of this script.
notices_rustc="$(git -C "$lib" show "$commit:ffi/notices/THIRD-PARTY-NOTICES.txt" 2>/dev/null \
    | sed -n 's/^The binary contains the Rust standard library of rustc \([^ ]*\) .*/\1/p' | head -n 1)"
[ -n "$notices_rustc" ] || fail "musicindex ADR 0145 R-ABOUT-4: the Rust notices file of musicindex-lib \
$lib_revision has no rustc version line. Pin a musicindex-lib revision with that line, then run this script again."
[ "$notices_rustc" = "$toolchain" ] || fail "musicindex ADR 0145 R-ABOUT-4: the Rust notices file of musicindex-lib \
$lib_revision names rustc $notices_rustc, but this script builds with $toolchain. Pin a musicindex-lib revision whose \
notices file names rustc $toolchain. Do not change the toolchain of this script for the notices file. Then run this \
script again."

# F-Droid reproducible builds: the library must not contain the CARGO_HOME path. The registry sources are under
# that path, and the path is different on each build machine.
cargo_home="${CARGO_HOME:-$HOME/.cargo}"
export RUSTFLAGS="${RUSTFLAGS:+$RUSTFLAGS }--remap-path-prefix=$cargo_home=/cargo"

stamp="$out/revision"
# The UniFFI options of the binding. A change of the file builds the binding again.
config="$(cd "$(dirname "$0")" && pwd)/uniffi-android.toml"
config_hash="$(sha256sum "$config" | cut -d' ' -f1)"
# The case files that the unit tests read. A change of the list copies the files again.
case_files="feed/cases/media-source-cases.json relay-client/cases/live-item-cases.json relay-client/cases/relay-event-cases.json api/cases/boost/song-record-cases.json api/cases/boost/record-cases.json relay-client/cases/live-value-cases.json api/cases/boost/override-cases.json api/cases/boost/settings-cases.json api/cases/boost/limit-cases.json api/cases/pill-cases.json api/cases/row-lines-cases.json api/cases/phone-lists-cases.json api/cases/player/queue-cases.json api/cases/new-items-cases.json api/cases/start-time-cases.json api/cases/letter-rail-cases.json api/cases/recent-tracks-cases.json api/cases/artist-browse-cases.json api/cases/feed-page-cases.json value/cases/amounts.json stream/cases/hls-cases.json nwc/cases/nwc-cases.json api/cases/search-list-cases.json api/cases/recent-feeds-cases.json api/cases/artist-names-cases.json api/cases/node-options-cases.json api/cases/library-cases.json api/cases/library-list-cases.json api/cases/library-public-cases.json api/cases/library-read-add-cases.json api/cases/library-track-cases.json api/cases/library-podcast-cases.json api/cases/library/iphone-library-current.json api/cases/library/iphone-library-before-2026-12-07.json api/cases/library/iphone-follows.json api/cases/player/queue/iphone-queue.json api/cases/player/queue/iphone-queue-no-context-title.json api/cases/library/iphone-playlists-current.json api/cases/library/iphone-library-private.json api/cases/download/track-actions-cases.json api/cases/push-cases.json api/cases/push-registration-cases.json api/cases/player-line-cases.json api/cases/boost/status-text-cases.json api/cases/player/stream-start-error-cases.json moodbar/cases/audio/tones-cbr.mp3 moodbar/cases/audio/tones-vbr.mp3 moodbar/cases/audio/tones-moov-last.m4a"
notice_files="ffi/notices/THIRD-PARTY-NOTICES.txt LICENSE LICENSE-EXCEPTION"
if [ -f "$stamp" ] && [ "$(cat "$stamp")" = "$commit $config_hash $RUSTFLAGS $case_files $notice_files" ]; then
    echo "musicindex-ffi at $commit is already built."
    exit 0
fi

# Extract the revision into a clean folder. tar -m gives each file the current time, so cargo builds the new
# revision. The cargo target folder stays, so the dependencies do not build again.
src="$work/src"
rm -rf "$src"
mkdir -p "$src"
git -C "$lib" archive "$commit" | tar -x -m -C "$src"
export CARGO_TARGET_DIR="$work/target"

jni="$work/jniLibs"
rm -rf "$jni"
# Android: only the shared library. Thus no static library links.
(cd "$src" && cargo "+$toolchain" ndk -t arm64-v8a -t x86_64 -P "$min_api" -o "$jni" \
    rustc --locked --release -p musicindex-ffi --lib --crate-type cdylib)
# Linux: the host shared library for the JVM unit tests.
(cd "$src" && cargo "+$toolchain" rustc --locked --release -p musicindex-ffi --lib --crate-type cdylib)
(cd "$src" && cargo "+$toolchain" build --locked --release -p musicindex-ffi --features bindgen --bin uniffi-bindgen)

host_lib="$CARGO_TARGET_DIR/release/libmusicindex_ffi.so"
gen="$work/gen"
rm -rf "$gen"
# uniffi-bindgen reads cargo metadata, so it runs in the source folder.
(cd "$src" && "$CARGO_TARGET_DIR/release/uniffi-bindgen" generate --library "$host_lib" --language kotlin --no-format \
    --config "$config" --out-dir "$gen")

for abi in arm64-v8a x86_64; do
    [ -f "$jni/$abi/libmusicindex_ffi.so" ] || fail "ADR 0001 R-ANDROID-5: cargo-ndk wrote no \
$jni/$abi/libmusicindex_ffi.so. Read the cargo output above."
done
rm -rf "$out"
mkdir -p "$out/host" "$out/cases"
cp -R "$jni" "$out/jniLibs"
cp "$host_lib" "$out/host/"
cp -R "$gen" "$out/kotlin"
for case_file in $case_files; do
    cp "$src/$case_file" "$out/cases/"
done
mkdir -p "$out/notices"
cp "$src/ffi/notices/THIRD-PARTY-NOTICES.txt" "$out/notices/"
cp "$src/LICENSE" "$out/notices/musicindex-lib-LICENSE"
cp "$src/LICENSE-EXCEPTION" "$out/notices/musicindex-lib-LICENSE-EXCEPTION"
echo "$commit $config_hash $RUSTFLAGS $case_files $notice_files" > "$stamp"
echo "==> $out (musicindex-lib $commit)"
