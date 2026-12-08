# ADR 0003: The Navigation, The Player And The Back Behavior

- Status: Proposed on 2026-12-08. The operator has not accepted it. §Open Points gives the questions.
- Date: 2026-12-08
- Owner: operator
- Bar: crosses modules. The record sets the frame of each screen of the app: the top-level destinations, the mini
  player, the player screen, Settings and the back behavior. Each subsequent screen task uses it.
- Uses: Rainbrook ADR 0040 §The tabs, §The player screen and §The message of an action, Rainbrook ADR 0037 §The
  tabs item 4, and Rainbrook ADR 0044. musicindex ADR 0117 R-CORE-4, musicindex ADR 0125 R-VIEW-2 and R-API-2
  item 3, and musicindex ADR 0087 R-WORD-13. ADR 0002 R-FDROID-2 of this app.
- Source: the orchestrator brief of 2026-12-08. The Rainbrook port status in `~/build/musicindex-research`
  (`research_notes/client-apps/rainbrook-port-status.md`). Its rows give the mini player defect of Rainbrook
  `8d2c686` and operator finding 11 of 2026-12-07.
- Class: situational. Supersede this record when the app gets a different set of top-level destinations, a different
  primary screen or a different player form.

## Terms

- A **top-level destination** is a screen that the navigation bar opens. The iPhone app calls it a tab. It is an
  established Android term.
- The **navigation bar** is the Material 3 bar at the bottom of the screen with one item for each top-level
  destination. The **navigation rail** is the same control as a vertical bar at the side of a wide window. They are
  established Material 3 terms.
- A **back stack** is the list of the screens that the listener opened in one destination. A back event removes the
  last screen. It is an established Android term.
- **Predictive back** is the Android back gesture that shows the previous screen while the finger moves. The listener
  can cancel the gesture. It is an established Android term.
- The **top app bar** is the Material 3 bar at the top of a screen with the title and the actions. The **Up button**
  is the arrow at its start that goes back one screen in the same destination. They are established Android terms.
- A **window size class** is the Material 3 width group of a window: compact, medium or expanded. It is an
  established Android term.
- The **mini player** is the row above the navigation bar that shows the loaded source. It is a project term from
  Rainbrook ADR 0040 item 2.
- **TalkBack** is the screen reader of Android. It is the Android equal of VoiceOver. It is an established term.

## Context

On 2026-12-08 the app has one screen (`MainActivity.kt`, `PlayerScreen`). The screen has a segmented button row with
the two stations of `Station.all`, the station name and the artwork. Below them are the track lines, the main button
**Play** or **Stop**, the status line and the debug line of `ValueProbe`. The app has no navigation library.

musicindex ADR 0125 R-API-2 item 3 puts the search list of the crate `musicindex-api` on the first browse screen of
this app. That screen comes after this record. R-VIEW-4 item 2 gives the sequence of the subsequent lists: the Live tab, the
Library lists, the feed page and the track page. musicindex-lib `2417710` has the search list. It is not pushed.

Rainbrook for iPhone is the example app (`project-baseline` skill, "Rainbrook Is The Example Client App"). Its
ADR 0040 §The tabs gives four tabs, in this sequence: **Live**, **Library**, **Playlists** and **Search**. **Live**
is the start tab. The mini player is above the tabs. Each tab has its own navigation stack.

On the iPhone, Settings is a sheet from a button at the top of each tab root. The player screen is a sheet with a
close button.

Android has a system back action and the Material 3 navigation components. An iPhone has neither. The Android rules
in this record come from these sources. This session did not read the pages again on 2026-12-08. The first navigation
task examines each rule against the current page.

- The Android page "Principles of navigation": a fixed start destination, and back and Up give the same result in
  the app.
- The Material 3 pages of the navigation bar and the navigation rail: 3 to 5 destinations, an icon and a label for
  each item, and a rail in a wide window.
- The Android page of predictive back: the app uses the AndroidX back API and does not intercept the back key.

