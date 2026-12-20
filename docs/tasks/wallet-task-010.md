# Task wallet-010: The Boost History And Retry

Date: 2026-12-19. The owners are these Rainbrook ADR items:

- ADR 0047 §The retry, §The limits of a retry and §The history.
- ADR 0048 item 28 (the row **Boost history** of the Boosts screen), item 54 (after **Send**, **Boost history**
  opens with the new entry open), item 57 (the history list) and item 58 (an open entry and the result colors).

The Rainbrook files are in `~/build/xcode/rainbrook/docs/adr/`. The glossary rows of **Boost history**,
**Keysend**, **Lightning address** and **Invoice** are in `~/build/musicindex/docs/glossary.md` (musicindex ADR 0087
R-WORD-13).

The slice list is in [the step 6 plan](../plans/parity-step-6-payments-plan.md). This is parity step 6 slice 6.
Slice 5 is [task wallet-009](wallet-task-009.md).

Musicindex ADR 0117 R-CORE-1 puts each rule in musicindex-lib. This task writes no Kotlin copy of a rule. The lib
gives the history entry, the capacity, the file form and the result of an entry. It also gives the retryable parts,
the retry payer, the spent sats of a retry and the result texts. The app keeps the history file, the timers and the screens.

Status: done on 2026-12-19. The walk of 2026-12-19 met visual items 1 to 3. The pin is musicindex-lib `6e9c8398fe86789c1a18778d6ea2e2abd2b5d81e`. It contains lib `abb531e`,
`e390b1f` and `91002a4`, so the pin does not change.

## Goal

1. Each paid auto-boost and each paid manual boost adds one entry to the boost history. A skipped boost and a boost
   with no wallet add no entry.
2. The app keeps the history in a file through the lib file form, and loads it when the app starts.
3. An entry with a retryable part gets two automatic retries, after 60 seconds and after 600 more seconds. The open
   entry has **Retry** while it has a retryable part. A retry updates the same entry.
4. The Boosts screen has the row **Boost history**, which opens the history page.
5. On the boost sheet, **Boost history** is one closed row. After **Send**, it opens and the new entry is open.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| History rules and texts | reuse | /home/citizen/build/musicindex-lib/ffi/src/boost.rs | At the pin: `BoostHistoryEntry`, `boostHistoryAdd`, `boostHistoryUpdate`, `boostReadHistory`, `boostWriteHistory`, `boostEntryResult`, `boostEntryHasRetryableParts`, `boostEntryRetryableSats`, `boostEntryRetryableCount`, `boostRetrySpentSats`, `BoostPayer.retry`, `boostRetryText`, `boostHistoryResultWords`, `boostHistoryEntryMark`, `boostHistoryPartMark`, `boostHistoryPartLabel`, `boostHistoryPathText`, `boostHistoryReasonText`, `boostHistoryFooter`, `boostSatsLabel` and `boostCountText`. |
| Atomic file write | reuse | app/src/main/java/org/rainbrook/rainbrook/library/AtomicFiles.kt | `read(name)` and `write(name, bytes)` with a temporary file and an atomic move. |
| File store pattern | reuse | app/src/main/java/org/rainbrook/rainbrook/boost/DailySongRecordStore.kt | The pattern of one file, one serial executor and a write that logs an error and does not stop a payment. The history store follows it. |
| History store | new | app/src/main/java/org/rainbrook/rainbrook/boost/BoostHistoryStore.kt | Searched `boost/`, `library/` and `player/` of this repository and `~/build/musicindex-lib`. No store keeps the history file or an unreadable copy of it. The lib gives the bytes only. |
| Payer runner | reuse | app/src/main/java/org/rainbrook/rainbrook/boost/BoostPayerRunner.kt | `run(payer, walletText)` runs each `BoostPayer`, also the payer of `BoostPayer.retry(parts)`. |
| Boost model | extend | app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt | It owns the payments, the reserved sats, the limit record, the status and the heart mark. Add the history, the entry after a payment and the retry. |
| Limit store | reuse | app/src/main/java/org/rainbrook/rainbrook/boost/SpendingLimitStore.kt | `record(sats)`, `limit(day)` and `today()`. |
| Boost page frame | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/BoostSettingsScreens.kt | `BoostPage` and `BoostHeading`. Add the row **Boost history** to `BoostsScreen`. |
| Sats text | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/BoostOverrideSheet.kt | `boostSatsText(resources, sats)`. |
| Suite colors | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SuiteColors.kt | The `danger` token, `warning(dark)` and the secondary text color. |
| Boost sheet | extend | app/src/main/java/org/rainbrook/rainbrook/ui/BoostSheet.kt | Keep the entry id of the send result, and add the closed row **Boost history**. |
| Settings navigation | extend | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | Add `Page.BoostHistory` with the saved key `boostHistory`. |
| History list | new | app/src/main/java/org/rainbrook/rainbrook/ui/BoostHistory.kt | Searched `ui/` of this repository and `~/build/musicindex-lib`. No Compose view shows a history entry or its parts. One list serves the page and the sheet (ADR 0047 §The history). |

