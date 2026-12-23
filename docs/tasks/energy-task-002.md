# Task energy-002: The Live Model Gets The Closed Event When Live Leaves The Screen

Date: 2026-12-16. Source: item E1 of the orchestrator brief
`~/build/musicindex-research/research_notes/performance/android-energy-defects-brief.md` (research commit `cbd0e1c`).
The brief is a request, not a binding rule. This task corrects a defect in one module, so it has no ADR.

## Goal

`app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt:44` calls `live.open(...)` in a `LaunchedEffect`. No code
tells the model that Live is hidden. The Live refresh of 60 s (musicindex-lib `api/src/live_tab.rs:37`) continues on
**Library**, **Search** and **Settings** while the app is visible.

The iPhone sends `LiveTabEvent.Closed` when the Live screen disappears, and opens the tab again when it appears
(`~/build/xcode/rainbrook/Rainbrook/LiveView.swift:41` and `:51`). Make the same change:

1. Add a function to `LiveModel`, for example `hide()`. It sends `LiveTabEvent.Closed` through the runner, and it
   sets `opened` to false, so that the next `open()` sends `LiveTabEvent.Open` again.
2. In `LiveRoot`, call that function when Live leaves composition, with a `DisposableEffect` or with the end of the
   existing effect.
3. Do not call `LiveModel.close()` for this. `close()` removes the lifecycle observer and closes the runner of the
   shared model, so the model cannot open again.
4. When Live shows again, the crate reads the data that is due, as on the iPhone. Read the `Closed`, `Open`,
   `AppPaused` and `AppResumed` arms of `live_tab.rs` before the change. Find out if `AppResumed` starts a refresh on
   a closed tab. If it does, report it and stop. Do not change the crate.
5. Examine `StationsModel.open()` (`app/src/main/java/org/rainbrook/rainbrook/station/StationsModel.kt:53`). If it has
   a refresh or a retry that continues while Live is hidden, give it the same closed event. Do this only if its
   crate event set has one. If not, report it.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Live model | extend | app/src/main/java/org/rainbrook/rainbrook/live/LiveModel.kt | Add the closed event. `close()` stays for the end of the model. |
| List runner | reuse | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | It sends the event. No change. |
| Live root | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt | Add the call when Live leaves composition. |

## Rules

- Write no Kotlin copy of a rule of a musicindex-lib crate (musicindex ADR 0117 R-CORE-1). Do not change
  `~/build/musicindex-lib`.
- Do not change files outside the table, `StationsModel.kt` and the tests in
  `app/src/test/java/org/rainbrook/rainbrook/live/` and `station/`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Write comments in Simplified Technical English. The skill is `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- `/tmp` is a RAM disk. Put a file of more than 100 MB in `build/`. Delete your temporary files at the end.
- Run Gradle with the in-process Kotlin compiler, and stop the daemon after the run.

## Acceptance Criteria

Mechanical:

1. A test in `LiveModelTest.kt` shows that `hide()` sends `LiveTabEvent.Closed`, and that the next `open()` sends
   `LiveTabEvent.Open` again (brief M1, at the model layer).
2. The last review of the diff finds the call in `LiveRoot` on the exit from composition. A Compose test of that call
   needs an instrumented test, which the gate does not run.
3. The gate passes:
   `env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 900 scripts/check.sh`, then
   `./gradlew --stop`.

Measured by the main session: N1 of the brief, on the emulator.

## Result

Done on 2026-12-16 by gpt-6.1-terra (medium). The main session read the diff and ran the gate.

- `LiveModel.hide()` sends `LiveTabEvent.Closed`, and the next `open()` sends `LiveTabEvent.Open` again.
- `LiveRoot` calls `hide()` in `onDispose` of a `DisposableEffect`.
- The crate does not start a refresh on a closed tab after `AppResumed`. This is from the report of the delegate.
- `StationsModel` sends `StationEvent.Close` when Live closes. If a play waits for a feed read, the model closes the list after the read.
- Criteria 1 to 3: met. The gate passed.
- N1, measured by the main session on the emulator on 2026-12-16: 0 requests to `api.musicindex.org` in 10 min on
  Library after Live was open, before and after the change. Live showed nothing live, so the tab had nothing to
  refresh. This walk does not show the effect of the change. The unit test is the proof.
- The same walk shows one connection to `radio.heycitizen.xyz` with about 154 requests in each 10 min of pause, before
  and after the change. Inference: the player reads the live playlist again while it is paused. This stays open.
