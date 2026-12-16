# Task fdroid-001: Prepare A Test Build For F-Droid

Date: 2026-12-15. The owner is ADR 0002 (the first distribution path is F-Droid), with R-FDROID-2 and R-FDROID-3.
ADR 0001 R-ANDROID-3 gives the application ID, and R-ANDROID-5 gives the ABIs.

Status: done on 2026-12-15.

Terms:

- **fdroiddata** is the F-Droid repository that holds the build recipe of each app. It is an established term.
- A **srclib** is a second source repository that a recipe gets and builds with the app. It is an established
  F-Droid term.
- **fdroidserver** is the F-Droid build tool. `fdroid build` runs a recipe, and `fdroid lint` checks a recipe. It is
  an established term.
- The **dependency metadata block** is an encrypted list of the dependencies. The Android Gradle plugin puts it in
  the signing block of an APK. F-Droid does not accept it. It is an established term.

## Goal

1. The release APK has no dependency metadata block.
2. The repository has the store text and the icon in the fastlane folder. F-Droid reads them from that folder.
3. The repository has a draft recipe for fdroiddata and a draft srclib file for musicindex-lib.
4. A script runs the draft recipe on this machine with fdroidserver in its local mode, and the build passes.

These items are not in this task:

- The signing key (ADR 0002 open item 1). F-Droid signs a test build with its own key.
- The git tag of the release. The operator makes each tag.
- The merge request to fdroiddata. The operator sends it after the local build passes.
- The F-Droid server build in its container. This machine has no Docker daemon. Thus the local build does not
  prove that the F-Droid server has AGP 9.5.3, Gradle 9.9.3, build-tools 37.0.0 and NDK 30.
- Screenshots for the store. A subsequent task adds them from the emulator.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Native library build | reuse | scripts/build-musicindex-ffi.sh | The recipe runs this script with `MUSICINDEX_LIB` set to the srclib folder. The script needs the host library for `uniffi-bindgen`, so it needs no change. |
| Release dependency report | reuse | app/build.gradle.kts | `writeReleaseDependencies` gives the list of the release libraries for the review of R-FDROID-2. |
| App icon source | reuse | /home/citizen/build/musicindex-research/research_notes/ui-design/rainbrook-logo/rainbrook-icon-square.svg | ADR 0001 closed item 2 names this mark. `rsvg-convert` makes the 512 px PNG. |
| F-Droid recipe | new | scripts/fdroid/org.rainbrook.rainbrook.yml | Searched this repository, `~/build/musicindex-lib` and `~/build/xcode/rainbrook`. No repository of the suite has an F-Droid recipe. |
| Local F-Droid build script | new | scripts/fdroid-test-build.sh | Searched `scripts/` of this repository and `~/build/musicindex-lib`. No script runs fdroidserver. |

## Steps

### Step 1: The dependency metadata block

Add this block to `android` in `app/build.gradle.kts`, with a comment that names ADR 0002 R-FDROID-2:

```kotlin
dependenciesInfo {
    includeInApk = false
    includeInBundle = false
}
```

### Step 2: The store text and the icon

Make these files. Use the text exactly as it is here.

`fastlane/metadata/android/en-US/title.txt`:

```text
Rainbrook
```

`fastlane/metadata/android/en-US/short_description.txt` (80 characters or fewer):

```text
Listen to independent music and live radio, and boost the artists with sats
```

`fastlane/metadata/android/en-US/full_description.txt`:

```text
Rainbrook plays music from open music feeds and live radio stations.

* Search the musicindex.org catalog of independent music.
* Keep releases, artists and playlists in your library.
* Listen to live stations and live shows.
* Connect a Lightning wallet with Nostr Wallet Connect.
* Send a boost to the artists of a song. Each recipient gets the share that the feed gives.
* Turn on auto-boost to pay a small amount for each song that you hear, with a daily limit.

Rainbrook reads its catalog from api.musicindex.org.
```

`fastlane/metadata/android/en-US/changelogs/1.txt`:

```text
First test release.
```

`fastlane/metadata/android/en-US/images/icon.png`: a 512 × 512 PNG from the icon source in §Base components.
Use `rsvg-convert -w 512 -h 512`.

### Step 3: The draft recipe and the srclib file

Write `scripts/fdroid/org.rainbrook.rainbrook.yml` in the fdroiddata format. It has these values:

- `Categories`: `Multimedia`. `License`: `AGPL-3.0-only`. `AutoName`: `Rainbrook`.
- `SourceCode`, `IssueTracker` and `Repo` give `https://github.com/InTheMorning/rainbrook-android`. `RepoType`: `git`.
- One build: `versionName` `0.1.0`, `versionCode` `1`, `commit` `v0.1.0`, `subdir` `app`, `gradle` `yes`.
- `srclibs`: `musicindex-lib@91002a4fe49644d964c90310cbadbea2c626baaf`. This is the revision of
  `scripts/build-musicindex-ffi.sh`.
