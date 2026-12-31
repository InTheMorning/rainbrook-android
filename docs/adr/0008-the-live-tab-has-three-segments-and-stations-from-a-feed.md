# ADR 0008: The Live Tab Has Three Segments And Stations From A Feed

- Status: accepted. It applies musicindex ADR 0140, which the operator accepted on 2026-12-11. The orchestrator
  session relayed the parity step 4 brief on 2026-12-11. The orchestrator choices and the website session choices of
  musicindex ADR 0140 are open for the operator. No test enforces each rule, so this record stays current.
- Date: 2026-12-11
- Revised: 2026-12-11. R-LIVE-4 item 2 uses the live value event of musicindex-lib b9ca06b.
- Revised: 2026-12-19. R-LIVE-5 item 2 and the mechanical criterion 1 give a new install an empty station list.
- Revised: 2026-12-28. R-LIVE-3 items 2 to 5 and 7 have the station row of musicindex ADR 0140 R-STATION-5.
- Revised: 2026-12-27. R-LIVE-2 item 4 and R-LIVE-3 item 2 have the row parts of musicindex ADR 0172 R-PUSH-11.
- Revised: 2026-12-24. R-LIVE-4 item 1 gives the selected stream of a typed station (musicindex ADR 0165 R-SELECT-6).
- Owner: musicindex ADR 0140 owns each rule that this record restates. This record owns only the items that name
  this app in their text.
- Bar: crosses repositories. The rules come from musicindex ADR 0140, and the crate `musicindex-api` of musicindex-lib
  holds the logic. An agent can also make the opposite choice by mistake. Without this record, an agent can write a
  Kotlin copy of the station rules. An agent can also keep the fixed station list in the code.
- Changes: [ADR 0004](archive/0004-design-b-the-tabs-the-library-and-the-back-behavior.md) R-NAV-10. The Live root has three
  segments, and the station list is in **My Stations**.
- Uses: musicindex ADR 0117 R-CORE-1 and R-CORE-4, musicindex ADR 0121 R-IO-1 and R-IO-2, musicindex ADR 0125 R-VIEW-1,
  musicindex ADR 0174 R-NOTICE-2, and [ADR 0007](0007-a-removal-shows-the-undo-pill.md) of this app. Rainbrook ADR
  0051 is the example.
- App session choices, open for the operator, 2026-12-11: R-LIVE-4 item 3, and R-LIVE-5 item 1.
- Operator choice, 2026-12-19: R-LIVE-5 item 2. The app adds no default station. A new install showed the two
  stations of the operator to a different person.

## Terms

- A **segment**, a **station from a feed** and a **typed station** have the meanings of musicindex ADR 0140 §Terms.
- The **crate station list** is `StationList` of the module `station` of `musicindex-api`. It is a project term.

## Context

Before this record, the Live root showed two stations that the code fixed (`Station.all`). The app had no station
editor and no section from the index. musicindex-lib `0889329` gives `LiveTabList` with `LiveSegment` and
`LiveSegmentView`, and the crate station list (musicindex-lib api task 027).

The crate has no rule at this time that changes the live values of a live item into a relay event (Rainbrook ADR 0032 items
13 to 15). The orchestrator gave that move to musicindex-lib on 2026-12-11.

## Decision

### R-LIVE-1: The segments

1. The Live root has a segmented control with the segments of `LiveTabView.segments`, in that sequence: **My
   Stations**, **Music** and **Podcasts** (musicindex ADR 0140 R-LIVETAB-1). The app shows `LiveTabView.segment`.
2. The app stores the segment that the person selected last, in the key `rainbrook.live.segment`. When the Live root
   opens, the app sends `Segment` with the stored segment before `Open`. With no stored segment, the app sends no
   `Segment`, and the crate shows **Music**.
3. The app gives the time to the crate in each event, and the crate starts each read (R-LIVETAB-2 item 2).
   `ListRunner` runs the effects of `LiveTabList`.

### R-LIVE-2: Music and Podcasts

1. **Music** shows `LiveTabView.music`, and **Podcasts** shows `LiveTabView.podcasts`. Each shows **Live now**, then
   **Starting soon**, in the sequence of the crate. A section with no row does not show. With no row in the two
   sections, the segment shows "Nothing is live or starting soon.", the text of Rainbrook ADR 0051 item 5.
2. The segment shows the filter note of `LiveSegmentView.filter` and the failure text of its `state`, as Search does.
3. A row has **Play** when `canPlay` is true. A row shows the live dot and **Live now** only when `showsLiveDot` is
   true (R-LIVETAB-3 items 1 and 4).
4. A row has a plus when `added` is false, and a check mark when it is true. The row shows no word, and **Add** and
   **Added** are the spoken names (musicindex ADR 0140 R-LIVETAB-5). **Add** sends `AddFeed` to the crate station
   list with the feed GUID, the group, the live item GUID, the feed title and the image of the row. A row
   with no feed title gives its own title. **Added** is not active (R-LIVETAB-3 items 2 and 3). The bell is before
   **Add** (musicindex ADR 0172 R-PUSH-7).
5. After each change of the station list, the app sends `Stations` with `StationListView.feedGuids` to `LiveTabList`.

### R-LIVE-3: My Stations

