# ADR 0010: Downloads Run In WorkManager And The Rules Come From The Crate

- Status: accepted on 2026-12-12 by the orchestrator session for parity step 5. No test enforces each rule, so this
  record stays current.
- Date: 2026-12-12
- Owner: Rainbrook ADR 0044 items 25 to 33 own the download behavior, and they also bind this app. musicindex ADR
  0177 owns the download settings and replaces the items 27 and 32. musicindex ADR 0179 owns the state icon. This record owns only the platform part of this app: the background work, the file
  folder, the HTTP download, the setting store and the playback from a file.
- Bar: difficult to change. The files of each user stay in the folder of R-DOWNLOAD-3, and a change of the folder
  needs a move of each file. The work names of R-DOWNLOAD-2 stay in the WorkManager database across an update. An
  agent can also make the opposite choice by mistake: the Media3 `DownloadService` has its own queue, its own retry
  rule and its own requirements, thus a Kotlin copy of the lib queue.
- Revised: 2026-12-31. R-DOWNLOAD-1 item 2, R-DOWNLOAD-2 items 3, 6 and 7 and R-DOWNLOAD-5 item 1 follow musicindex
  ADR 0177. Task `docs/tasks/download-settings-task-001.md` gives the change.
- Uses: musicindex ADR 0117 R-CORE-1 and R-CORE-4, ADR 0121 R-IO-1 and R-IO-2, and ADR 0125 R-VIEW-1. Also
  musicindex ADR 0179 R-LIBRARY-2 and R-LIBRARY-3, and ADR 0174 R-NOTICE-2 item 7. In this app,
  [ADR 0006](0006-the-state-icons-come-from-material-symbols.md) and
  [ADR 0007](0007-a-removal-shows-the-undo-pill.md). The lib work is musicindex-lib `0158b91` (api task
  030). The Rainbrook iPhone file `Rainbrook/DownloadModel.swift` at `9336a97` is the example.

## Terms

- A **job** is the download of one track. The lib type is `DownloadJob`. It is a project term.
- A **task** is the platform work of one job. On this app, a task is one WorkManager work request. The work ID is
  the `task_id` of the lib events. It is a project term.
- The **download center** is the one object of the app that holds the lib `DownloadModel` and runs its effects. It
  is a project term.

## Context

Rainbrook for Android has no download code. The lib `DownloadModel` of `0158b91` holds the queue, the item states
and the file name rule. It also holds the stored forms of `queue.json` and `pending-deletions.json`, and the
selection of a file before the stream. It has no clock, no network and no file system (R-IO-1). The app gives each time, each file list, each
task ID and each HTTP result, and runs each effect.

The iPhone app uses a background `URLSession`. The system continues a download after the app stops, and it starts
the app again with the result. Android has no direct equivalent. The candidates are:

| Candidate | Good | Bad |
| --- | --- | --- |
| WorkManager | The system keeps each request across a stop of the process and a restart of the device. A request has an ID, tags, a network constraint and progress. | A worker that runs more than 10 minutes needs a foreground notification. |
| Media3 `DownloadService` | It is made for media files. | It has its own queue, retry rule and requirements. The app must then copy or disable the lib queue. |
| An own foreground service | Full control. | The download stops with the process. The app must write the restart and the network wait. |

## Decision

### R-DOWNLOAD-1: The download center

1. One download center for each process holds one lib `DownloadModel`. Each event goes to `update` under one lock,
   and the center runs the effects in their sequence. The center lives in the application, not in a screen.
2. At the start of the process, the app sends `ExplicitItems`, `Settings` and `Network`. When no activity shows, it then
   sends `AppPaused`. After that, it sends `Launch`, then `Recovered` with the WorkManager requests of R-DOWNLOAD-2
   item 4. Each later change of the settings or of the network goes to the model (musicindex ADR 0177 R-WIFI-2 item 1).
3. Each `now_ms` is `SystemClock.elapsedRealtime()`. `WakeAt` replaces the earlier wait of the center with a
   coroutine wait.
4. The screens read the item state, the tap, the word and the color role from the lib: `trackState`,
   `releaseState`, `libraryItemTap`, `libraryItemWord` and `libraryItemColorRole`. The app type
   `library/LibraryItemState.kt` goes out, and the app uses the binding type `LibraryItemState`.

### R-DOWNLOAD-2: The background work

1. A task is one `OneTimeWorkRequest`. Its ID is the `task_id`. Its tags are `download` and the track GUID.
2. `StartDownload` builds the request and sends `TaskStarted`. `ResumeTask` enqueues the request.
   `CancelTask` cancels it by its ID.
3. A request has the constraint `NetworkType.UNMETERED` in two cases. In each other case, it has
   `NetworkType.CONNECTED`. The wait is a constraint of WorkManager, not a try of the lib queue. The two cases are:
   - The start effect has `needsUnmetered`, because **Wi-Fi only** is on for the type of the download (musicindex ADR
     0177 R-WIFI-2 item 5).
   - Data Saver is on (`ConnectivityManager.restrictBackgroundStatus` is `RESTRICT_BACKGROUND_STATUS_ENABLED`), with each
     value of **Wi-Fi only** (R-WIFI-1 item 4).
4. At the start of the process, the center reads each request with the tag `download`. A request is live when its
   state is not `SUCCEEDED`, `FAILED` or `CANCELLED`.