- `ndk`: `30.0.16248370`.
- `sudo` or `prebuild`: install Rust 1.99.1 through rustup, with the targets `aarch64-linux-android` and
  `x86_64-linux-android`, and `cargo install cargo-ndk --version 4.1.2 --locked`.
- `prebuild`: run `scripts/build-musicindex-ffi.sh` with `MUSICINDEX_LIB=$$musicindex-lib$$` and
  `ANDROID_NDK_HOME=$$NDK$$`.
- `AutoUpdateMode: Version`, `UpdateCheckMode: Tags`, `CurrentVersion: 0.1.0`, `CurrentVersionCode: 1`.

Write `scripts/fdroid/srclibs/musicindex-lib.yml` with `RepoType: git` and
`Repo: https://github.com/InTheMorning/musicindex-lib`.

Read the format in the fdroidserver package (`fdroidserver/metadata.py` and the `fdroid lint` rules) before you
write the files. Do not use a field that `fdroid lint` does not know.

### Step 4: The local build script

Write `scripts/fdroid-test-build.sh`. It does these steps:

1. It makes a Python virtual environment in `build/fdroid/venv` and installs `fdroidserver==2.4.6` in it.
2. It makes a data folder in `build/fdroid/data` with `config.yml`, `metadata/` and `srclibs/`. `config.yml` names
   the SDK in `ANDROID_HOME`.
3. It copies the two recipe files into the data folder. In the copies only, `Repo` names the local checkouts:
   this repository and `MUSICINDEX_LIB` (default `../musicindex-lib`). Thus the test builds commits that are not
   pushed. The `commit` of the copy is the `HEAD` of this repository.
4. It runs `fdroid lint org.rainbrook.rainbrook`, then `fdroid build -v -l org.rainbrook.rainbrook:1`, in the data
   folder. Read `fdroid build --help` for the flag of a local build on the host. Do not use `--server`.
5. It runs `fdroid scanner` on the source and on the unsigned APK, if fdroidserver 2.4.6 can scan an APK.

Each error message names ADR 0002 and the fix, in the style of `scripts/build-musicindex-ffi.sh`.

## Acceptance criteria

### Mechanical

1. `scripts/check.sh` passes in the gate tree.
2. `fdroid lint org.rainbrook.rainbrook` gives no error on the draft recipe.
3. `scripts/fdroid-test-build.sh` ends with exit code 0 and writes an unsigned APK of version code 1.
4. `fdroid scanner` reports no problem in the source. If it reports `gradle-wrapper.jar`, record the text of the
   report in §Result. Do not delete the file (ADR 0002 open item 4).
5. The unsigned APK has no dependency metadata block. Check it with the scanner of step 4 item 5. If the scanner
   cannot check an APK, use `apksigner verify -v --print-certs` or the block check of fdroidserver, and record the
   command in §Result.
6. The release dependency report has the same libraries as before this task.

### Visual

1. The operator reads the store text and the icon, and accepts them.

## Checks

```bash
cd build/gate-tree && MUSICINDEX_LIB=$HOME/build/musicindex-lib MUSICINDEX_ASSETS=$HOME/build/musicindex-assets \
  env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh
./gradlew --stop
scripts/fdroid-test-build.sh
```

## Rules For The Delegate

