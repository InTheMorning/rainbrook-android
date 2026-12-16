# Plan: F-Droid Compliance For Rainbrook For Android

- Date: 2026-12-16
- Status: advisory. This plan makes no binding rule. ADR 0002 owns the F-Droid rules. Each change of a rule needs
  a decision record first.
- Examined: Rainbrook for Android `adbcc99`, the merge request 62632 and its comments (read on 2026-12-16 through
  the public GitLab API), and the GitHub API for `InTheMorning/rainbrook-android`.
- Sources: ADR 0002, `docs/tasks/fdroid-task-001.md`, Rainbrook `docs/plans/app-store-submission-plan.md`, and
  musicindex-research `research_notes/client-apps/store-compliance-operator-actions.md`.
- Request: the operator asked on 2026-12-16 that both phone apps work toward store compliance.

## Terms

- **MR 62632** is the merge request that added the recipe of this app to fdroiddata.
- The **6 months rule** is an F-Droid inclusion rule. An app must be in active public maintenance for a minimum of
  6 months before inclusion. It is an established F-Droid term.
- A **reproducible build** is a build that gives the same APK bytes on each machine. F-Droid can then publish the
  APK with the signature of the developer. It is an established F-Droid term.
- An **ABI split** makes one APK for each processor type, with a different version code for each APK. It is an
  established Android term.
- "Inference" marks a statement that comes from this plan and not from a source.

## Summary

The F-Droid reviewer `licaon-kter` closed MR 62632 on 2026-12-16 at 12:54 UTC. The reason is the 6 months rule.
The reviewer did not accept the request for an exception. The reviewer wrote that the reasons in the request "are
just... the inclusion conditions" and are not exceptions.

GitHub gives `created_at` `2026-12-06T19:10:14Z` for the repository, and the first commit `5012bf4` has the same
date. Inference: a new merge request can start on 2027-06-06 or later.

The reviewer also asked for two things:

1. A reproducible build, so that F-Droid publishes the APK with the signature of the developer. This is the
   opposite of ADR 0002 R-FDROID-4. The reviewer wrote: "if you don't enable reproducible build then the apk will be
   signed with our key so you can't enable it later". Before the first inclusion, the operator can select each path.
2. Release APKs, signed with a release key (not the debug key), on GitHub until the inclusion.

Both requests change ADR 0002 (R-FDROID-1 and R-FDROID-4). The operator decides them (§Operator Decisions).

The other checks of this plan pass, or wait for one musicindex ADR from the `website` session.

## Checklist

Each item names the owner and the check. "Agent" means a session of this repository can do it. "Operator" means
that it needs a person or a decision. "Verified" means that this session examined the evidence on 2026-12-16.

### The Merge Request 62632

| ID | Item | Owner | Check | Status |
| --- | --- | --- | --- | --- |
| F1 | The 6 months rule. The repository is public since 2026-12-06. | Operator | Open a new merge request on 2027-06-06 or later. | open, waits for the date |
| F2 | The screenshots. The reviewer asked for `phoneScreenshots/`. | Agent | Verified: `fastlane/metadata/android/en-US/images/phoneScreenshots/` has `1.png` to `4.png` (commit `adbcc99`). | done |
| F3 | The signing path: F-Droid key (R-FDROID-4) or a reproducible build with the developer key. | Operator | Decision D1. | open |
| F4 | Signed release APKs on GitHub until the inclusion. This is a direct APK path, which R-FDROID-1 puts out of scope. | Operator | Decision D2. | open |
| F5 | `NonFreeNet`. | Operator | The fdroiddata review decides it (ADR 0002 open item 3). The evidence is in §Network Services. | evidence ready |
| F6 | The srclib. The fdroiddata checklist asks for a git submodule in place of a srclib. MR 62632 kept the srclib and offered a submodule. | Operator | Decision D3. A submodule changes ADR 0001 R-ANDROID-8, which pins the revision in `scripts/build-musicindex-ffi.sh`. | open |
| F7 | The ABI split. The APK is 37.5 MB with `arm64-v8a` and `x86_64` (MR 62632 text). `app/build.gradle.kts` has one `abiFilters` set and no `splits` block. | Operator | Decision D4. A version code scheme is difficult to change after the first release. | open |
| F8 | `gradle/wrapper/gradle-wrapper.jar`. | Agent | Verified in task fdroid-001: the source scan of `fdroid build` removes the file from its source copy and does not stop the build. The fdroiddata pipeline 3207192137 passed. | done |
| F9 | The recipe passes `fdroid lint` and the fdroiddata pipeline. | Agent | Task fdroid-001 §Result. A new merge request needs a new commit and a new pipeline. | done for `22043b9` |

### R-FDROID-2: No Proprietary Dependency

