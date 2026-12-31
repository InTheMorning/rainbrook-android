# ADR 0001: The Repository, The Application ID And The SDK Levels

- Status: Accepted on 2026-12-06. The operator made the choices of R-ANDROID-1 to R-ANDROID-3. The orchestrator
  session relayed them in the start brief. This session selected R-ANDROID-4 to R-ANDROID-8 from the recommendation
  of the brief. No test enforces each rule, so this record stays current.
- Date: 2026-12-06
- Revised: 2026-12-06. R-ANDROID-8 and the binding step of R-ANDROID-7 came with the Kotlin binding.
- Revised: 2026-12-07. The operator closed open item 2, the app icon. ADR 0002 closed open item 1.
- Revised: 2026-12-15. Operator choice: the application ID is `org.musicindex.rainbrook` (R-ANDROID-3). The Kotlin
  package stays `org.rainbrook.rainbrook`.
- Revised: 2026-12-31. The orchestrator session selected item 4 of R-ANDROID-7, the compile of the `androidTest` code.
- Changed by: [ADR 0003](archive/0003-the-navigation-the-player-and-the-back-behavior.md)
- Changed by: [ADR 0013](0013-the-tabs-the-library-the-player-and-the-back-behavior.md), [ADR 0004](archive/0004-design-b-the-tabs-the-library-and-the-back-behavior.md)
  made the change first, and ADR 0013 restates it.
- Owner: operator
- Bar: difficult to change. Google Play does not let a developer change the application ID after the first release.
  A higher minimum Android version removes the app from the devices of existing users.
- Uses: musicindex ADR 0116 R-APPLICENSE-2 for the license, and musicindex ADR 0117 for the Rust crates and the
  platform layer.
- Source: `research_notes/client-apps/rainbrook-android-start-brief.md` in `~/build/musicindex-research` at commit
  `ad29697`, sections "Operator Choices" and "Commit 1: The Repository Skeleton".

## Terms

- The **application ID** is the name that identifies an Android app on a device and in an app store. It is an
  established term.
- An **API level** is the number of one Android platform version. API 26 is Android 8.0. It is an established term.
- An **ABI** is the machine interface of a native library, for example `arm64-v8a`. It is an established term.
- **Media3** is the Jetpack library for media playback and media sessions on Android. It is an established term.

## Context

Rainbrook is a streaming and music client for iPhone at `~/build/xcode/rainbrook`. The operator wants the same app
for Android. musicindex ADR 0117 puts the shared client logic in the Rust crates of musicindex-lib. Each app keeps
its own platform layer (R-CORE-4) and calls the crates through a UniFFI binding (R-CORE-2 item 3).

## Decision

### R-ANDROID-1: The repository

The Android app has its own repository, `InTheMorning/rainbrook-android`, at `~/build/rainbrook-android`.

### R-ANDROID-2: The name

The display name of the app is Rainbrook, the same as the iPhone app (Rainbrook ADR 0029 Decision 1).

### R-ANDROID-3: The application ID

1. The application ID is `org.musicindex.rainbrook`. Operator choice of 2026-12-15, before the first release.
2. The Kotlin package and the Gradle `namespace` are `org.rainbrook.rainbrook`. Android lets them differ from the
   application ID, and a package rename changes each source file for no result that a user sees.
3. The operator owns the domains `musicindex.org` and `rainbrook.org`.
4. The ID uses only lower case. The iPhone bundle ID `org.rainbrook.Rainbrook` has an upper case letter, and the
   Android convention for a package name is lower case.
5. Android treats a different application ID as a different app. Thus a change of the ID after the first release
   makes each user install the app again, and needs a subsequent decision.

### R-ANDROID-4: The SDK levels

1. The minimum API level is 26 (Android 8.0).
2. The target API level is 37. The app compiles against the platform `android-37.2`.
3. The build uses the build tools 37.0.0 and the NDK r30 (`30.0.16248370`).

The brief recommends API 26. Media3 1.11.1 and the Compose BOM 2026.12.00 build with it. A higher level is
difficult to change after a release, because it removes the app from the devices of existing users.

### R-ANDROID-5: The ABIs

1. The APK has the native libraries for `arm64-v8a`, for phones, and for `x86_64`, for the emulator.
2. The APK has no `armeabi-v7a` or `x86` library.

### R-ANDROID-6: The build