The iPhone app had a defect on 2026-12-07: the mini player covered the selection bar of a page. Rainbrook `8d2c686`
put the mini player in the bottom inset of each page. This record takes that result from the start.

## Decision

### R-NAV-1: The top-level destinations

1. The app has four top-level destinations, in this sequence: **Live**, **Library**, **Playlists** and **Search**.
   They are the tabs of Rainbrook ADR 0040 item 1.
2. **Live** is the start destination. A cold start of the app opens the root of **Live**.
3. A destination shows in the navigation bar only when its screen ships. The app shows no empty destination and no
   "Coming soon" screen. §Open Points item 1 gives the first set.
4. The app keeps the sequence of item 1 when a destination ships. A new destination does not move the other
   destinations.

### R-NAV-2: The navigation bar and the navigation rail

1. In a compact window, the destinations are in the Material 3 navigation bar at the bottom of the screen.
2. In a medium or expanded window, the destinations are in the navigation rail at the start side. The app uses
   `NavigationSuiteScaffold` of Material 3, which selects the bar or the rail from the window size class.
3. Each item has an icon and a label. The label always shows, also on an item that is not selected.
4. The selected item has the Material 3 active indicator. TalkBack reads the label and the selected state.

### R-NAV-3: The back stack of each destination

1. Each destination has its own back stack (Rainbrook ADR 0037 §The tabs item 4).
2. A change of destination keeps the back stack and the scroll position of the destination that the listener
   leaves. When the listener comes back, the same page shows at the same position.
3. A tap on the selected item goes back to the root of that destination. A tap on the item at the root scrolls the
   root list to the top.
4. The app keeps the back stacks, the selected destination and the open state of the player screen. They survive a
   rotation, a change of the window size and the end of the process by the system.

### R-NAV-4: The top app bar

1. The root screen of each destination has a top app bar with the title of the destination.
2. When Settings exists, the top app bar of each root has the Settings action at its end: an icon with the TalkBack
   label **Settings** (Rainbrook ADR 0040 item 3).
3. A page that the listener opened from a destination has the Up button in the place of the title start. The Up
   button removes the last page of the back stack of that destination. It gives the same result as the system back
   action on that page.

### R-NAV-5: The mini player

1. The mini player shows above the navigation bar while a source is loaded. In the rail layout, it is at the bottom
   of the content area, at the end side of the rail.
2. It shows the artwork, the title and the artist of R-NAV-6 item 3, and the main control. **Boost** comes with the
   wallet screens (Rainbrook ADR 0040 item 2). This record does not add it.
3. A tap on the artwork or on the text opens the player screen. TalkBack reads the title, the artist and the action
   **Open player**.
4. The mini player is in the bottom inset of each page. A page scrolls its last row above the mini player, and the
   mini player covers no control of a page.
5. The mini player shows on each destination and on each page of a destination. It does not show on the player screen
   and on Settings.

### R-NAV-6: The player screen

1. The player screen is a full-screen layer above the destinations. It is not a page of a destination back stack.
   It covers the navigation bar and the mini player.
2. It opens from the mini player, from a tap on the media notification, and from a tap on the lock screen controls.
3. It shows the items of Rainbrook ADR 0040 item 39 that the app has: the artwork, the title, the artist, the status
   line and the controls. Subsequent records add the other items.
4. It closes in three ways: the close button at the start of its top bar, the system back action, and a drag down of
   the screen. The close button is an arrow down with the TalkBack label **Close player**.
5. When it closes, the destination and the page under it show as before. A close does not stop the playback.

### R-NAV-7: Settings

1. Settings is a full-screen layer above the destinations, with its own back stack. It is not a bottom sheet.
2. The root of Settings has the Up button and the title **Settings**. It has no **Done**, because each change applies
   at once (Rainbrook ADR 0040 items 13 and 16).
3. The back action on the root of Settings closes Settings. The screen that opened Settings shows again.

### R-NAV-8: The back action

On each back action, the app does the first step of this list that applies:

