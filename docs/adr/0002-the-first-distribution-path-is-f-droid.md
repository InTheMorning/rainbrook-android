# ADR 0002: The First Distribution Path Is F-Droid

- Status: Accepted on 2026-12-07. The operator selected F-Droid as the first distribution path. No test enforces
  each rule, so this record stays current.
- Date: 2026-12-07
- Owner: operator
- Bar: opposite choice by mistake. An agent can add one dependency on Google Play Services or Firebase
  and stop the inclusion of the app in F-Droid.
- Revised: 2026-12-10. The list of dependencies in §Consequences names the libraries of the cover loader.
- Revised: 2026-12-15. The operator selected the F-Droid key (R-FDROID-4). Task fdroid-001 closed open items 2 and 4.
- Revised: 2026-12-24. The operator selected a tester APK with a developer key (R-FDROID-1 and R-FDROID-4).
- Revised: 2026-12-25. The operator selected a public page for the tester APK (R-FDROID-1 items 2 and 3).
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

1. The first public release of the app is on F-Droid.
2. Before that release, the page `https://rainbrook.org/` gives the latest tester APK to the public. The page shows the
   words "Tester version". The tester APK is not the release of item 1. musicindex ADR 0168 owns the page, its
   addresses and the publish step. Operator choice of 2026-12-25.
3. Google Play and each other public source of an APK, for example GitHub, are not in the scope of this record. A
   subsequent decision can add them.

### R-FDROID-2: No proprietary dependency

The app has no proprietary library and no proprietary build tool. This includes Google Play Services, Firebase,
Crashlytics, and each proprietary analytics, advertising or tracking SDK. Each library comes from a trusted Maven
repository, for example Maven Central or the Google Maven repository, or the build makes it from source.

### R-FDROID-3: The release builds from published source

A release APK builds from two published sources: this repository, and musicindex-lib at the revision in
`scripts/build-musicindex-ffi.sh`. Git holds no built library (ADR 0001 R-ANDROID-8 item 3).

### R-FDROID-4: The signing keys

1. A developer key of the operator signs each tester APK. Operator choice of 2026-12-24.
2. The operator makes the key and keeps it on the host, outside each repository. Git holds no key and no password.
   An agent does not read the key or the password.
3. `scripts/build-tester-apk.sh` makes the tester APK. Gradle makes the unsigned APK and has no signing
   configuration. `apksigner` asks for the password in the terminal. Gradle keeps build inputs in its caches in the
   repository folder, and agents can read that folder. Thus Gradle does not get the password.
4. The F-Droid recipe also builds the unsigned APK. F-Droid signs that APK with its own key. Operator choice of
   2026-12-15. Open item 5 can change this rule before the first F-Droid release.

Android refuses an update that has a different key. If F-Droid signs with its own key, each tester must remove the
tester APK before the install from F-Droid. The removal deletes the Library and the settings of the app. If the
operator loses the developer key, each tester must do the same for the next tester APK.

### Durable And Situational Rules

Each rule of this record is situational. Each rule follows from the selection of F-Droid on 2026-12-07.

## How This Decision Is Checked

Manual. The last review of each diff examines each new dependency in `gradle/libs.versions.toml` and
`app/build.gradle.kts` against R-FDROID-2. No test checks it, because no incident broke it.

`scripts/build-tester-apk.sh` stops when the keystore is in the repository. It also stops when a tracked file has a
change that is not in a commit. The last review of each diff makes sure that `app/build.gradle.kts` has no
`signingConfigs` block (R-FDROID-4 item 3). No test checks it, because no incident broke it.

The F-Droid build server is the full check of R-FDROID-2 and R-FDROID-3. It runs after the recipe is in fdroiddata.

## What This Record Leaves Open

1. Closed on 2026-12-15. R-FDROID-4 gives the signing keys.
2. Closed on 2026-12-15. Task fdroid-001 wrote the draft recipe in `scripts/fdroid/`. The recipe gets
   musicindex-lib as a srclib, installs Rust 1.99.1 and cargo-ndk when they are missing, and builds the native
   library in the `build` phase.
3. The anti-feature `NonFreeNet`. F-Droid applies it to an app that "promotes or depends entirely on a non-free
   network service". The app depends on `api.musicindex.org`. The label depends on the license of that service. The
   fdroiddata review decides it.
4. Closed on 2026-12-15. The source scan of `fdroid build` removes `gradle/wrapper/gradle-wrapper.jar` from its
   source copy and does not stop the build (task fdroid-001 §Result).
5. The key of the F-Droid release. A reproducible build lets F-Droid publish the APK with the signature of the
   developer key. Testers can then update from F-Droid and keep their data. The F-Droid reviewer asked for this path
   (`docs/plans/fdroid-compliance-plan.md`, decision D1). It needs a proof that two machines build the same APK.

## Alternatives Considered

### Google Play first

Google Play reaches more users. It needs a developer account, the Play Console and a signing key before the first
release. The operator selected F-Droid to start.

### A direct APK first

A direct APK needs no catalog review. Users then receive no automatic update, and each user must give permission
for installs from an unknown source. The tester APK of R-FDROID-1 item 2 has these limits. Thus the
page calls it a tester version, and F-Droid stays the path of the first release.

### A debug APK for testers

A debug APK needs no new key. It has no code optimization, and its debug key is different on each machine. The
operator selected the developer key on 2026-12-24.

### The key in the Gradle build

A Gradle signing configuration reads the password from a file or from the environment. The password can then stay in
a file or in a Gradle cache. `apksigner` gives the same signature with no stored password.

## Consequences

- The app uses these dependencies: AndroidX, Compose, Media3, JNA, Coil, OkHttp and Okio. Each is free software from
  the Google Maven repository or Maven Central.
- A feature that needs a Google service, for example Google Cast or push messages through Firebase, needs a free
  replacement or a subsequent decision.
