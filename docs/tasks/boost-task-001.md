# Boost Task 001: The Station Override Target Is The Station That Plays

Owner: Rainbrook ADR 0047 §Overrides. This task is a defect correction and has no ADR.

Source: a message from the orchestrator session on 2026-12-18.

Status: done on 2026-12-18.

Operator choice, 2026-12-18: the station override target of an auto-boost amount is the station that plays, from
`PlayingShowSource`. When no station plays, the amount has no station target. The selected station of the list can
stay as the label of the override rows. Rainbrook on iPhone makes the same change.

## Defect

`AutoBoostModel` took the station override target from `StationsModel.shared.selected`. While a live item played and
"home HLS" was selected, an override of "home HLS" applied to the boosts of the live item. An override "Never" stopped
those boosts.

## Files

- Read: `app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt` and
  `app/src/main/java/org/rainbrook/rainbrook/player/MediaItems.kt`.
- Change: the files above, `app/src/main/java/org/rainbrook/rainbrook/boost/BoostShowSource.kt`,
  `app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt`,
  `app/src/test/java/org/rainbrook/rainbrook/boost/AutoBoostModelTest.kt` and
  `app/src/test/java/org/rainbrook/rainbrook/player/PlayTickGateTest.kt`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Playing source | extend | app/src/main/java/org/rainbrook/rainbrook/boost/BoostShowSource.kt | `PlayingShowSource` gets the ID of the station that plays. |
| Auto-boost model | extend | app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt | The override target comes from the playing source. |
| Media item source | extend | app/src/main/java/org/rainbrook/rainbrook/player/MediaItems.kt | `playingShowSource` gives the media ID of a station item. |

## Design

1. `PlayingShowSource` has `stationId`. `playingShowSource` sets it to the media ID of a station item. A live item
   and a queue item have no station ID.
2. `AutoBoostModel` has no `stationId` argument. The amount and the override rows of the boost sheet use
   `PlayingShowSource.stationId`.
3. The override rows keep the selected station name as their label.

## Acceptance criteria

Mechanical:

1. `AutoBoostModelTest.selectedStationOverrideDoesNotApplyToALiveItem`: a live item plays, and "home HLS" is
   selected with the override "Never". The boost uses the default amount, then the release amount. The override
   rows have no station target.
2. The same test: when "home HLS" plays, its override "Never" applies.
3. `scripts/check.sh` passes.

Visual: none.