| ID | Item | Owner | Check | Status |
| --- | --- | --- | --- | --- |
| P1 | No proprietary library in the release dependency tree. | Agent | Verified. See the evidence below. | done |
| P2 | No dependency metadata block in the APK. | Agent | Verified in task fdroid-001: `dependenciesInfo` in `app/build.gradle.kts`, and the APK scan of `fdroid scanner` gave no problem. | done |
| P3 | No proprietary build tool. | Agent | The recipe uses the Debian `rustup` package, Rust 1.99.1, cargo-ndk 4.1.2, NDK 30 and the Gradle wrapper. The fdroiddata pipeline passed with them. | done |

The evidence for P1:

1. `./gradlew :app:writeReleaseDependencies` wrote `app/build/reports/release-dependencies.txt`. It has 151
   components of `releaseRuntimeClasspath`.
2. A search of the report for `gms`, `firebase`, `crashlytics`, `play-services`, `com.google.android.play`,
   `billing`, `admob` and `analytics` found no line.
3. The `com.google` components are `accompanist-drawablepainter`, `auto-value-annotations`, `jsr305`, `dagger`,
   `error_prone_annotations`, `failureaccess`, `guava`, `listenablefuture`, `j2objc-annotations` and ZXing `core`.
   Each is a free library from Maven Central or the Google Maven repository.
4. The POM file of each component in the Gradle cache gives a license. 145 POM files give Apache-2.0. One gives
   BSD-3-Clause or Apache-2.0. JNA gives Apache-2.0 or LGPL-2.1-or-later. `checker-qual` gives MIT. Five POM files
   give the license in a parent POM: `auto-value-annotations`, `failureaccess`, `guava`, `listenablefuture` and
   ZXing `core`. These projects publish under Apache-2.0 (inference from general knowledge, not from the parent
   POM files).

ADR 0002 §How This Decision Is Checked stays manual: the last review of each diff examines each new dependency.

### Network Services (For `NonFreeNet`)

F-Droid applies `NonFreeNet` to an app that "promotes or depends entirely on a non-free network service". These
are the services that the app sends requests to:

| Service | Evidence in the code | Server software |
| --- | --- | --- |
| `api.musicindex.org`: search, release pages, artist pages and live items | `NODE_BASE_URL` in `search/SearchModel.kt:26`, `page/ArtistNamePageModel.kt:30`, `page/FeedPageModel.kt:28`, `station/StationStore.kt:51` and `:55` | `stophammer` serves the host (`stophammer/docs/operations.md:635`). AGPL-3.0, public at `https://github.com/InTheMorning/stophammer` (HTTP 200 on 2026-12-16). |
| The live relay of a station | The relay address comes from the live item document or the `trackInfo` of a station. `PlaybackService` starts the relay client of the binding. | Inference: `musicindex-live-relay`. AGPL-3.0, public at `https://github.com/InTheMorning/musicindex-live-relay` (HTTP 200 on 2026-12-16). |
| The two default stations | `bastone.heycitizen.xyz` and `radio.heycitizen.xyz` in `station/StationStore.kt:50` and `:54` | Audio streams. The listener can remove them. |
| Feed hosts, cover hosts and stream hosts | The addresses come from the feeds and the stations that the listener selects. | Third-party hosts. |
| The Nostr relay of the wallet | The address comes from the NWC connection that the listener pastes or scans. | The selection of the listener. The app works with no wallet. |

Inference: `NonFreeNet` does not apply, because the software of each service of the operator is free and public.
The F-Droid reviewers make the decision.

### The License

| ID | Item | Owner | Check | Status |
| --- | --- | --- | --- | --- |
| L1 | The app license is AGPL-3.0-only. | Agent | Verified: `LICENSE` and `LICENSE-EXCEPTION` are in the top folder. GitHub reports `AGPL-3.0`. The recipe has `License: AGPL-3.0-only`. | done |
| L2 | The app store permission of `stophammer-parser` (operator action P1 of the research note). | Operator | F-Droid puts no restriction on users that AGPL section 10 forbids. Thus F-Droid needs no app store permission (inference of the research note). P1 blocks only the App Store and Google Play. | not needed for F-Droid |
| L3 | The source of each release is public at no charge. | Operator | Verified on 2026-12-16: `rainbrook-android`, `musicindex-lib` and `stophammer-parser` give HTTP 200 on GitHub. Push the exact commit of each release before the merge request. | open for each release |

### Items For Both Apps

These items wait for one musicindex ADR from the `website` session. This repository writes no ADR for them.

