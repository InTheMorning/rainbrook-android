# Boost Task 002: The Lib Keeps The Value Of Each On-Demand Play

Owner: Rainbrook ADR 0047 §Auto-boost of an on-demand item items 3 and 7, §The value of an on-demand item and
§Manual boost. musicindex ADR 0117 R-CORE-1 owns the rule that the app only reads, pays and draws. The lib task is
`docs/tasks/api-task-061.md` of musicindex-lib at `826cf1bac5f8d9e8a49446426bd59d5db0b24fa9`.

Source: a message from the orchestrator session on 2026-12-20.

Status: done on 2026-12-20.

Intended change: a payload with no payable destination gives no manual target (ADR 0047 §Manual boost). The iPhone
app does the same.

## Files

- Read: `docs/tasks/api-task-061.md` of musicindex-lib, section "Changes For The Apps At The Pin".
- Change: `app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt`,
  `app/src/test/java/org/rainbrook/rainbrook/boost/AutoBoostModelTest.kt`, `AGENTS.md` and
  `scripts/build-musicindex-ffi.sh`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Play values state | reuse | build/musicindex-ffi/gen/uniffi/musicindex_ffi/musicindex_ffi.kt | `BoostPlayValues` of the lib keeps the read result of each play and gives the rules A to I of api task 061. |
| Value read of a play | extend | app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt | The model keeps the async read and the read job, and gives the result to `readFeed` or `readLibrary`. |

## Design

1. The model keeps one `BoostPlayValues` object. `startOnDemandPlay` calls `start` first, because the model can
   always start the read at that time. Only a true start reads the value.
2. The read gives its result to `readFeed` with the feed read and the track value payload, or to `readLibrary` for a
   private key.
3. The heart and the line take `hasValue`. The manual target comes from `manualTarget`. The override rows and the
   amount take `value`.
4. `onDemandMoment` continues only when `moment` gives true. It waits for the read job, calls `end` and decides with
   the value that `end` gives.
5. `playRecords` keeps only the queue item and the read job. `PlayRecord.value`, `PlayRecord.hasMoment`,
   `startedPlayIds` and the `payload.takeIf { read != null }` gate are deleted.

## Acceptance Criteria

Mechanical:

1. `payloadWithNoPayableDestinationGivesNoManualTarget`: a payload with the lib placeholder title is not payable, and
   the model gives no manual target and no override rows for it.
2. The other tests of `AutoBoostModelTest` pass with no change to their assertions.
3. `scripts/check.sh` passes.

Visual: none. The on-demand boost walk of the last walk series examines the heart and the boost sheet.
