# ADR 0002: The First Distribution Path Is F-Droid

- Status: Accepted on 2026-12-07. The operator selected F-Droid as the first distribution path. No test enforces
  each rule, so this record stays current.
- Date: 2026-12-07
- Owner: operator
- Bar: opposite choice by mistake. An agent can add one dependency on Google Play Services or Firebase
  and stop the inclusion of the app in F-Droid.
- Revised: 2026-12-10. The list of dependencies in §Consequences names the libraries of the cover loader.
- Closes: ADR 0001 §What This Record Leaves Open, item 1.
- Source: the F-Droid pages `https://f-droid.org/docs/Inclusion_Policy/`, `https://f-droid.org/docs/Anti-Features/`
  and `https://f-droid.org/docs/Reproducible_Builds/`, read on 2026-12-07.

## Terms

- **F-Droid** is a catalog of free and open source Android apps. The F-Droid server builds each app from its
  published source. It is an established term.
- **fdroiddata** is the F-Droid repository that holds the build recipe of each app. It is an established term.
- A **srclib** is a second source repository that an F-Droid build recipe gets and builds with the app. It is an
  established F-Droid term.
- An **anti-feature** is a warning label that F-Droid shows on an app, for example `NonFreeNet`. It is an
  established F-Droid term.

## Context

ADR 0001 left the distribution path open: Google Play, F-Droid or a direct APK. The operator selected F-Droid to
start. The app uses AGPL-3.0-only with the app store permission in `LICENSE-EXCEPTION` (musicindex ADR 0116
R-APPLICENSE-2). `scripts/build-musicindex-ffi.sh` builds the native library from the source of musicindex-lib, and
Git holds no built library (ADR 0001 R-ANDROID-8 item 3).

The F-Droid Inclusion Policy gives these requirements:

- "The implementation of proprietary tracking or advertising libraries and analytics tools such as Google Play
  Services and Firebase and Crashlytics and proprietary ad/tracking SDKs are strictly forbidden in all
  applications."
- "The use of proprietary build tools are strictly forbidden, including Oracle's JDK and some pre-release
  toolchains."
- "Library dependencies must be built from source or provided in a trusted Maven repo."

## Decision

### R-FDROID-1: The first distribution path

The first public release of the app is on F-Droid. Google Play and a direct APK are not in the scope of this
record. A subsequent decision can add them.

### R-FDROID-2: No proprietary dependency

The app has no proprietary library and no proprietary build tool. This includes Google Play Services, Firebase,
Crashlytics, and each proprietary analytics, advertising or tracking SDK. Each library comes from a trusted Maven
repository, for example Maven Central or the Google Maven repository, or the build makes it from source.

### R-FDROID-3: The release builds from published source

A release APK builds from two published sources: this repository, and musicindex-lib at the revision in
`scripts/build-musicindex-ffi.sh`. Git holds no built library (ADR 0001 R-ANDROID-8 item 3).

### Durable And Situational Rules

Each rule of this record is situational. Each rule follows from the selection of F-Droid on 2026-12-07.

## How This Decision Is Checked

Manual. The last review of each diff examines each new dependency in `gradle/libs.versions.toml` and
`app/build.gradle.kts` against R-FDROID-2. No test checks it, because no incident broke it.

The F-Droid build server is the full check of R-FDROID-2 and R-FDROID-3. It runs after the recipe is in fdroiddata.

## What This Record Leaves Open

1. The signing key of a release build. The operator selects it at a subsequent time, before the first release.
   - The F-Droid pages do not name the default key. For an APK with the signature of the developer, the
     Reproducible Builds page says "Publishing only takes place if there is a proper match".
   - Inference: F-Droid signs the app with its own key, unless the build is reproducible.
   - Android does not install an update with a different signature over the installed app. Thus a change from the
     F-Droid key to the developer key after the first release makes each user remove the app and install it again.
2. The build recipe in fdroiddata. A subsequent task writes it. Inference: the recipe gets musicindex-lib as a
   srclib and installs the Rust toolchain and cargo-ndk before the build.
3. The anti-feature `NonFreeNet`. F-Droid applies it to an app that "promotes or depends entirely on a non-free
   network service". The app depends on `api.musicindex.org`. The label depends on the license of that service. The
   fdroiddata review decides it.
4. The file `gradle/wrapper/gradle-wrapper.jar`. The three F-Droid pages do not give a rule for it.

## Alternatives Considered

### Google Play first

Google Play reaches more users. It needs a developer account, the Play Console and a signing key before the first
release. The operator selected F-Droid to start.

### A direct APK first

A direct APK needs no catalog review. Users then receive no automatic update, and each user must give permission
for installs from an unknown source.

## Consequences

- The app uses these dependencies: AndroidX, Compose, Media3, JNA, Coil, OkHttp and Okio. Each is free software from
  the Google Maven repository or Maven Central.
- A feature that needs a Google service, for example Google Cast or push messages through Firebase, needs a free
  replacement or a subsequent decision.
