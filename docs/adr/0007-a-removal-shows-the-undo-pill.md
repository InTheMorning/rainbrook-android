# ADR 0007: A Removal From The Library Shows The Undo Pill

- Status: Accepted on 2026-12-11. The operator selected the pill, option A of musicindex ADR 0139. The orchestrator
  session relayed the selection. No test enforces each rule, so this record stays current.
- Date: 2026-12-11
- Revised: 2026-12-28. The record cites musicindex ADR 0174, which supersedes musicindex ADR 0139. R-UNDO-1 item 3
  changes, and R-UNDO-4 is new.
- Owner: operator
- Bar: crosses repositories. This record adopts musicindex ADR 0174 for this app.
- Uses: musicindex ADR 0174 R-NOTICE-2 and R-NOTICE-4 to R-NOTICE-6, musicindex ADR 0117 R-CORE-1 items 4 and 5, and musicindex ADR
  0026 R-NOTICE-1.
- App session choice, open for the operator, 2026-12-11: R-UNDO-2 items 2 and 3, and R-UNDO-3 item 2.

## Context

musicindex ADR 0174 R-NOTICE-2 gives the undo pill to the two phone apps. `PillModel` of musicindex-lib has the pending
undo and the texts. This app keeps the timer, the pill and the data that it puts back.

A track removal can change many items. The crate removes the release that has the track, and it keeps the other tracks
of that release as single tracks. The crate has no event that puts back this earlier state.

## Decision

### R-UNDO-1: The removals with a pill

1. Each removal of a release or a track from the Library shows the undo pill. The release page and the rows of Search and
   the Library have these removals.
2. A removal that changes nothing shows no pill.
3. **Play Next** and **Add to Queue** show the short pill for one track (musicindex ADR 0174 R-NOTICE-4).

### R-UNDO-2: What Undo puts back

1. **Undo** puts back each removed item, its position and its state. After a track removal, the release is a release
   again.
2. An item that the person added after the removal stays after **Undo**. It is after the items of the earlier state.
3. The app writes `library.json` one time for one **Undo**. Thus an app that stops during the undo loses no item.

### R-UNDO-3: The time of the pill

1. Without a screen reader, the time is the larger value of 10 seconds and the recommended time of the Android
   accessibility settings. With TalkBack, the pill stays until the next action.
2. The next action is an addition, a follow, an unfollow, or a start or a stop of the playback on a screen of the app.
   A navigation and a scroll are not the next action, because the pill stays across a navigation (musicindex ADR 0174
   R-NOTICE-2 item 5). A control outside the app, such as a headset button, is also not the next action.
3. The undo ends when the process lifecycle of the app stops. A rotation does not end it.

### R-UNDO-4: The undo of an addition

musicindex ADR 0174 R-NOTICE-6 gives the rules of the addition pill. These items are for this app:

1. The app keeps the data of an addition apart from the data of a removal, because the two undos can be pending at the
   same time.
2. The app gives all the tracks of an action to the download model, also a track that has a download. The model starts
   no second job for that track, and the undo of an earlier action needs the request.

### Durable And Situational Rules

Each rule of this record is situational. A record that supersedes musicindex ADR 0174 supersedes this record.

## How This Decision Is Checked

Mechanical:

1. A removal and an **Undo** give the same bytes of `library.json` as before the removal, for a file that this app
   wrote. The cases are a release, a track of a release and a single track.
2. An item that the person added after the removal stays after **Undo**.
3. A removal that changes nothing gives no pill. A second removal replaces the first undo.
4. The end of the time removes the pill, and the background ends the undo.
5. The undo of an addition removes only the added items. The undo of a removal stays pending at that time.

Visual, for the operator:

1. After a removal on the release page, the pill is above the mini player, and the list does not move. On the player
   screen, the pill is above the lower edge (musicindex ADR 0174 R-NOTICE-2 item 4).
2. With TalkBack, the app announces the pill, the focus does not move, and the pill stays until the next action.