## Steps

1. Add `boost/BoostHistoryStore.kt`:
   - An interface `BoostHistoryStorage` with `read(): List<BoostHistoryEntry>` and
     `write(entries: List<BoostHistoryEntry>)`, so that a unit test can use a fake.
   - `BoostHistoryStore(folder: File, executor: Executor = serial)` with the file `boost-history.json` (the iPhone
     file name, `BoostModel.swift:44-51`).
   - `read()`: no file gives an empty list. A read error gives an empty list and blocks each later write. Else call
     `boostReadHistory(bytes)`. When the result has no entry, `rewrite` is false and the bytes are not
     `boostWriteHistory(emptyList())`, move the file to `boost-history.json.unreadable-<epoch seconds>` and give an
     empty list. If the move fails, block each later write. When `rewrite` is true, write the entries. The iPhone
     code is `Core/BoostHistory.swift:23-55`.
   - `write(entries)`: do nothing when writes are blocked. Encode with `boostWriteHistory`. A null result logs one
     line. Write the bytes on the executor through `AtomicFiles`. A write error logs one line and does not stop a
     payment. No log line contains a title or a message (ADR 0047 §The history).
2. In `PlaybackCenter.initialize`, give `BoostHistoryStore(context.applicationContext.noBackupFilesDir)` to the model
   (task writer choice 1).
3. In `AutoBoostModel`:
   - Add the constructor parameters `history: BoostHistoryStorage` (a default store that keeps nothing is
     permitted for the existing tests), `retryDelaysMs: List<Long> = listOf(60_000, 600_000)` and
     `now: () -> Long` (epoch seconds) for the entry time.
   - Add `history: StateFlow<List<BoostHistoryEntry>>`. Its first value is `history.read()` (task writer choice 2).
   - Add `retrying: StateFlow<Set<String>>` with the ids of the entries that a retry sends now.
   - Add a private `addHistoryEntry(kind, title, artist, amountSats, message, parts): String`. It makes the entry
     with a new UUID text, `now()`, the artist or null when it is empty, and the parts of the payer. It sets the
     list to `boostHistoryAdd(list, entry)`, writes the list to the store, and starts the automatic retry when
     `boostEntryHasRetryableParts(entry)`. It gives the entry id. The iPhone code is `BoostModel.swift:644-661`.
   - The auto-boost path of `decide` adds an entry of the kind `BoostEntryKind.AUTO` after a payment, when
     `completed.track?.title` is not null. The artist is `completed.track?.artist` and the message is
     `sender.message`.
   - `sendManualBoost` gives `ManualBoostOutcome(text: String, entryId: String?)`. A payment adds an entry of the
     kind `BoostEntryKind.MANUAL` with the title and artist of the target (`ManualBoostTarget.Station`: the track
     title and artist, `ManualBoostTarget.OnDemand`: `title` and `artist`) and the sender message. A skip and a
     missing wallet give a null `entryId`.
   - Add `suspend fun retry(entryId: String)` and `fun launchRetry(entryId: String)`, which runs `retry` in the
     scope of the model. Both call one private `retryEntry(id, automaticAttempt: Int?): Boolean`, a copy in
     structure of `BoostModel.swift:774-851`:
     1. Give false when the entry is not in the list or `boostEntryHasRetryableParts(entry)` is false.
     2. Give true and log one line when the id is in `retrying`.
     3. Add the id to `retrying`, and remove it in a `finally` block.
     4. The amount is `boostEntryRetryableSats(entry)`. Only for an automatic attempt of an `AUTO` entry, make
        `spendingLimitRecording(limits.limit(day), reservedSats, day)`. When `spendingLimitPermits` is false and
        `spendingLimitRemaining` is not null, set the status to `boostSkipText(BoostSkipReason.OverDailyLimit(...))`,
        log one line and give false.
     5. Add the amount to `reservedSats`, and subtract it in a `finally` block.
     6. With no wallet text, set the status to `boostNoWalletText()`, log one line and give false.
     7. Log the count `boostEntryRetryableCount(entry)` and the amount. Run `pay(BoostPayer.retry(entry.parts), uri)`.
     8. Record `boostRetrySpentSats(entry.parts, newParts)` in the limit store when it is more than 0.
     9. Make the updated entry: `entry.copy(parts = newParts)`. Set the list to `boostHistoryUpdate(list, updated)`
        and write the list.
     10. Set the status to `boostRetryText(boostResultSummary(newParts))`. For an `AUTO` entry, record the result in
         the heart mark with `boostResultFailed`, as the auto path does.
     11. Give `boostEntryHasRetryableParts(updated)`.
   - The automatic retry launches in the scope of the model. For each delay of `retryDelaysMs`, it waits with
     `delay` and calls `retryEntry(id, attempt)`. It stops when the call gives false.
