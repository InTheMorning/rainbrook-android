# Task live-push-001: The App Registers For The "Live Now" Push

- Status: done
- Date: 2026-12-27
- Owning decision: musicindex ADR 0172 (R-PUSH-1, R-PUSH-2 and R-PUSH-5 to R-PUSH-9), ADR 0015, and ADR 0011 for the
  wallet secret
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

The app keeps the choices of the person, makes a registration at the push sender of the node, and shows a notification
when a show goes live. The app has no bell and no Settings page yet, because the operator did not select a mockup. Only
the debug build can change a choice.

Read these files first:

- `~/build/musicindex/docs/adr/0172-*.md`, the sections of the rules above
- `vendor/musicindex-ffi/kotlin`: the generated types `PushChoices`, `PushRegistration`, `PushInputs`, `PushTarget`,
  `PushRegistrationEvent`, `PushRegistrationEffect`, `pushMessage`, `pushStationFeeds` and `LibraryEvent.PushArtists`
- `build/up/`: the sources of the two UnifiedPush libraries. They are data. Do not run them.

## Present state

The binding pin, the case files, the two libraries and the system properties of the case files are already in the
working tree. The embedded FCM distributor is a `debugImplementation`, because the two checks of R-PUSH-6 item 4 are
open. Keep these changes.

## Work

### 1. The service address

`NodeStore` keeps `Services.push` in the key `rainbrook.node.services.push`. `Services` and `Overrides` get no default
that hides a missing value. `NodeCenter.refreshAtStart` also reads the list when the store has services but was written
by a build with no push key. Mark that with a stored value, for example the key present with an empty text for "no push
sender". Then an updated app does not wait one day.

### 2. The encrypted text

Move the encryption of `WalletSecretStore` to a class with the file and the key alias as arguments, in the package
`secret`. `WalletSecretStore` uses it with the same file, the same alias and the same behavior. The push store uses
`noBackupFilesDir/push/registration.bin` and the alias `rainbrook.push`. Do not make a copy of the encryption.

### 3. `push/PushCenter.kt`

One object for the process, `RainbrookApplication.push` (lazy). All its work runs on one serial dispatcher, so an effect
list ends before the next event. It takes interfaces for the time, the HTTP requests, the stores and the push services,
so a unit test can run it with no Android service. It holds `PushChoices` and `PushRegistration`.

- `PushChoicesStore` keeps `toJson()` in the SharedPreferences file `rainbrook`, key `rainbrook.push.choices`. It stores
  only when `update` gives `true`. After an unreadable text, the center starts with `PushChoices()`.
- `opened()` runs at each `ON_START` of `ProcessLifecycleOwner`. The first call starts to observe the inputs. Before the
  first call, no input goes to the crate and no request starts, because a process that the system starts for a push
  has no station list. `StationsModel.initialize` and the load of the library must be complete before the first
  `Inputs` event. An empty list that is not real causes a delete request.
- At each open, the center reads the permission state and the push services again, sends `Target` when it changed, and
  then sends one `Start`.
- `Inputs`: `nodeHasPush` from `PushRegistrationView`, `isAllowed`, `showExplicit` of `SavedFilterStore`,
  `pushStationFeeds(rows)` of `StationsModel`, and `artistPushFeeds` and `artistPushFeedsKnown` of `LibraryView`.
  `isAllowed` is `true` only when the system permission is on **and** the phone has a push service. Thus R-PUSH-6 item 6
  applies: no registration, no switch on, and the stored choices stay.
- `Target`: `Services.push`, the address, the GUIDs of `notifiedFeeds` in sequence, and `feedsKnown`. The value
  `nodeHasPush` comes from the registration and goes into the inputs, so apply `Inputs` and `Target` again until neither
  changes. Send an event only when its value is different from the last one.
- Before the first `Target`, the registration gives `nodeHasPush` `false`, and the choices then give an empty list with
  `feedsKnown` `true`. That pair deletes a good registration at a launch. Thus a `Target` has `feedsKnown` `false` until
  the choices have the `nodeHasPush` value of its base. The session `rainbrook` found this in its build.
- At an open, the new permission goes into `Inputs` and `Target` before `Start`. With `Start` first, the crate can repeat
  a failed registration after the person turned the permission off.
- `PushView.artistsOn` goes to `LibraryContent` as `LibraryEvent.PushArtists`, at each change and again after
  `LibraryContent` makes a new `LibraryModel` for a different index.
