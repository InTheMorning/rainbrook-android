# Task live-push-004: The Bells, The Page Notifications And The Start Times

- Status: done on 2026-12-27. The visual criteria are open.
- Library: musicindex-lib `a666786f6d96bfbcd971ac082dbe167d880656d5`
- Date: 2026-12-27
- Owning decision: musicindex ADR 0172 R-PUSH-6 item 6, R-PUSH-7 and R-PUSH-11
- Mockup: `../musicindex-research/research_notes/ui-design/mockups/live-reminders/android.png`, frames 2 to 9
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`. Read `~/.agents/skills/drunk-user-design/SKILL.md` first.

## Goal

A person turns the push of a show on with a bell in the Live tab. The Settings page **Notifications** has the two
switches and the list of the shows with the bell on.

## Work

The main session sets the lib revision, builds the binding and adds `res/drawable/notifications_default.xml` and
`res/drawable/notifications_fill1.xml` before the run.

### 1. The push center

- `setBell` gets the feed title and gives it to `PushEvent.SetBell`. Each present call and test changes.
- `setBell`, `setStations` and `setArtists` become suspend functions that give a Boolean. The value is true only when
  the center applied the event. The sequence of the serial queue stays. The caller of `PushDebugActivity` changes with
  them.
- The composables get the bell state again after each change of `PushCenter.state`. `PushChoices.bell` gives no value
  when the node has no push or the feed is private. The row then has no bell.

### 2. The change of a bell or a switch

- One function in `push/` does each change to on, for a bell and for a switch. It asks for the system permission with
  `PushPermission`, then sends the event. A change to off asks nothing. The app shows no question of its own.
- `MainActivity` makes the `PushPermission`, because the registration for its result must occur before `onStart`. A new
  activity after a rotation must not lose the change. If the answer cannot arrive, the control stays off.
- With no push service on the phone, a tap on a bell that is off opens the page **Notifications**, which tells the
  cause. It asks for no permission. This is a session choice, as the Boost button with no wallet opens the wallet page.
- After a refusal, the control stays off. Show no new text. The text for that case is open for the operator.
- A second tap has no effect while a change is open.

### 3. The bell in the rows

- A new composable `LiveBell` in `ui/LiveBell.kt`. It shows `notifications_default` in the secondary color when off, and
  `notifications_fill1` in the accent color when on. The target is 48 dp. TalkBack reads a switch with the name of
  `pushBellLabel(title, language)` and its state. The name has no word for on or off, so the switch state gives it.
- `liveRows` shows the bell between the play glyph and **Add**, only with `showsAdd`. The title is
  `row.feedTitle ?: row.title`, because the push is for the feed.
- `LiveModel.add` gives the station the feed title in the same way. A stored station keeps its name. The iPhone app
  makes the same choice.
- The play glyph is in the label of the row and is not a button, because a tap on the label plays. A separate button
  of 48 dp breaks a title in the middle of a word at 360 dp.
- `StationListRow`: a station from a feed has the second line **From a feed**. A typed station has its full stream URL
  on one line, with the end cut. The row has the play glyph of `LiveItemLabel` when `canPlay` is true. A station from
  a feed then has the bell, before ⋯. The check mark, the live dot, **Off air**, the failure text and ⋯ stay.
- At a font scale of 2.0 and a width of 360 dp, the title keeps a readable width and no control leaves the row. Put the
  controls below the text when the row has too little room.

### 4. The start time

- The third line of an upcoming row is `startTimeText(StartTime, language)`. A new function `PageDates.startTime` makes
  the `StartTime` from the start, the present time, a locale and a time zone. `clock` is the time text of `dateTime`,
  with its no-break spaces. `date` uses the skeleton `EEEdMMM`. Each offset is that of the zone at its own time.
- The line has the primary text color and a medium weight. It changes with each new minute while it is visible.
- The line has no year. This applies to each upcoming row, also in **My Stations**.
- Add `api/cases/start-time-cases.json` to `scripts/build-musicindex-ffi.sh` and run its cases in a unit test.

### 5. The pill

- `LibraryContent.bellOn(title, putBack)` sends `PillEvent.BellOn` with a number of `removalNumber`, `undoTime()` and the
  clock. It keeps the number and the action apart from `kept`.
- In `updatePill`, `UndoEnd.PutBack` with the number of the bell runs only that action. It does not read or clear
  `kept`, `pendingDownloads` or `stoppedDownloads`. A pending removal keeps its undo.
- Drop the kept bell when its pill is no longer the pill of the view.
- The action is `PushCenter.undoBell`. It sends `PushEvent.UndoBell`, and the crate puts back the choice from before the
  tap (musicindex-lib `eeb7006`). The spoken name of **Remove** is `pushBellRemoveLabel`. A bell that changes to off shows no pill.
- The pill shows only when `setBell` gives true.

### 6. The Settings root and the page Notifications

- `Page.Notifications` with the saved name `notifications`. `SettingsRows.groups` has it alone, between the group of
  **Saved filter** and the group of **Wallet**. The row has the icon `notifications_default` and no value.
- A new file `ui/NotificationsScreen.kt` with the components of `CardRows.kt` and the switch row of the other pages:
  1. A card with the switches **My stations** and **Artists I follow**. They show `PushView.stationsOn` and `artistsOn`.
  2. The header **Shows with the bell on** and a card with one row for each `PushView.bells`. **Remove** sends
     `PushEvent.RemoveBell` through `PushCenter.removeBell`, and the show follows the two switches again.
     Its TalkBack name has the title. With no bell, the header and
     the card do not show.
  3. The list also shows with the permission off, because the crate keeps it.
  4. The footer text of R-PUSH-11 item 8, always.
- With no push, one text line shows above the switches, and the switches are not active. A node with no push has
  "This node sends no notifications.", and this text goes first. A phone with no push service has the text of R-PUSH-6
  item 6. The list and the footer stay.
- Before the first read of the node, the page shows no such line and the switches are not active.
- The French texts are in `../musicindex/docs/glossary.md`, lines 470 to 481. Add each text to `values` and `values-fr`.
  Add a `values-fr-rCA` text only when it is different.

Do not build a text for the shows above the limit (`left_out`), a text after a refused permission, or a message after
**Remove**. The three are open for the operator. Write no push data to a log (R-PUSH-9 item 7).
Do not change ADRs or `AGENTS.md`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Push choices and registration | extend | app/src/main/java/org/rainbrook/rainbrook/push/PushCenter.kt | A change gives its result, and a bell has a title. |
| System permission | reuse | app/src/main/java/org/rainbrook/rainbrook/push/PushPermission.kt | It asks one time and gives the answer. |
| Live rows and station rows | extend | app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt | They get the bell and the start time. |
| Station from a live row | extend | app/src/main/java/org/rainbrook/rainbrook/live/LiveModel.kt | `add` gives the feed title. |
| Date format | extend | app/src/main/java/org/rainbrook/rainbrook/page/PageHeaderText.kt | `PageDates` has the time text and the skeleton format. |
| Undo pill | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | It keeps the one pill model. |
| Settings root | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt | It gets one row. |
| Card rows | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/CardRows.kt | The page uses the cards of the other pages. |
| Bell | new | app/src/main/java/org/rainbrook/rainbrook/ui/LiveBell.kt | Searched app/src/main/java/org/rainbrook/rainbrook/ui and ~/build/musicindex-lib. No icon button has the switch role. |
| Page Notifications | new | app/src/main/java/org/rainbrook/rainbrook/ui/NotificationsScreen.kt | Searched app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt. Each new page has its own file. |

## Acceptance criteria, mechanical

1. `PushCenterTest`: `setBell` with on gives false with no permission, and true after the permission. The title goes to
   `PushView.bells`.
2. A test of `LibraryContent`: a removal, then a bell, then the undo of the bell. The bell goes off, and the undo of the
   removal still puts the item back. The pending downloads stay.
3. A test of `LibraryContent`: a second bell, a removal or an Up Next pill ends the undo of the first bell.
4. A test runs `start-time-cases.json`. A second test proves the `StartTime` of `PageDates.startTime` in `en-GB` and
   `fr`, and across a change to summer time.
5. A UI test finds the bell between play and **Add**, with the role switch, the lib name and the state. A typed
   station and a private feed have no bell. The rows of **My Stations** with no **Add** have no bell.
6. A UI test of the page proves the two texts with no push, the inactive switches, the list with **Remove** and the
   footer.
7. A test of `SettingsRows.groups` proves the position. The test of the saved navigation state has the new page.
8. A second tap during an open permission question sends no second event.
9. A tap on a bell with no push service opens the page and asks for no permission.

## Checks

Run the focused unit tests with the Gradle command below. The main session runs the full gate.

`env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process ./gradlew --offline --project-cache-dir build/gradle-project-cache testDebugUnitTest --tests CLASS`

Do not commit. Keep temporary files of more than 100 MB in `build/`, and delete your temporary files at the end.

## Acceptance criteria, visual

The main session makes the emulator images. A person judges them.

1. The Live tab, the Settings root and the page agree with frames 2 to 4 and 6 to 9, in light and dark.
2. At a font scale of 2.0, no text or control is cut.
3. A real push comes after a bell (ADR 0172, visual checks 1 to 4).
