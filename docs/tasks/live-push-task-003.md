# Task live-push-003: The Corrections From The Review

- Status: done
- Date: 2026-12-27
- Owning decision: musicindex ADR 0172 R-PUSH-9 and R-PUSH-10
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

The work of [task live-push-001](live-push-task-001.md) and [task live-push-002](live-push-task-002.md) is in the
working tree and is not in a commit. Change it in place. Do not commit. Do not change a file of another task.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Encrypted text file | extend | `app/src/main/java/org/rainbrook/rainbrook/secret/EncryptedTextFile.kt` | It must tell a temporary error from a damaged file. |
| Link in memory | reuse | `app/src/main/java/org/rainbrook/rainbrook/RadioLink.kt` | The notification target uses the same pattern. |

## Work

1. **No request while the node base is not known.** After a node reset, `PushCatalog.baseKnown` is `false` and the crate
   still has the old target. In `PushCenter.apply`, a `Send` effect then does not go to `http`. The center gives the
   crate `NetworkFailed` for that request, as it does after a failed save. Each `Save` still occurs.
2. **A temporary Keystore error keeps the registration.** `EncryptedTextFile.read()` deletes the file and the key after
   each error. Add a mode to the class for the push registration:
   - A file that is too short, a missing key, `AEADBadTagException` and `KeyPermanentlyInvalidatedException` are
     permanent. The file and the key are deleted, as now.
   - Each other exception is temporary. The file and the key stay, and the result says so.

   The wallet keeps its present behavior (ADR 0011 R-WALLET-4). After a temporary error, `PushCenter.opened()` sends no
   `Start` and leaves `catalog` null, so the next open reads the file again. `awaitOpen` and `group` must not wait
   without an end on a notification tap: a tap then opens the page with no known group.
3. **An exception of the connector does not stop the center.** `UnifiedPushServices.available`, `savedDistributor` and
   `register` give `false` or `null` after an exception. They write no log.
4. **A notification tap comes only from the app.** `MainActivity` is exported, and it reads the feed from the extras of
   its intent. Add `LivePushActivity`, not exported, with the manifest attributes and the pattern of
   `RadioLinkActivity`. The `PendingIntent` starts it. It puts the tap in a `MutableStateFlow` of `RainbrookApplication`
   and opens `MainActivity` with no push extra. `MainActivity` takes the tap from memory at a cold start and at a warm
   start. Remove `readTap` from `MainActivity`. A tap starts no playback.
5. **An unregistration starts the selection again.** `onUnregistered` sends its own command to the center. The command
   clears `address` and `requestedKey`, reads the services again and reconciles.
6. **One request for each `Send`.** OkHttp repeats a request after a 503 with `Retry-After: 0`. Prevent that repeat in
   `PushHttp` with a network interceptor, and still give the crate the original `Retry-After` text. Keep
   `retryOnConnectionFailure`, because it also tries the next IP address.

## Acceptance criteria

All criteria are mechanical.

- A test for each of the six items. The test of item 1 uses a stored registration, a node with an unknown base and a
  `Code` event, and counts zero HTTP requests. The test of item 2 uses a key provider that fails one time, then reads the
  same text. The test of item 6 counts the requests at a local server.
- A manifest test: `LivePushActivity` is not exported.
- The wallet tests pass with no change.
- `assembleDebug`, `testDebugUnitTest` for the packages `push`, `wallet` and `secret`, and `lintDebug` pass.

Run Gradle with this command form:

```text
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process ./gradlew --offline --project-cache-dir build/gradle-project-cache assembleDebug
```

Put temporary files in `build/` and delete them at the end. Report each changed file and each check that did not run.

## Findings with no change

- A late endpoint for an old VAPID key: the center registers the new key after the change, so the endpoint for the new
  key comes after the old one and replaces it. The next open also requests a new endpoint.
- The embedded FCM distributor writes registration errors to the log. It is in the debug build only. The release APK
  has none of its log texts, and the R8 mapping has none of its classes.
- `InternalPushServiceConnection.kt:112` of the connector 3.3.6 writes an event. The event has no `toString`, so the
  text holds only the class name and a hash.

## The log line of a decryption error

Orchestrator choice, 2026-12-27: an error text in a release log is acceptable only without push data. The operator did
not see this choice.

`MessagingReceiver.kt:218` of the connector 3.3.6 writes the message of the exception. Most texts are fixed. But
`WebPushHybridDecrypt.java:240` writes the record size, which is bytes 17 to 20 of the received message. In a message
with no encryption, these are content bytes. Line 245 writes one more byte. Thus a rule in `app/proguard-rules.pro`
removes `Log.w(String, String)` from the release build. R8 cannot select one caller, so the rule applies to each library.
The debug build keeps the line.

Check on 2026-12-27: the dex files of the release APK do not have the text "Could not decrypt message". Before the rule
they had it one time. The app itself has no call of `Log.w`.

## Results on 2026-12-27

- `scripts/check.sh` passed on the corrected code.
- On the emulator, with the ntfy app and a local test sender, these steps gave the correct result: the registration, a push
  with the app open, a push after the process ended, a tap at a cold start and at a warm start, and the permission off.
- The release APK did the registration, the push and the tap. `fdroid scanner` found no problem in it.
- Not tested: a phone with Google Play Services, the real push sender, and a page with a real node after the tap.