5. The worker sets a foreground notification of the type `dataSync` with the progress. The download continues when
   the user leaves the app. The manifest declares `androidx.work.impl.foreground.SystemForegroundService` with the
   type `dataSync`. The app does not ask for `POST_NOTIFICATIONS`. If the user refuses it, the download continues
   with no notification.
6. When the system stops the worker, for example at the time limit of a `dataSync` service on Android 15, the center
   sends `Completed` with a failure. The lib queue then counts the try. Item 7 gives the exception.
7. The lib queue counts each try and gives the next start (Rainbrook ADR 0044 item 26). The worker does not retry, with
   one exception: a stop is not a try when the network constraint of the request is not true (musicindex ADR 0177
   R-WIFI-2 item 4). This is the loss of an unmetered network, or of each network for a request with `CONNECTED`. The
   center then sends no `Completed`, and the same request stays in WorkManager until its constraint is true again.

### R-DOWNLOAD-3: The files

1. The folder is `noBackupFilesDir/downloads/`. Android excludes this folder from the backup and from the device
   transfer (Rainbrook ADR 0044 item 28).
2. `queue.json` and `pending-deletions.json` are in the same folder. The app writes the bytes of the lib with the
   atomic write of `library/AtomicFiles.kt`.
3. The file name of a track is `downloadFileName`. At the start, the app gives the GUIDs of the files from
   `downloadTrackGuid`.

### R-DOWNLOAD-4: The HTTP download

1. The worker uses the OkHttp helper `mediaHttpClient` of `library/PrivateFeedHttp.kt`. The private feed GET and
   the worker share this connection setup. The worker writes to a temporary file in the folder of R-DOWNLOAD-3. It
   sends `Progress` with the fraction of the received bytes when the whole percent changes.
2. After a status of 200 to 299, the worker asks `mayStore` under the lock of the center. Only then it renames the
   temporary file to the file name of the track. The outcome is `Stored`.
3. Else the outcome is `Failed` with the status and the `Retry-After` header. The worker deletes the temporary file.
4. An audio URL that is not HTTP or HTTPS gets no request. The center sends `TaskStarted` and `Completed` with a
   failure, as the iPhone app does.

### R-DOWNLOAD-5: The setting and the playback

1. The four settings of musicindex ADR 0177 R-DLSET-1 are in the shared preferences `rainbrook`. **Auto-download** of
   Music keeps the old key `downloadWhatYouAddKey`, so the value of an existing user stays (R-DLSET-2 item 1). The defaults
   come from `defaultDownloadSettings` of the binding.
2. The player gets the source of each queue item from `playbackSource`. A `File` source plays the file of the track.
   A `Stream` source plays the audio URL.

### R-DOWNLOAD-6: Cleartext traffic

1. The app permits cleartext traffic. The `<application>` element of the manifest has
   `android:usesCleartextTraffic="true"`. Thus an `http:` audio URL downloads and streams, as on the iPhone app with
   `NSAllowsArbitraryLoadsForMedia`. Operator choice on 2026-12-12.
2. Android has no cleartext setting for media only. Thus the attribute applies to each connection of the app.
   Caveat: an `http:` address in the app code also connects with no error. Each API address and each lib address in
   the app stays `https:`.
3. The app has no network security config file. If a change adds this file, its `base-config` must have
   `cleartextTrafficPermitted="true"`, because the file replaces the manifest attribute.

### Durable And Situational Rules

Each rule of this record is situational. It describes the download design of parity step 5. Delete it when that
design goes out.

## Consequences

- The app gets the WorkManager library (`androidx.work:work-runtime-ktx`) and the permission
  `FOREGROUND_SERVICE_DATA_SYNC`.
- A download that runs when the process stops continues. The center gets its result through `Recovered` and the
  stored file at the next start.
- The app keeps no copy of the queue, the tries, the host stop, the file name rule or the item state.

## Checks

### Mechanical

1. A test of the download center with a fake task runner and a fake file folder: the effects of the lib give the
   expected requests, cancels, file deletions and saved bytes.
2. A test: the worker gives `Stored` for a 200 answer and `Failed` with the status and `Retry-After` for a 429
   answer. A local test server gives the answers.
3. A test: a queue item with a downloaded file gets a file URI. A queue item with no file gets its audio URL.
4. A test: the constraint is `UNMETERED` in Data Saver or with `needsUnmetered`, and `CONNECTED` in the other cases.
5. `DownloadHttpTest.stores200OnlyWithPermissionAndReturns429Headers`: the worker downloads from an `http:` URL of a
   local test server and gives `Stored`. This test runs on the JVM, where no Android network policy applies.
6. `DownloadPlatformTest.manifestPermitsCleartextTraffic`: the merged manifest gives the flag
   `FLAG_USES_CLEARTEXT_TRAFFIC` (R-DOWNLOAD-6).

### Visual

The task file `docs/tasks/downloads-task-001.md` gives the emulator checks.

## Open Points

1. Orchestrator choice on 2026-12-12: the app does not ask for `POST_NOTIFICATIONS` at the first download
   (R-DOWNLOAD-2 item 5).

## Operator Choices

- Operator choice: 2026-12-12. In Data Saver, a download waits for an unmetered network (R-DOWNLOAD-2 item 3).
  Android has no Low Data Mode, and Data Saver is its nearest setting.
- Operator choice: 2026-12-12. The app permits cleartext traffic for parity with the iPhone app (R-DOWNLOAD-6).
