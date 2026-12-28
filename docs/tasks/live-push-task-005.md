# Task live-push-005: The Registration Errors And The Early Endpoint

- Status: done on 2026-12-28. The open points below stay open.
- Date: 2026-12-28
- Owning decision: musicindex ADR 0172 R-PUSH-6, R-PUSH-7 item 13 and R-PUSH-10. The UnifiedPush Android specification
  AND_3.1.0 (`https://unifiedpush.org/developers/spec/android/`) gives the messages of the distributor.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

## Goal

`PushCenter` uses each correct endpoint of the distributor, also when it arrives before the app is open. It also gets
the reason of a failed registration.

An **endpoint** is the web address that the distributor gives to the app. The **distributor** is the app on the phone
that receives the push messages.

## Base components

| Component | Status | Location | Reason |
|---|---|---|---|
| Push center | extend | `app/src/main/java/org/rainbrook/rainbrook/push/PushCenter.kt` | It owns the address and the registration. |
| Push services | extend | `app/src/main/java/org/rainbrook/rainbrook/push/PushServices.kt` | It receives the calls of the connector. |
| Test fixture | extend | `app/src/test/java/org/rainbrook/rainbrook/push/PushCenterTest.kt` | It runs the center with no Android service. |

## Facts

- An endpoint belongs to the VAPID key of its registration. With a different key, the push service refuses the push.
- `opened()` clears `address` and `requestedKey`, so `reconcile()` registers again at each open. The distributor must
  answer with an endpoint or an error.
- The specification says that the app ignores an error that arrives after an endpoint for the same token. The connector
  3.3.6 does not do this check. It also keeps the token after an error.
- The view of the stored registration gives the last stored VAPID key when the target has the same node.

## Work

Write each test first. Run it and see that it fails for the correct reason. Then change the code.

### 1. The early endpoint, in `PushCenter`

- Replace `acceptsEndpoint` with `registeredKey: String?`, the key of the last registration that the connector accepted.
  Set it only when `services.register(key)` gives `true`. Do not clear it in `opened()`.
- Add `earlyEndpoint: DeviceAddress.WebPush?`, the last endpoint that has no open registration request.
- After the first target is set in the process, and before the answer to a key request, set `registeredKey` one time from
  the `vapidKey` of the view. If that key is null, clear `earlyEndpoint`.
- `endpoint(value)`:
  - With a null value, clear `address` and `earlyEndpoint`, and reconcile if the catalog is ready.
  - If `catalog` or `requestedKey` is null, keep the value in `earlyEndpoint`.
  - If `requestedKey == registeredKey`, use the value as `address`, clear `earlyEndpoint` and reconcile.
  - In the other case, the endpoint belongs to an old key. Drop it.
- When `reconcile()` registers a key, it uses `earlyEndpoint` as `address` only if `registeredKey` was equal to that key
  before the call. This also applies when `register` gives `false`. Then it clears `earlyEndpoint` and runs the loop
  again, so the target goes to the crate.
- `unregistered()` clears `earlyEndpoint`. `refreshServices()` clears it when a known distributor changes to a different
  one. The change from the initial null value at the first open does not clear it.

### 2. The registration error

- `RainbrookPushService.onRegistrationFailed` gives the reason to `PushCenter.registrationFailed(reason)` for
  `INSTANCE_DEFAULT` only.
- Ignore the error when no registration is open, or when an endpoint arrived after the last call of `register`.
- After `NETWORK` and `INTERNAL_ERROR`, keep `address`. The next `opened()` registers again. Do not add a timer.
- After `ACTION_REQUIRED` and `VAPID_REQUIRED`, clear `address` and `earlyEndpoint`, and reconcile. The state is then
  `NEEDS_ADDRESS`. The next `opened()` registers again.
- Add no text, no screen and no log line.

## Mechanical criteria

Tests in `PushCenterTest`:

1. An endpoint arrives before the first `opened()` of a restored registration, and `register` gives no answer. The center
   sends a `PUT` with the new endpoint.
2. The same endpoint applies when `register` gives `false`.
3. An early endpoint of an old key does not go to the server after the node gives a new key.
4. An endpoint that arrives while the node base is unknown applies when the base is known.
5. `unregistered()` drops an early endpoint.
6. After `NETWORK` and after `INTERNAL_ERROR`, there is no second registration until the next `opened()`, and then there is
   one.
7. After `ACTION_REQUIRED`, an early endpoint does not stay in use, and the state is `NEEDS_ADDRESS`. The next
   `opened()` registers again.
8. An error after an endpoint for the same registration changes nothing.

There are no visual criteria.

## Limits

- Change only the three files of the table. Do not commit.
- For the tests, use this command. Do not run `scripts/check.sh`. The main session runs it.
  `env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest --tests '*PushCenterTest*'`
- Report the test names that failed before the code change, with the failure lines.

## Open points

- The app shows no text or mark for `NEEDS_ADDRESS`. That state also occurs while the app waits for an endpoint, so it
  does not identify `ACTION_REQUIRED`. A design is necessary.
- ADR 0172 gives no location for the selection of a distributor (R-PUSH-6 item 3). The app has no such control.
- An endpoint that changes while the app is closed goes to the push sender only at the next open. `PushCenter` keeps it
  in memory. The next open registers again, so the distributor gives the endpoint again after a process stop.