1. An open menu, dialog or bottom sheet closes.
2. While the on-screen keyboard shows, the system closes the keyboard. The text of the field stays.
3. A selection of rows ends, as **Done** of Rainbrook ADR 0044 item 19 does.
4. The player screen closes (R-NAV-6 item 5).
5. In Settings, the last screen of the Settings back stack closes. On the root of Settings, Settings closes.
6. In a destination, the last page of its back stack closes.
7. On the root of a destination that is not **Live**, the app selects **Live**. The back stack of the other
   destination stays.
8. On the root of **Live**, the app does not handle the back action. The system moves the app to the background.

These conditions apply to each step:

- A back action does not stop the playback. When the app goes to the background, the playback continues in
  `PlaybackService`, and the media notification stays.
- A back action does not delete an item and does not change a setting.
- A back action is a navigation. It removes the message of Rainbrook ADR 0040 item 64, as each navigation does.
- The app uses the predictive back API of AndroidX for each step that the app handles. The app does not override
  `onBackPressed` and does not read `KEYCODE_BACK`.

### R-NAV-9: The start of the app

1. A tap on the media notification or on the lock screen controls opens the app with the player screen open. Under
   it, the last destination and page show. `PlaybackService` gives this intent as the session activity of the media
   session.
2. A tap on the launcher icon shows the app as the listener left it. After the end of the process, R-NAV-3 item 4
   applies.

### R-NAV-10: The station player of today

The one screen of today goes into the frame of this record in the first navigation task:

1. The segmented button row of the stations becomes the **Stations** section of the **Live** root. A row shows the
   name of the station. A mark shows the selected station. A tap on a row selects the station and plays it
   (Rainbrook ADR 0040 item 6). The station editor, **Add Station** and the delete are not in this record.
2. The artwork, the title lines, the main control and the status line go to the player screen (R-NAV-6).
3. The mini player shows when a station is loaded (R-NAV-5).
4. The other sections of the Live tab of Rainbrook ADR 0040 item 5 come with the Live tab list of `musicindex-api`
   (musicindex ADR 0125 R-VIEW-4 item 2).
5. §Open Points item 4 gives the place of the debug line of `ValueProbe`.

### R-NAV-11: The owner of the navigation state

1. The app owns the navigation state. It is a part of the screens that the app keeps (musicindex ADR 0117 R-CORE-4,
   ADR 0125 R-VIEW-2 item 2). No crate holds it.
2. A plain Kotlin class holds the navigation state: the selected destination, the back stack of each destination,
   the open state of the player screen and of Settings. It has no Android type, so a JVM unit test can run it.
3. Each back step of R-NAV-8 is a function of that class. The Compose layer calls the function and draws the result.
4. A destination screen gets its rows from the view model of the crate (musicindex ADR 0125 R-VIEW-1). The
   navigation class gives the crate the events "closed", "app paused" and "app resumed" of R-VIEW-3 item 2 when a
   screen leaves the back stack, and when the app goes to the background and comes back.
5. Each library of the navigation comes from the Google Maven repository or from Maven Central (ADR 0002
   R-FDROID-2).

### R-NAV-12: The shown words

1. Each label of a destination, each title and each TalkBack label of this record is a string resource.
2. Each new shown word gets a glossary row or entry in `~/build/musicindex/docs/glossary.md` before it ships
   (musicindex ADR 0087 R-WORD-13). §The New Shown Words lists them.

### Durable And Situational Rules

Each rule of this record is situational. Each rule describes the destinations and the player form of 2026-12-08.
R-NAV-8 follows the Android back rules, but its steps name the screens of this design.

## Where Android Differs From The iPhone

| Item | iPhone (Rainbrook ADR 0040) | Android (this record) | Cause |
| --- | --- | --- | --- |
| Tab control | Tab bar at the bottom | Navigation bar, or a rail in a wide window | Material 3 |
| Back | No system back. A swipe from the edge closes one page. | The system back action and predictive back, R-NAV-8 | Android back rules |
| Back on a tab root | No action | Selects **Live**, then the app goes to the background | Android fixed start destination |
| Page back | Back button at the top | Up button, with the same result as system back | Android Up rule |
| Player screen | A sheet with a close button and a swipe down | A full-screen layer with a close button, back and a drag down | Material 3 has no sheet that covers the full screen with a stack |
| Settings | A sheet with **Done** | A full-screen layer with Up and back, no **Done** | Android settings screens have no **Done** |
| Wide window | The same tab bar | The navigation rail | Material 3 window size classes |
| Notification tap | Opens the app | Opens the player screen | Media3 session activity |

