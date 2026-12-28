# Task live-push-006: The Push Service Row And A Push Service That Is Not Ready

- Status: done (2026-12-28)
- Date: 2026-12-28
- Owning decision: musicindex ADR 0172 R-PUSH-6 items 3 and 7 and R-PUSH-11 items 12 to 14, and ADR 0174 R-NOTICE-7
  (musicindex commit `0de9055`)
- Mockup: `../musicindex-research/research_notes/ui-design/mockups/push-service/android.png`, frames 2, 3, 6 and 7
- Continues: `docs/tasks/live-push-task-005.md`, the first two open points
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`. Read `~/.agents/skills/drunk-user-design/SKILL.md` first.

## Goal

A person sees and changes the push service on the page **Notifications**. When the push service needs a step from the
person, the page and the bells say so.

A **push service** is the app on the phone that receives the push messages, for example ntfy. UnifiedPush calls it the
**distributor**.

## Base components

| Component | Status | Location | Reason |
|---|---|---|---|
| Push center | extend | `app/src/main/java/org/rainbrook/rainbrook/push/PushCenter.kt` | It gets the registration errors and gives the state. |
| Push services | extend | `app/src/main/java/org/rainbrook/rainbrook/push/PushServices.kt` | It has `pick` and the saved distributor. |
| Bell and switch change | extend | `app/src/main/java/org/rainbrook/rainbrook/push/PushChanges.kt` | It refuses a change with no push service. |
| Notifications page | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/NotificationsScreen.kt` | It has the note, the switches and the list. |
| Bell | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/LiveBell.kt` | It starts each bell change. |
| Link row | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/CardRows.kt` | `CardLinkRow` has the label, the second line, the value and the chevron. |
| Pill | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/UndoPill.kt` | It has the form of the message. |

## Work

### 1. `PushServices` and `PushCenter`

- `PushServices` gets `fun distributorName(id: String): String = id`. `UnifiedPushServices` gives the application label
  of the package from `PackageManager`, and `id` when that fails.
- `PushState` gets `serviceName: String?`, the name of the saved distributor, and `needsSetup: Boolean`, both with
  defaults at the end.
- The center keeps `needsSetup` in memory. `registrationFailed` sets it for `ACTION_REQUIRED` and `VAPID_REQUIRED`
  only, at the location that clears the address. The present check of `awaitingEndpoint` stays first.
- These events clear it:
  - An endpoint that becomes `address`: in `endpoint()`, and in `reconcile()` when `earlyEndpoint` becomes `address`.
  - `refreshServices()` finds a different distributor, or none.
  - `unregistered()`.
  - `reconcile()` finds `view.feedsKnown` and no notified feed. It then also sets `requestedKey` to null, so the next
    show registers again. Without this, a tap on a bell could never end the state.
- `opened()` does not clear it. The page keeps its text until the answer to the new registration.
- `NETWORK` and `INTERNAL_ERROR` do not set it and do not clear it.

### 2. The page

- `NotificationsScreen` gets `onPick: () -> Unit`. `AppFrame` calls `app.pushServices.pick(activity)` with
  `LocalActivity.current`. When the callback gives true, it calls the new `app.push.servicePicked()`.
- `PushCenter.servicePicked()` does the work of `servicesChanged()`, and also clears the open request. So the app
  registers again after each selection, also for the same distributor (R-PUSH-11 item 12). The connector does not
  register. `needsSetup` stays when the distributor is the same.
- After the list **Shows with the bell on** and before the footer, one card with one `CardLinkRow` shows, with a top
  space of 16 dp. It also shows with one distributor.
  - Usual: the label **Push service**, the value `serviceName`, a chevron. No group title.
  - `needsSetup`: the group title **Push service** (`CardHeader`), the label `serviceName`, the second line "Needs a
    step in ntfy" in `SuiteColors.warning`, the value **Change**, a chevron.
  - `hasPushService` false: no row and no group title (ADR 0172 open point 11).
  - A distributor is available, but none is selected: the usual row with no value.
- `CardLinkRow` gets a color parameter for the second line, with the present color as its default.
- The note at the top shows the setup text with `needsSetup`, after the two present causes in the sequence. The note has
  `politeLiveRegion()`. The switches and **Remove** stay active.

### 3. The bell

- `PushChanges.change` and `PushPermission.change` get `onNotReady: (() -> Unit)? = null`. When it is not null, the
  function calls it and changes nothing, for on and for off. The check for `busy` stays first. The check for no push
  service stays before it.
- `LiveFeedBell` gives the callback when `center.state.value.needsSetup` is true. The callback comes from a
  `staticCompositionLocalOf<() -> Unit>` with the name `LocalPushNotReady`, next to `LocalPushPermission`. Do not add
  a parameter to the row composables.
- Divide `UndoPill` into a private-to-the-package `MessagePill(text, action, onAction)` with the present drawing, and
  `UndoPill`, which calls it. The look and the behavior of `UndoPill` do not change.
- `AppFrame` keeps the message state and provides `LocalPushNotReady`. The message shows at the location of the undo
  pill, with "Notifications are not ready" and the action **Settings** (`R.string.settings`). The action removes the
  message and calls `nav.openNotifications()`.
- The time is the time of the undo pill: 10 seconds, a longer recommended time of the accessibility settings, and no end
  with touch exploration. Move the time function of `LibraryContent.create` to one shared function. Do not copy it.
- A tap on a bell while the message shows does nothing. TalkBack gets the text one time, through the same announcement as
  the undo pill (ADR 0174 R-NOTICE-7 items 2 and 3).
- The message covers an undo pill that shows at that time. It sends no event to `LibraryContent`, so the pending undo
  stays, and the pill shows again for the rest of its time (R-NOTICE-7 item 4). A pill with a new number replaces the
  message, and the message does not come back. The message also goes away when `needsSetup` becomes false.
- With touch exploration, the message stays until the next action. Use `mainAction`, `playLive`, `selectStation` and
  `playQueue` of `AppFrame`, and a navigation. Do not add call sites outside `AppFrame`.

### 4. The words

Add each name to `values/strings.xml` and `values-fr/strings.xml`, after `notifications_no_service`.

| Name | English | French (draft) |
|---|---|---|
| `notifications_service` | Push service | Service push |
| `notifications_service_setup` | %1$s cannot deliver notifications now. Open %1$s and complete its setup. | %1$s ne peut pas livrer de notifications pour le moment. Ouvrez %1$s et terminez sa configuration. |
| `notifications_service_step` | Needs a step in %1$s | Une étape est nécessaire dans %1$s |
| `notifications_service_change` | Change | Changer |
| `notifications_not_ready` | Notifications are not ready | Les notifications ne sont pas prêtes |

## Mechanical criteria

Write each test first. In `PushCenterTest`:

1. `ACTION_REQUIRED` and `VAPID_REQUIRED` each set `needsSetup`. `NETWORK` and `INTERNAL_ERROR` do not.
2. `needsSetup` stays through the next `opened()`, and an endpoint after it clears `needsSetup`.
3. An endpoint that arrives with no new registration also clears it.
4. The selection of a different distributor clears it and registers again. The selection of the same distributor also
   registers again, and the state stays until the answer.
5. After the last bell goes off, it is false. The next bell registers again in the same open.
6. An error after an endpoint for the same registration does not set it.
7. `serviceName` gives the name from `PushServices`.

In `PushChangesTest`: with `onNotReady`, a change to on and a change to off call it, ask no permission and apply nothing.

In `LivePushUiTest`:

8. The row shows in the three states of the page with the texts of Work 2, and a tap calls `onPick` in the first two. With no
   push service, no row shows.
9. In the state `needsSetup`, the switches are active and the setup text shows.
10. In that state, a tap on a bell calls `LocalPushNotReady`, and the bell keeps its value.
11. `MessagePill` shows its text and does its action.

`LanguageTest` checks the French names.

## Visual criteria

1. The page agrees with frame 2 with ntfy.
2. The page agrees with frame 6 after `ACTION_REQUIRED`.
3. The Live tab agrees with frame 7 after a tap on a bell.
4. A tap on the row opens the list of frame 3.

## Limits

- Do not commit. Do not change `AGENTS.md` or this file. Do not write push data to a log.
- Do not run `scripts/check.sh`. The main session runs it. Use this command with each test class:
  `env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew :app:testDebugUnitTest --tests '*PushCenterTest*' --tests '*PushChangesTest*' --tests '*LivePushUiTest*' --tests '*LanguageTest*' --tests '*TalkBackSemanticsTest*'`
- Put temporary files in `build/`, not in `/tmp`. Delete them at the end.
- Report the changed files, the tests that failed before the change, and each point that you did in a different way.

## Session choices, open for the operator

ADR 0172 open points 10 to 13 and ADR 0174 own the choices for this display. This task adds one:

- With a distributor on the phone and none selected, the row shows with no name.