| ID | Item | Owner | Check | Status |
| --- | --- | --- | --- | --- |
| B1 | Third-party notices. The Gradle dependencies need their license texts (P1 evidence item 4: Apache-2.0, BSD-3-Clause, MIT and LGPL-2.1 choices). The `lib` session makes the notices file of the Rust crates. | Agent | The app shows one generated notices file. | waits for the musicindex ADR and the `lib` file |
| B2 | The **Source Code** and **Privacy Policy** rows in Settings. | Agent | The rows open the source URL and the policy URL. | waits for the musicindex ADR |
| B3 | The boost disclosure near the **Boost message**, **From** and **App name** fields: the recipients receive this text. | Agent | The disclosure shows on the Boosts screen. | waits for the musicindex ADR |
| B4 | The privacy policy page. | Operator | Decision D4 of the research note (server logs), then text T1. | waits for D4 |

### Permissions

The release manifest of the build of 2026-12-16 07:41 has these permissions. `app/src/main/AndroidManifest.xml`
declares the first seven. The libraries add the last two.

| Permission | Reason | Evidence |
| --- | --- | --- |
| `INTERNET` | Search, pages, streams, covers, relays and wallet messages. | §Network Services |
| `FOREGROUND_SERVICE` | Playback and downloads continue with the app in the background. | `PlaybackService`, `DownloadWorker.getForegroundInfo` |
| `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | The service type of `PlaybackService`. | `android:foregroundServiceType="mediaPlayback"` |
| `FOREGROUND_SERVICE_DATA_SYNC` | The service type of the WorkManager service for downloads (ADR 0010). | `SystemForegroundService` with `dataSync` |
| `WAKE_LOCK` | The player keeps the CPU and Wi-Fi on during a stream. | `setWakeMode(C.WAKE_MODE_NETWORK)` in `PlaybackService.kt:319` |
| `ACCESS_NETWORK_STATE` | The network path of the limits and the download network type. | `registerDefaultNetworkCallback` in `PlaybackService.kt:298`, `restrictBackgroundStatus` in `DownloadWorker.kt:29` |
| `CAMERA` | Scan QR Code of the Wallet screen. The app asks for access only after a tap, and shows the button only with a camera. Both camera features have `required="false"`. | `SettingsScreens.kt:312` to `:348` |
| `RECEIVE_BOOT_COMPLETED` | WorkManager schedules its work again after a restart. | Added by `androidx.work` |
| `org.musicindex.rainbrook.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` | A signature permission of AndroidX for receivers that are not exported. | Added by `androidx.core` |

The app has no location, contacts, storage or microphone permission. F-Droid shows each permission on the app page.

### Human Checks Of Rainbrook ADR 0053

ADR 0053 is the pause limit and the offline drop limit. Research note item H2 asks for these checks on an Android
phone. The emulator walks of tasks limits-001 and limits-002 measured the logic. A person must make each check
below.

| ID | Check | Agent evidence | Status |
| --- | --- | --- | --- |
| H2.1 | VC1: the release of the stream at the pause limit. | limits-001: the release came 300.0 s after the pause, and the media session went from PAUSED to NONE. | open, needs a person |
| H2.2 | VC2: the chime stops 30 s into a drop. | limits-002: the chime stopped between 25 s and 30 s after the first sample. | open, needs a person |
| H2.3 | The chime in the start phase, and its toggle in Settings, Playback. | limits-002: `ChimeTest` and `QueueSettingsStoreTest`. | open, needs a person |
| H2.4 | The drop message in the full player. | limits-001: `PlaybackStateTest` shows that the state carries the message. The walk did not open the full player. | open, needs a person |

## Operator Decisions

- D1. **The signing path** (F3). There are two alternatives:
  - Alternative A keeps R-FDROID-4: F-Droid signs with its key. Then a developer key cannot replace that key on
    F-Droid.
  - Alternative B is a reproducible build with a developer key. F-Droid then publishes the APK of the developer. The
    same APK can go to GitHub, and to Google Play after a subsequent decision. Alternative B needs a key in safe
    storage and a proof that the Rust library builds bit for bit.

  Recommendation: B, because the reviewer asked for it. The wait of six months gives time for the proof.
  Alternative B needs a new decision that changes R-FDROID-4.
- D2. **APKs on GitHub before the inclusion** (F4). This adds a direct APK path. It needs D1 alternative B, because an
  APK with a developer key and an F-Droid APK cannot update each other. It needs a decision that changes
  R-FDROID-1.
- D3. **Srclib or submodule** (F6). A submodule lets F-Droid scan musicindex-lib and update it with no merge
  request. It changes ADR 0001 R-ANDROID-8.
- D4. **ABI split** (F7). One APK for each ABI makes each APK smaller. It needs a version code scheme, for example
  `versionCode * 10 + abi`.

## Next Steps

1. The operator answers D1 to D4. Each answer that changes ADR 0001 or ADR 0002 needs a decision record of this
   repository before the code changes.
2. The `website` session writes the musicindex ADR for B1 to B3. Then this repository does B1 to B3.
3. A person makes the checks H2.1 to H2.4 on a phone.
4. On 2027-06-06 or later, the operator opens a new merge request with a new release commit (F1, F9, L3).