4. Add `ui/BoostHistory.kt`:
   - `BoostHistoryList(entries, retrying, onRetry, openedEntryId, closedRow)`. Without `closedRow`, it shows the
     entries. With `closedRow`, it shows one row **Boost history** that a tap opens and closes. When
     `openedEntryId` changes to an id, the list opens and that entry opens. An empty list shows "No boosts yet.".
     The footer is `boostHistoryFooter()`.
   - An entry row shows the title, the artist when it is not null, the time, **Auto** or **Manual**, the amount
     with `boostSatsText`, then the mark `boostHistoryEntryMark(boostEntryResult(entry))` and the words
     `boostHistoryResultWords(entry)`. Format the time with `java.text.DateFormat.getDateTimeInstance(MEDIUM,
     SHORT)` in the language and time zone of the device. A tap opens the entry in place. The row merges its texts
     for TalkBack and has a state description of open or closed.
   - An open entry shows each part: the name or **Recipient**, `boostSatsLabel(part.msat)`, the mark
     `boostHistoryPartMark(result)` and the label `boostHistoryPartLabel(result)`, the kind text, the reason
     `boostHistoryReasonText(part)` when it is not null, and the attempts when `attempts` is more than 1. The kind
     text is **Keysend** for a keysend part. For a lightning address part it is **Lightning address**, or
     "Lightning address, PATH" with the lower-case `boostHistoryPathText(part)` when it is not null. Then the
     message when it is not empty. Then **Retry** when `boostEntryHasRetryableParts(entry)`. **Retry** is not
     enabled while the id is in `retrying`. It has a touch target of 48 dp.
   - The mark colors (ADR 0048 item 58, task writer choice 3): `CONFIRMED` uses the text color, `PARTLY_FAILED`
     uses `SuiteColors.warning(dark)`, `FAILED` uses the `danger` token, and `NOT_KNOWN_YET` uses the secondary
     text color. A part result uses the color of the same entry result. Do not add a color.
   - `BoostHistoryScreen(model, onBack)` shows the list in `BoostPage` with the title **Boost history**.
5. In `BoostsScreen`, add the row **Boost history** after the group **Last boost**, with the chevron of the
   **Auto-boost** row. It is enabled only with a wallet (ADR 0048 item 28). A tap pushes `Page.BoostHistory`. Add
   `Page.BoostHistory` to `NavState.kt` with the key `boostHistory`, and show `BoostHistoryScreen` in `AppFrame.kt`.
6. In `BoostSheetState`, keep `entryId` from `ManualBoostOutcome`. In `BoostSheet`, add the closed list after
   **Payments**, with `openedEntryId = state.entryId`, the model history and `model::launchRetry`.
7. Add the texts to `strings.xml`: **Boost history**, "No boosts yet.", **Auto**, **Manual**, **Recipient**,
   **Keysend**, **Lightning address**, "Lightning address, %1$s", a plurals resource "%1$d attempts" and **Retry**.
   Reuse each string that exists.

## Acceptance criteria

### Mechanical

1. `BoostHistoryStoreTest`: a written list reads back equal. No file gives an empty list. Bytes that are not a
   history are moved to a file that starts with `boost-history.json.unreadable-`, and a later write makes a new
   readable file. A store that cannot move the file writes nothing.
2. `AutoBoostModelTest`: a manual send with a `Pay` decision adds one `MANUAL` entry with the title, the artist,
   the amount, the message and the parts of the payer, and gives its id. The store gets the list. A skip and a
   missing wallet add no entry and give a null id.