The destinations, their sequence, the start destination, the mini player content and the separate back stacks are
the same as on the iPhone.

## Alternatives Considered

### A navigation drawer

Material 3 puts 5 or fewer destinations in a navigation bar. A drawer hides the destinations behind a menu. The
iPhone app shows them at all times.

### The player screen as a page of the destination stack

Back would close the player, but a change of destination would hide it. Then the listener cannot find the player from
a different destination. The player belongs to no destination.

### The player screen as a modal bottom sheet

A Material 3 modal bottom sheet does not cover the full screen in a compact window, and it has no stack for the
**Up Next** queue of Rainbrook ADR 0034. A full-screen layer with a drag down gives the same gesture.

### Back on a destination root goes to the previous destination

The listener cannot know the sequence of the changes. The Android rule of one fixed start destination gives one
known result.

### Show the four destinations from the start

A destination with no screen is a dead control. The drunk user design skill says that each control must do what it
shows. The app adds a destination when its screen ships.

## Consequences

- `MainActivity.kt` gets a navigation frame. The one `PlayerScreen` divides into the **Live** root and the player
  screen.
- The app gets one navigation library and the Material 3 adaptive navigation suite. The F-Droid build recipe gets
  these dependencies from the Google Maven repository.
- `PlaybackService` gets a session activity intent.
- Each subsequent screen task cites this record for its place in the frame.
- The rail layout of a wide window needs one visual check on a tablet emulator.

## The New Shown Words

The glossary has no row or entry for these words. Each one needs it before it ships (musicindex ADR 0087 R-WORD-13).
The musicindex session adds them.

| Word | Where | Note |
| --- | --- | --- |
| Playlists | Label of a destination | The glossary entry "Queue, Public, Personal" names the Playlists tab in its text, but no entry has the word as a shown word. The row "Playlist" names a feed with the medium `musicL`, which is a different item. |
| Settings | TalkBack label of the action, title of the Settings root | No entry. |
| Open player | TalkBack action of the mini player | Android only. |
| Close player | TalkBack label of the close button of the player screen | Android only. |
| Live (the tab) | Label of a destination | The row "Live, Live item, Live now" names `podcast:liveItem`. The musicindex session decides if the tab name needs an entry of its own. The **Live** tab also holds **Stations**, which are not live items. |

The words **Play**, **Stop**, "Stopped", "Connecting…", "Playing" and the error line of `strings.xml` show today.
The glossary has no entry for them. This record does not add them, but the musicindex session must know about them.

## Open Points

1. The first set of destinations. The first browse screen is Search (musicindex ADR 0125 R-API-2 item 3). The
   station list of today goes to **Live** (R-NAV-10).
   - A: show **Live** and **Search** in the navigation bar. Good: each item works, and the frame of the four
     destinations is ready. Bad: Material 3 asks for 3 to 5 items, and a bar with 2 items is a deviation until
     **Library** ships.
   - B: show the four destinations, with an empty state on **Library** and **Playlists**. Good: the bar is complete
     from the start. Bad: two dead controls. This is against R-NAV-1 item 3.
   - C: no bar until **Library** ships. **Live** has a search action in its top app bar. Good: no deviation. Bad:
     the search action moves to the bar later, and the listener learns two places.
   - Recommendation: A. **Library** comes third in the sequence of R-VIEW-4 item 2, so the deviation is short.