1. The build uses the Gradle wrapper, the Kotlin DSL and the version catalog `gradle/libs.versions.toml`.
2. The app uses Kotlin, Jetpack Compose and Media3. It does not use Dioxus (musicindex ADR 0117, "Dioxus for the
   Android client app").
3. A Media3 `MediaLibraryService` owns the player (ADR 0016 R-RESUME-2). Thus the playback continues when
   the screen is locked, and the lock screen shows the controls of the media session.

### R-ANDROID-7: The gate

1. `scripts/check.sh` is the gate. It must pass before each commit.
2. It runs the ADR link check of the `project-baseline` skill with `--bar-from 0001`. Then it runs
   `scripts/build-musicindex-ffi.sh`, the Gradle build, the unit tests and Android lint.
3. Lint stops the gate on each warning.
4. The gate compiles the `androidTest` code, but it does not run these tests, because they need an emulator. On
   2026-12-31, a changed parameter stopped the compile of `AccessibilityAuditTest`, and the gate did not find it.

### R-ANDROID-8: The binding build

1. `scripts/build-musicindex-ffi.sh` builds `musicindex-ffi` from one musicindex-lib revision with `git archive`.
   The script sets the revision in one line. A change in the musicindex-lib checkout does not change the build.
2. The script uses the Rust toolchain 1.99.1, the same as Rainbrook. The toolchain 1.93.1 of musicindex-lib has no
   Android targets on 2026-12-06.
3. The script writes `vendor/musicindex-ffi/`, which Git ignores. Git holds no generated Kotlin file and no library.
4. The generated Kotlin code calls the library through JNA. The APK uses the JNA AAR, and the JVM tests use the JNA
   JAR with the host library.
5. A JVM unit test runs each case of `value/cases/amounts.json` of the same revision through the binding.

### Durable And Situational Rules

Each rule of this record is situational. Each rule gives one choice of 2026-12-06.

## How This Decision Is Checked

Mechanical:

- R-ANDROID-3: `aapt2 dump badging` of the APK shows `package: name='org.musicindex.rainbrook'`. Task fdroid-001
  §Result records the check. No gate step checks it, because no incident broke it.
- R-ANDROID-4 and R-ANDROID-6: `scripts/check.sh` builds the app with these values.
- R-ANDROID-5: `unzip -l` of the debug APK shows `lib/arm64-v8a/` and `lib/x86_64/`. The report of the binding
  commit gives the result.
- R-ANDROID-8 item 5: `AmountCasesTest` in `scripts/check.sh`. When a case differs, its message names that case.

Visual. A person must examine these items. Each item stays open until a person completes the check:

1. In the emulator, the app plays the stream, also when the screen is locked.
2. The lock screen shows the play and stop controls.
3. The debug line on the **Diagnostics** screen of Settings shows the same numbers as the Rainbrook probe:
   `95000 50000 | 812250 42750` (ADR 0013 R-NAV-7 item 3).

Result: the operator completed the three checks on the host emulator on 2026-12-07, with the debug APK of commit
98123bd. Each check passed.

ADR 0013 R-NAV-7 item 3 removed the debug line on 2026-12-18, so visual item 3 has no subject now.
`AmountCasesTest` keeps the check of the same case.

## What This Record Leaves Open

1. Closed on 2026-12-07. The first distribution path is F-Droid (ADR 0002).
2. Closed on 2026-12-07. Operator choice: the app icon is the same as the iPhone icon, concept A, "Rainfall"
   (Rainbrook ADR 0029 Decision 6). `res/mipmap-anydpi/ic_launcher.xml` is an adaptive icon with the Ink background
   and the mark of `rainbrook-icon-square.svg` as a vector foreground and a monochrome layer.
3. The signing key of a release build. ADR 0002 §What This Record Leaves Open item 1 now owns it.

## Alternatives Considered

### The application ID `org.rainbrook.Rainbrook`

This is the iPhone bundle ID. Android accepts upper case, but the convention is lower case, and the ID cannot change
after the first release.

### The minimum API level 24

More devices with an earlier Android version can then install the app. The notification channels of a media
session then must have a version branch, because Android adds them in API 26. The brief did not recommend this level.

## Consequences

- The app has no Rust code and no binding crate. `scripts/build-musicindex-ffi.sh` builds `musicindex-ffi` of
  musicindex-lib (musicindex ADR 0117 R-CORE-3 item 3).
- `LICENSE` and `LICENSE-EXCEPTION` have the same bytes as the files of musicindex-lib (musicindex ADR 0116
  R-APPLICENSE-2).