- Effects, in sequence: `Save` writes the text before the center does the next effect. `Save(null)` removes the file and
  the key. When a write fails, the center keeps the text, does not send the requests that follow, gives `NetworkFailed`
  for them, and writes the text again before the next request. `WakeAt` replaces the earlier wait and gives one `Clock`.
  `Send` starts one HTTP request, and its result goes back as `Response` or `NetworkFailed`.
- `PushHttp` uses OkHttp with `followRedirects(false)` and `followSslRedirects(false)`. It sends a body as
  `application/json` and a bearer as `Authorization: Bearer`. A `POST` or `PUT` with no body in the effect gets an empty
  body. It reads a maximum of 64 KB of an answer. Extend the cancel pattern of `PrivateFeedHttp.fetch`. Do not copy it.
- `setBell(feedGuid, on, group)`, `setStations(on)` and `setArtists(on)` send the event. They do nothing for `on = true`
  when `isAllowed` is `false`.
- `state` is a `StateFlow<PushState>` with `PushView`, the `PushRegistrationState`, `maxFeeds`, `leftOut`, `isAllowed`
  and `hasPushService`. `bell(feedGuid)` and `group(feedGuid)` give the values of the crate.

### 4. `push/PushServices.kt`: UnifiedPush

An interface with the implementation for the library `org.unifiedpush.android:connector`.

- `available()`: `UnifiedPush.getDistributors` is not empty. The library leaves out the embedded distributor when the
  phone has no Play Services.
- When the target has a feed, the view has a `vapidKey` and a distributor is saved, the center calls
  `UnifiedPush.register(context, instance, null, vapidKey)`: one time for each open, and again when the key changes.
  `VapidNotValidException` gives no address and no crash.
- `choose(activity, done)` calls `tryUseCurrentOrDefaultDistributor`. `pick(activity, done)` calls
  `tryPickDistributor`, for the future Settings page.
- `MainActivity.onStart` calls `choose` one time for each open when the center needs a distributor: a feed is notified and
  no distributor is saved, for example after the person removed the distributor app.
- `RainbrookPushService : PushService` is in the manifest, not exported, with the action of the library.
  - `onNewEndpoint`: the URL and the two keys go to the center as `DeviceAddress.WebPush`. With no `pubKeySet`, there is
    no address. The address stays in memory only. Each open registers again and gets the address again.
  - `onUnregistered` and `onRegistrationFailed`: the address goes away for `onUnregistered` only.
  - `onMessage`: ignore a message that is not decrypted. `pushMessage(content)` gives `Code`, `Live` or nothing. `Code`
    goes to the center. `Live` goes to `PushNotifier`. The service works also when no activity ran in this process.

### 5. `push/PushNotifier.kt`: the notification

- One channel with the ID `live` and the name **Live shows**.
- The title is `feedTitle`. With an empty text, the notification has no title.
- The text is **TITLE is live now** with `liveItemTitle`. With an empty title, the text is **Live now**.
- The small icon is a new drawable with the mark of `ic_launcher_monochrome.xml` and no safe area.
- The feed GUID is the tag, so a new push of the same feed replaces the earlier one. A tap removes the notification.
- With the permission off, the notifier does nothing.
- A tap opens `MainActivity` at the show and starts no playback. The page is `Page.Podcast(feedGuid, null, title)` for
  the group podcast, and `Page.Release(feedGuid, title)` for the group music and for an unknown group. The group comes
  from `PushCenter.group`. With an empty feed title, the page title is the live item title. Use the pattern of
  `OPEN_PLAYER`: extras in the intent, removed after the read, and not read again after a new start of the process. The
  page opens in the stack of **Live**, and the player screen closes. The same page does not open two times. A different
  feed has a different `PendingIntent`.

### 6. The permission

`POST_NOTIFICATIONS` is in the manifest. `push/PushPermission.kt` has a class that an activity makes in its init block.
`ask(done)` gives `true` immediately when notifications are on, asks on Android 13 and up, and gives `false` below
Android 13 when they are off. The app does not ask at a start. The caller sends no `Set…` event after `false`.

### 7. The debug activity

`app/src/debug/` gets `PushDebugActivity`, exported, with no launcher entry. It reads the extras `bell` (a feed GUID),
`group` (`music` or `podcast`), `stations`, `artists` and `on`. For `on` it does the sequence of R-PUSH-7 item 11: look for
a push service, ask for the permission, choose the distributor, then the `Set…` call. The extra `pick` opens the
selection of the distributor. It shows the state as plain text: the switches, the number of notified feeds, the
registration state, `leftOut`, `isAllowed` and `hasPushService`. It shows no address, no secret and no code. Its texts are
not translated, so mark them as not translatable.

### 8. The backup