2. The navigation library.
   - A: Navigation 3 (`androidx.navigation3`). The app owns the back stack as a list, which R-NAV-11 item 2 needs.
     Good: the state is plain data and a JVM test can run it. Bad: a newer API with fewer examples.
   - B: Navigation Compose (`androidx.navigation:navigation-compose`) with a typed route for each screen. Good: an
     old and known API, and the separate back stacks of R-NAV-3 come from `saveState` and `restoreState`. Bad: the
     library owns the back stack. The plain class of R-NAV-11 item 2 must copy it or wrap it.
   - C: no library, only the plain class and `AnimatedContent`. Good: no dependency. Bad: the app writes the saved
     state, the predictive back animation and the list of each screen state.
   - Recommendation: A. The task packet pins the version and confirms that it is stable on 2026-12-08.
3. The dismiss of the mini player. Rainbrook operator finding 11 of 2026-12-07 is open: the iPhone app has no
   control that closes the mini player.
   - A: follow the iPhone decision when the operator makes it. Until then, the mini player shows while a source is
     loaded. Good: one rule for the two apps. Bad: the Android listener can swipe away the media notification and
     still see the mini player.
   - B: a drag of the mini player to the side stops the playback and unloads the source, with **Undo** in the place of
     the mini player. Good: a common Android pattern. Bad: the two apps differ until the iPhone decides.
   - Recommendation: A, because finding 11 owns the subject. The swipe of the notification gets the same result as
     the iPhone decision.
4. The debug line of `ValueProbe`. Visual item 3 of ADR 0001 §How This Decision Is Checked reads it on the screen.
   - A: move it to the end of the **Live** root, below **Stations**, until Settings has **Diagnostics** (Rainbrook
     ADR 0040 item 30). Then it moves to **Diagnostics**. Good: the check of ADR 0001 stays possible, and the player
     screen has no debug text. Bad: a debug line on the start screen for a time.
   - B: keep it on the player screen. Good: no change. Bad: the main screen of the playback shows a debug number.
   - C: delete it. `AmountCasesTest` and `NwcUriCaseTest` prove that the binding loads. Good: no debug text. Bad:
     the check of ADR 0001 changes, and a person loses a fast sign that the native library loaded on a device.
   - Recommendation: A.

## Acceptance Criteria

### Mechanical

Each criterion is a JVM unit test of the navigation class of R-NAV-11 item 2, unless it names a different check.

1. The navigation class gives the destinations of the first set, in the sequence of R-NAV-1 item 1, and **Live** is
   selected after a cold start.
2. A change of destination and a change back give the same back stack as before (R-NAV-3 item 2).
3. A tap on the selected destination with two pages in its back stack gives the root. A second tap gives the event
   "scroll to top" (R-NAV-3 item 3).
4. The back function gives each step of R-NAV-8, in sequence. A state with the player screen open and two pages in a
   destination needs three back actions to reach that destination root. A back action on the root of **Search**
   selects **Live**. A back action on the root of **Live** gives "not handled".
5. No back step changes the playback state. The test gives a fake player and finds no call.
6. When a page leaves the back stack, the class gives the event "closed" for its view model (R-NAV-11 item 4).
7. The saved state of the class gives the same state after a restore (R-NAV-3 item 4).
8. `grep` finds no `onBackPressed` and no `KEYCODE_BACK` in `app/src/main` (R-NAV-8). The gate runs this check.
9. `scripts/check.sh` passes.

### Visual

A person must examine these items on a device or on an emulator. Report each item as open until a person does that
check.

1. The navigation bar shows the first set of destinations, each with an icon and a label.
2. On a tablet emulator in landscape, the destinations are in a rail at the start side.
3. A tap on a station plays it, and the mini player shows above the bar with the artwork, the title and the main
   control.
4. A tap on the mini player opens the player screen. The close button, the back gesture and a drag down each close
   it. The playback continues.
5. The back gesture on the player screen shows the predictive back preview of the screen under it.
6. On the root of **Search**, back selects **Live**. On the root of **Live**, back moves the app to the background,
   and the playback and the media notification continue.
7. A tap on the media notification opens the app with the player screen open.
8. The last row of a long list scrolls above the mini player. The mini player covers no control.
9. TalkBack reads each destination label, **Open player** on the mini player and **Close player** on the close
   button.