3. `AutoBoostModelTest`: a paid auto-boost adds one `AUTO` entry. A skipped auto-boost adds no entry.
4. `AutoBoostModelTest`: `retry` of an entry with a retryable part pays `BoostPayer.retry(entry.parts)` once. The
   entry keeps its id and gets the new parts. The list has the same size. The limit store gets
   `boostRetrySpentSats(old, new)`. `reservedSats` is the retryable sats during the retry and 0 after it. The status
   is `boostRetryText` of the new parts.
5. `AutoBoostModelTest`: a second `retry` of the same entry during a retry pays nothing. `retrying` holds the id
   during the retry and is empty after it.
6. `AutoBoostModelTest`: with `retryDelaysMs = listOf(0, 0)`, a payment that leaves a retryable part gives two
   automatic retries, and no third. An automatic retry of an `AUTO` entry over the daily limit pays nothing and
   sets the over-limit skip text. A manual retry over the daily limit pays.
7. A Compose semantics test: the history list with no entry shows "No boosts yet.". An entry shows the title, the
   result words and **Retry** when it has a retryable part. A tap on the entry shows the part name.
8. A Compose semantics test: **Retry** is not enabled while the entry id is in `retrying`.
9. A Compose semantics test: the closed list with an `openedEntryId` shows that entry open.
10. `NavStateTest` or the existing saved state test: `Page.BoostHistory` saves and restores with the key
    `boostHistory`.
11. The review finds no Kotlin rule for a retryable part, an entry result, a capacity, a file form or a spent sats
    count.
12. `scripts/check.sh` passes.

### Visual

1. On the emulator with the test wallet, the row **Boost history** of the Boosts screen opens the history page.
   After a manual boost, the page shows the entry with **Manual**, the amount and one result line.
2. After **Send** on the boost sheet, **Boost history** of the sheet is open and the new entry is open, with its
   parts.
3. With TalkBack, an entry row reads as one item with its open or closed state, and **Retry** reads as a button.

## Checks

```bash
MUSICINDEX_LIB=$HOME/build/musicindex-lib MUSICINDEX_ASSETS=$HOME/build/musicindex-assets \
  env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh
./gradlew --stop
```

## Rules For The Delegate

- Write each comment and each document in Simplified Technical English. The skill is
  `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree and report it. The main session reviews the diff, runs the
  gate and commits.
- Write no Kotlin copy of a lib rule (musicindex ADR 0117 R-CORE-1). Do not round or format a number in Kotlin.
- Do not change files in `~/build/musicindex-lib`.
- Put files of more than 100 MB in `build/`, not in `/tmp`. Delete your temporary files. Run `./gradlew --stop`
  after each build. Run one build at a time.
- Stop and report when a step needs a design choice that this file does not give.

## Open Points

1. The result colors of task writer choice 3 differ from the iPhone app, which uses the system green, orange and
   gray. The operator can select other colors through musicindex-assets.

## Choices

1. Task writer choice: the history file is in `noBackupFilesDir`, so the Android backup does not copy it. ADR 0047
   §The history says that the history stays on the phone.
2. Task writer choice: the model reads the history file when it starts, on the main thread, as it reads the daily
   song record. The list is then complete before the first payment, so the app needs no merge of a session list and
   a loaded list. The iPhone app loads the file later and uses `boostHistoryMerge`.
3. Task writer choice: Android has no system green, orange or gray. The marks use the colors that the app has now:
   the text color, the warning color, the `danger` token and the secondary text color. The mark and the word give
   the result, so the color is an added sign (musicindex ADR 0068 R-STATUS-1).

## Result

ChatGPT (gpt-6.2-sol, medium effort) did steps 1 to 7. The main session read the diff and ran the gate.
The new tests are `BoostHistoryStoreTest`, four tests in `AutoBoostModelTest`, one test in `NavStateTest` and three
tests in `ManualBoostSemanticsTest`. The visual criteria are open.

## Walk

The main session did the walk on 2026-12-19 on the emulator with the test wallet. The shots are in
`~/build/musicindex-research/check-apks/rainbrook-android-walk-2026-12-19-shots/`.

- Visual 1: met. The history page shows the entry with **Manual**, the amount and one result line.
- Visual 2: met. After **Send**, the history of the sheet and the new entry are open.
- Visual 3: met. An entry row reads as one item with "Closed" or "Open". **Retry** reads "Retry. Button". Each
  payment line of an open entry is a separate stop. The criterion does not cover that. Shots 81 and 82.
- The audit gives the results of the Boost amount field only. The baseline does not change.