1. **My Stations** shows the station list first. Under it, it shows **Live now**, **Starting soon**, **Recently
   live** and **New from your artists** of the followed feeds (R-STATION-1 items 1 and 3). The app gives the
   followed feeds and artists of `LibraryView` in `Open` and `Follows`. A section with no row does not show, except
   the station list.
2. The station list shows the rows of `StationListView` in its order. A row has the form of musicindex ADR 0140
   R-STATION-5. **Playing** comes from the player state `Playing`, so a pause and a wait for the connection do not
   show it (session choice, open for the operator, 2026-12-28).
3. A tap on a row with `canPlay` sends `Select` and `Play`. A row without `canPlay` has no tap. It can show **Next** or
   **Off air** (R-STATION-5 item 6).
4. The plus in the header of **Stations** opens an empty station editor page in the Live back stack. The editor has the
   fields of Rainbrook: **Station name**, the stream, the alternate stream and the live value address. The crate
   checks the fields, and `stationErrorText` with the app name "Rainbrook" gives the error text. The crate error
   `ListFull` shows in the same way.
5. ⋯ of a typed station opens its editor, and the editor has **Delete Station**. ⋯ of a station from a feed has **Go to
   Show**, **Delete Station** and **Report This Content** (R-STATION-5 item 7). For a station of the group `music`, **Go
   to Show** opens the release page. The word for that station is open for the operator.
6. A delete shows the undo pill of ADR 0007. **Undo** sends `Restore` with the `StationDeletion` of the crate.
7. When **My Stations** opens, the app sends `Open` to the crate station list. The crate then reads the feeds again each
   60 s (R-STATION-2 item 2). When the list leaves the screen, the app sends `Close`, which ends these reads. While a play
   waits for its feed, `Close` waits until the play starts or fails.

### R-LIVE-4: Playback

1. The play result of the crate gives the streams, the live values and the `trackInfo` of the station. The app plays
   the first stream, and the source trial can play the next stream (musicindex ADR 0150). A typed station with two
   streams starts with the stream that the listener selected (musicindex ADR 0165 R-SELECT-6).
2. For a typed station, `trackInfo` gives the relay event. For a station from a feed and a row of **Music** or
   **Podcasts**, the live values give the event through `planLiveItem` of the crate. The app reads the document of a
   `musicindex` value and gives the answer to `resolveLiveItemDocument`. The crate selects the source, relay or
   Socket.IO, with `decideLiveSource` when the event does not give it (Rainbrook ADR 0032 items 13 to 15 and rule 3).
   With no event, the lines come from the ICY text.
3. A tap on **Play** of a **Music** or **Podcasts** row plays the stream of the row. The row is not a station, so it
   does not change the selected station.

### R-LIVE-5: Storage

1. The app keeps the stored text of the crate station list (`toJson`) in the key `rainbrook.stations`, and the
   selected id in the key `rainbrook.selectedStationID`. The app writes them when a result has `changed` true. The
   app keeps no station rule (musicindex ADR 0117 R-CORE-1, R-STATION-4 item 2).
2. With no stored station text, the app starts with an empty crate station list and writes nothing. The app adds
   no default station. The person adds each station with **Add Station** or with **Add** on a live row.

### Durable And Situational Rules

Each rule of this record is situational. It describes one design of the Live tab. Delete it when that design goes out.

## Alternatives Considered

### Keep `Station.all`, and add the stations from a feed in Kotlin

The change is then smaller. But musicindex ADR 0140 R-STATION-4 puts the station rules in the crate, and the iPhone app
uses the same rules.

### A Kotlin copy of the live value plan of Rainbrook

A station from a feed then shows the relay lines now. But it is a Kotlin rule that the iPhone app also has (musicindex
ADR 0117 R-CORE-1 item 4). The orchestrator gave the move to musicindex-lib.

## Consequences

- The Live tab opens on **Music** the first time. A person who follows artists selects **My Stations** to see the
  followed sections.
- Each play of a station from a feed needs a read of the index.
- A station from a feed and a live row show no relay lines until the crate gives the live value event.

## Acceptance Criteria

### Mechanical

1. A unit test: with no stored station text, the store gives an empty crate station list with no selected station,
   and it writes nothing (R-LIVE-5 item 2).
2. A unit test: the stored segment gives a `Segment` event before `Open`, and no stored segment gives no `Segment`
   event (R-LIVE-1 item 2).
3. A unit test: `Segment` with **My Stations** before `Open` gives the followed sections (R-LIVE-3 item 1).
4. A unit test: **Add** on a row gives a station from a feed in the station list, and the row then has `added` true
   (R-LIVE-2 items 4 and 5).
5. A unit test: the play result of a typed station gives its relay event. The media item of a station from a feed
   and of a live row keeps its live values. `LiveValueSourceTest` gives the event of a document and the source of a
   probe (R-LIVE-4 item 2).
6. A search for the earlier fixed list gives no line: `git grep -n "Station.all" app/src` (R-LIVE-5 item 1).

### Visual

These checks need a person with an Android phone:

1. The segmented control with three segments, and with two segments on a node with no group `podcast`.
2. A row of **Music** and a row of **Podcasts** with the plus, and the same rows with the check mark after the tap.
3. A station from a feed that is off air.
4. A typed station and a station from a feed in **My Stations**.
5. The followed sections under the stations.
6. A station from a feed or a live row with a live value shows the lines of the relay or of Socket.IO.