- Write each comment and each document in Simplified Technical English. The skill is
  `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree and report it. The main session reviews the diff, runs the
  checks and commits.
- Do not change files in `~/build/musicindex-lib`.
- Put files of more than 100 MB in `build/`, not in `/tmp`. Delete your temporary files. Run `./gradlew --stop`
  after each build. Run one build at a time.
- Stop and report when a step needs a design choice that this file does not give.

## Open Points

1. ADR 0002 open item 1: the signing key.
2. ADR 0002 open item 3: the anti-feature `NonFreeNet`. The draft recipe has no `AntiFeatures` field. The fdroiddata
   review decides it.
3. ADR 0002 open item 4: `gradle/wrapper/gradle-wrapper.jar`.

## Choices

1. Task writer choice: the recipe is in `scripts/fdroid/`, because the test script reads it and it is not a document.
2. Task writer choice: the test build runs on the host, because this machine has no Docker daemon.

## Result

Status: done.

ChatGPT (`gpt-6.1-sol`, effort `medium`) wrote the files of steps 1 to 4. The main session made these corrections:

1. `IssueTracker` ends in `/issues`, because `fdroid lint` requires it.
2. The recipe builds the native library in `build` and not in `prebuild`. The F-Droid source scan runs after
   `prebuild`, and the built libraries would stop it.
3. The recipe installs rustup, Rust 1.99.1 and cargo-ndk only when they are not installed. Thus the same recipe
   operates on the F-Droid server and on a host with these tools.
4. The test script clones the source into `build/org.rainbrook.rainbrook` before `fdroid build`. fdroidserver 2.4.6
   reads the commit date of that folder before it clones the source, and stops with a `TypeError` without it.
5. The test script sets `gradle` to the wrapper of this checkout. The PyPI package of fdroidserver has no
   `gradlew-fdroid`, and `fdroid build` removes the wrapper of the source copy.
6. The test script sets `cachedir` to `build/fdroid/cache`, and runs Gradle with the in-process Kotlin compiler.
   The sandbox of this machine makes the home cache folder read-only and stops the Kotlin daemon.

The results of the acceptance criteria:

1. Mechanical 1: `scripts/check.sh` passed with the change of step 1.
2. Mechanical 2: `fdroid lint org.rainbrook.rainbrook` gave no error.
3. Mechanical 3: `scripts/fdroid-test-build.sh` ended with exit code 0. It built
   `build/fdroid/data/unsigned/org.rainbrook.rainbrook_1.apk` from commit `e67ce0a`, with version code 1, version
   name 0.1.0 and minimum SDK 26. The APK has the ABIs `arm64-v8a` and `x86_64` only.
4. Mechanical 4: the source scan of `fdroid build` gave no problem. It removed `gradle/wrapper/gradle-wrapper.jar`
   from its source copy with the message "Removing gradle-wrapper.jar at gradle/wrapper/gradle-wrapper.jar". Thus
   the file does not stop the build.
5. Mechanical 5: `fdroid scanner --exit-code` on the APK ran the check "Scanning APK for extra signing blocks" and
   the check for known non-free classes. Both gave no problem.
6. Mechanical 6: step 1 changes no dependency. The release dependency report has the same libraries.
7. Visual 1: met. The operator accepted the store text and the icon on 2026-12-15.

The local build does not prove that the F-Droid server has AGP 9.5.3, Gradle 9.9.3, build-tools 37.0.0 and NDK 30.
The server build after the merge request to fdroiddata gives that proof.

The operator changed the application ID to `org.musicindex.rainbrook` on 2026-12-15 (ADR 0001 R-ANDROID-3). The
recipe file is now `scripts/fdroid/org.musicindex.rainbrook.yml`. The test build ran again from commit `587eeab`:
`fdroid lint`, the source scan, the build and the APK scan passed. `aapt2 dump badging` of
`build/fdroid/data/unsigned/org.musicindex.rainbrook_1.apk` shows `package: name='org.musicindex.rainbrook'`,
version code 1.

The operator put the recipe and the srclib file on the branch `rainbrook` of the fork
`https://gitlab.com/InTheMorning/fdroiddata` on 2026-12-16. The first fdroiddata pipeline (3206770794) failed. The
main session made these corrections in the fork and in `scripts/fdroid/`:

1. The srclib file is at `srclibs/musicindex-lib.yml`. The first commit put it in the top folder, and
   `fdroid build` stopped with "srclib musicindex-lib not found".
2. The srclib `Repo` has no `.git` suffix. GitHub redirected the `.git` URL with HTTP 301, and the job
   `git redirect` failed. That job passed after the correction.
3. The recipe has the layout that `fdroid rewritemeta` writes, with a line break at the end of the file. The job
   `fdroid rewritemeta` failed on the earlier layout.
4. The recipe installs `build-essential` in a `sudo` block. The build server has no C compiler, and the build of
   cargo-ndk stopped with "linker `cc` not found". The local build did not find this, because the host has a C
   compiler.
5. The build command sets `RUSTUP_TOOLCHAIN=1.99.1`. The server has no default Rust toolchain, and
   `scripts/build-musicindex-ffi.sh` ran `cargo ndk --version` with no toolchain. The script stopped with "cargo-ndk
   is not installed". The script now runs `cargo "+$toolchain" ndk --version`. The tag `v0.1.0` does not have that
   change, so the recipe sets the toolchain.
6. The recipe installs rustup from the Debian package in the `sudo` block, and not with `curl` and `sh`. Accepted
   Rust recipes in fdroiddata, for example `com.b44t.messenger`, do the same.
7. The recipe names the full commit `22043b9f73085115bf5d8ad40a9d812267a1a129` and not the tag `v0.1.0`, because
   a tag can move.

Pipeline 3207084411 of the fork branch passed all nine jobs with these corrections, on 2026-12-16.

Operator choice of 2026-12-16: the recipe has `AuthorName: HeyCitizen` and the categories `Online Media Player`,
`Podcast` and `Radio`. The fdroiddata template asks to avoid the wide category `Multimedia`. The issue
tracker is the only contact. Pipeline 3207192137 of the fork branch passed with this change.

The operator opened the merge request `https://gitlab.com/fdroid/fdroiddata/-/merge_requests/62632` on 2026-12-16.
The F-Droid reviewers decide the open points: the exception to the 6 months rule, `NonFreeNet`, the srclib, and the
ABI split.