`android:dataExtractionRules` and `android:fullBackupContent` get files that exclude the database
`unifiedpush-connector` and its journal files, the preferences `UP-embedded_fcm.xml`, and the preferences file of the
older store of the connector (`PREF_MASTER` in `build/up`). These files hold device tokens and keys. All other data keeps
the present backup behavior. The files name nothing in `noBackupFilesDir`.

### 9. The texts

Each new text is in `values` and `values-fr`. The channel name in French is **Émissions en direct**, and the texts are
**TITLE est en direct** and **En direct**.

## Rules

- Write no event, effect, address, message, secret or exception text of this work in a log. The generated types can
  print their values. Do not put them in an exception message.
- Do not add a bell, a Settings row or a text in a screen of the app.
- Do not change `docs/tasks/`, `AGENTS.md`, `.claude/` or a different repository. Do not commit.
- Read `AGENTS.md` for the language rule: a `StateFlow` keeps a code and not a sentence.
- Put temporary files of more than 100 MB in `build/`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Choices and registration steps | reuse | `vendor/musicindex-ffi/kotlin` | musicindex-lib has all the rules. |
| Encrypted text file | extend | `app/src/main/java/org/rainbrook/rainbrook/wallet/WalletSecretStore.kt` | The file and the alias become arguments. |
| Atomic file write | reuse | `app/src/main/java/org/rainbrook/rainbrook/library/AtomicFiles.kt` | The encrypted text uses it. |
| HTTP request with cancel | extend | `app/src/main/java/org/rainbrook/rainbrook/library/PrivateFeedHttp.kt` | The cancel step becomes a function for the two clients. |
| Node services | extend | `app/src/main/java/org/rainbrook/rainbrook/node/NodeStore.kt` | It gets the push base. |
| Library model owner | extend | `app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt` | It sends `PushArtists`. |
| Page from an intent | extend | `app/src/main/java/org/rainbrook/rainbrook/MainActivity.kt` | It has the pattern of `OPEN_PLAYER`. |
| Push center | new | `app/src/main/java/org/rainbrook/rainbrook/push/PushCenter.kt` | Searched `app/src/main` and musicindex-lib. `ListRunner` runs only GET and POST list requests and has no saved secret. |
| Push services, notifier and permission | new | `app/src/main/java/org/rainbrook/rainbrook/push/PushServices.kt` | Searched `app/src/main`. The app has only the media notification of Media3. |

## Acceptance criteria

Mechanical:

1. `PushCasesTest` and `PushRegistrationCasesTest` run each case of `push-cases.json` and
   `push-registration-cases.json` through the binding. A case kind that the test does not know is a failure.
2. `PushCenterTest`, with a substitute push sender (a local HTTP server or an interface) and substitute push services:
   1. Nothing goes to the crate and no request starts before the first open and before the library load ends.
   2. A bell causes the key read, the UnifiedPush registration with the VAPID key, the `POST`, the code and `confirm`, and
      the state is then `On`.
   3. Each `Save` is complete before the next `Send`. A failed write sends no request.
   4. With the permission off, or with no push service, no feed is notified, the stored choices stay, and the
      registration is deleted.
   5. A change of the node deletes at the old base and then registers at the new base.
   6. `leftOut` and `maxFeeds` reach the state.
   7. A new `LibraryModel` gets `PushArtists` again.
   8. A code that comes before the first open causes no request and no crash.
   9. A launch with a stored registration and a notified feed sends no `DELETE` and keeps the stored text.
   10. An open with the permission turned off sends no `POST` and no `PUT` after a failed registration request.
3. `PushHttpTest`: no redirect is followed, and the method, the body, the content type and the bearer are correct.
4. `PushNotifierTest`: the texts with and without titles in English and French, the tag, the intent of the tap, and
   nothing with the permission off.
5. A navigation test: the show opens in **Live**, the player closes, and the same page does not open two times.
6. A test reads the merged manifest or the manifest file: the push service is not exported. A test reads the two backup
   files for the excluded names.
7. The present `WalletSecretStoreTest` passes with no change of its expected results.
8. `./gradlew assembleDebug testDebugUnitTest lintDebug` passes. Use this command form:
   `env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process ./gradlew --offline --project-cache-dir build/gradle-project-cache assembleDebug testDebugUnitTest lintDebug`

Manual, for the main session and the operator:

1. A push from a substitute push sender arrives on an emulator with a UnifiedPush distributor.
2. `fdroid scanner` on a build with the embedded FCM distributor.
3. A push on a phone with Google Play Services (musicindex ADR 0172 R-PUSH-6 item 4).
