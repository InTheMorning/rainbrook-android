# Task talkback-001: The TalkBack Audit Of Each Screen

Date: 2026-12-19. This is parity step 7 of `research_notes/client-apps/android-parity-plan.md` in
`~/build/musicindex-research` (row 7, "TalkBack audit of each screen").

The owners are these rules. This task states no new rule.

- musicindex ADR 0148 R-UICHECK-5 item 2 and R-UICHECK-4: the platform audit with ATF and its baseline
  `scripts/a11y-baseline.tsv`.
- musicindex ADR 0026 R-FIELD-1 (a text field has a label), R-LOADING-1 (loading) and R-NOTICE-1 (notices).
- The global `CLAUDE.md` puts accessibility in the durable rules.

Status: done on 2026-12-19. The walk of 2026-12-19 met visual items 1 to 5 and 8 to 12. The walk met item 6 for two
sheets of five, and the scan result of item 7 is open. Refer to §Walk.

## Screens

The audit of 2026-12-19 examined each screen below. "Audit" means that `AccessibilityAuditTest` renders it now.

| Screen | Composable and file | Audit now |
| --- | --- | --- |
| Live root | `LiveRoot` in `ui/LiveRoot.kt` | no |
| Station editor | `StationEditorScreen` in `ui/StationEditorScreen.kt` | no |
| Search root and browse tabs | `SearchRoot` in `ui/SearchRoot.kt`, `ui/BrowseTabs.kt`, `ui/LetterRail.kt` | no |
| Library root | `LibraryRoot` in `ui/LibraryRoot.kt`, `ui/LibrarySelectionBar.kt` | no |
| Release, playlist and podcast page | `FeedPageScreen` in `ui/FeedPageScreen.kt`, `ui/PageHeader.kt` | no |
| Publisher, private release and private feed pages | `ui/PageScreen.kt` | no |
| Personal playlist, new playlist and playlist picker | `ui/PersonalPlaylists.kt` | no |
| Artist name page | `ArtistNameScreen` in `ui/ArtistNameScreen.kt` | no |
| Settings root | `SettingsRoot` in `ui/SettingsScreens.kt` | yes |
| Playback, Playback log, Saved filter, Diagnostics, Wallet | `ui/SettingsScreens.kt`, `wallet/QrScanner.kt` | no |
| About, Licenses, license text | `ui/AboutScreens.kt` | no |
| Boosts, Auto-boost, Boost history, override sheet, boost sheet | `ui/BoostSettingsScreens.kt`, `ui/BoostHistory.kt`, `ui/BoostOverrideSheet.kt`, `ui/BoostSheet.kt`, `ui/BoostRoutes.kt` | Boosts and routes only |
| Mini player, player screen, Up Next | `ui/MiniPlayer.kt`, `ui/PlayerScreen.kt`, `ui/UpNextSheet.kt` | no |
| Undo pill, tray | `ui/UndoPill.kt`, `ui/Tray.kt` | no |

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Semantics test pattern | reuse | app/src/test/java/org/rainbrook/rainbrook/ui/ManualBoostSemanticsTest.kt | A Robolectric Compose rule with `onNode` checks of the semantics. |
| Platform audit | extend | app/src/androidTest/java/org/rainbrook/rainbrook/ui/AccessibilityAuditTest.kt | Add the screens that the audit does not render. |
| Audit baseline | reuse | scripts/a11y-baseline.tsv | The ratchet of R-UICHECK-4. A new result needs a fix or a line with a cause. |
| Live region pattern | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/LiveRoot.kt | The error texts at lines 137 and 218 have `liveRegion`. |
| Custom actions pattern | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/UpNextSheet.kt | The rows give move up, move down and remove as `customActions`. |

## Steps

Each step names the fault of the audit and the change. Use `stringResource` for each new name. Do not change the
look of a screen.

1. Controls with no action or a wrong name:
   - `PersonalPlaylists.kt:179-199`: the drag handle is a focus stop named "Reorder" with no action. Give the handle
     `customActions` for move up and move down. Use the calls of the row menu (lines 206-209).
   - `TrackRows.kt:206`: a `contentDescription` on the second line of a merged row can replace the row text. Use
     `clearAndSetSemantics { text = AnnotatedString(spoken) }` on that `Text`. The merged row then keeps the title.
2. State with no semantics:
   - `SettingsScreens.kt:269-280` (Playback): make each switch row `toggleable` with `Role.Switch`, and clear the
     semantics of the `Switch`. The help text is part of the row.
   - `LibraryRoot.kt:123-125` and `SearchRoot.kt:367-369`: a menu item that is selected gets `selected = true`
     semantics, or a state description.
   - `PageHeader.kt:260-262` and `301-302`: the Follow button gets `toggleableState` or a state description of the
     follow state. It does not use the artist name as a state.
   - `BoostRoutes.kt:137`: the row that opens in place gets `Role.Button`, an `onClickLabel` and a state description
     of open or closed.
   - `LiveRoot.kt:105` and `179-182`: the live dot of a station row gets a text or a content description.
3. Status changes and loading (musicindex ADR 0026 R-LOADING-1 and R-NOTICE-1):
   - Add `liveRegion = LiveRegionMode.Polite` to the status text of `PlayerScreen.kt:111`, the undo pill text of
     `UndoPill.kt:34`, and each error or result text in this list: `SettingsScreens.kt:226, 238, 406, 416, 418`,
     `PersonalPlaylists.kt:41`, `BoostOverrideSheet.kt:60`, `SearchRoot.kt:252, 309, 342`,
     `RecentFeedItems.kt:67, 70`, `PageScreen.kt:204-209`, `FeedPageScreen.kt:102, 111` and `BrowseTabs.kt:141`.
   - Give each progress indicator a content description "Loading" from one string: `BrowseTabs.kt:74`,
     `RecentFeedItems.kt:68, 79`, `AboutScreens.kt:87`, `FeedPageScreen.kt:103, 106`, `PageScreen.kt:202, 204`,
     `ArtistNameScreen.kt:71`, `SettingsScreens.kt:366, 402` and `TrackRows.kt:147`.
   - `PageScreen.kt:77`: while the add runs, the button has a state description "Loading".
4. Headings and rows:
   - Mark these group titles with `heading()`: `LiveRoot.kt:63`, `SearchRoot.kt:228, 304, 315, 328`,
     `PersonalPlaylists.kt:76`, `BoostOverrideSheet.kt:42`, `SettingsScreens.kt:281`, `BoostRoutes.kt:118, 123`.
   - `UpNextSheet.kt:186-200`: merge the texts of a queue row into one focus stop.
   - Name each **More** button with the row title: `TrackRows.kt:108`, `FeedPageScreen.kt:170`,
     `PersonalPlaylists.kt:202` and `LiveRoot.kt:85`. Use one string "More, %1$s". Name the **Add** button of
     `LiveRoot.kt:212` with the row title in the same way.
5. Field labels (musicindex ADR 0026 R-FIELD-1): the saved filter field (`SettingsScreens.kt:203-209`) and the search
   field (`SearchRoot.kt:198-211`) get a content description equal to the placeholder text, so TalkBack reads a name
   when the field has text.
6. Add the screens of the table that a test can make with fake state to `AccessibilityAuditTest`: Playback, Up Next,
   the player screen, the mini player, the Live root, the Library root and a personal playlist. The main session
   runs `scripts/a11y-audit.sh` at the end, on the emulator.

## Acceptance criteria

### Mechanical

1. A Robolectric semantics test of the personal playlist row: the drag handle has the move actions, or has no
   semantics node of its own.
2. A Robolectric semantics test of `PlaylistTrackRow` or `ReleaseTrackRow` with a second line: the merged row node
   has the title in its text and no content description that hides it.
3. A Robolectric semantics test of the Playback screen: each switch row is one node with `ToggleableState` and the
   label. A click on the row changes the setting.
4. A Robolectric semantics test of the Follow button: its state is the follow state, not the artist name.
5. A Robolectric semantics test of `BoostRoutes`: the row has `Role.Button` and a state description that changes
   after a click.
6. A Robolectric semantics test of the player screen: the status text has a live region.
7. A Robolectric semantics test of the Up Next sheet: a queue row is one node with the title and the artist.
8. A Robolectric semantics test of a track row: the **More** button has the title in its content description.
9. A Robolectric semantics test of Search: the search field has a content description, and the group titles are
   headings.
10. `AccessibilityAuditTest` renders the screens of step 6. It compiles in the gate (`assembleDebugAndroidTest`).
11. `scripts/check.sh` passes.

### Visual

These items need TalkBack on the emulator. The walk at the end of the two tasks does them.

1. The letter rail of **Artists**: a swipe up or down in the adjustable mode jumps to a letter, and TalkBack reads
   the new place of the list.
2. The seek bar of the player: the spoken value, the step of a swipe, and "behind live" for a station window.
3. The undo pill: TalkBack reads the text one time, and **Undo** is reachable before the pill goes away.
4. The focus order: the back button of a page is the first stop, and the mini player comes after the content.
5. The tray of Search: each segment out of view is reachable, and TalkBack reads "tab N of M".
6. Each modal sheet (Up Next, playlist picker, override sheet, description sheet, boost sheet): focus moves into
   the sheet, and the content behind it is not reachable.
7. The QR scanner: TalkBack reads the help text and the result of a scan.
8. A row that plays: TalkBack reads "Now playing" with the title.
9. A row of Up Next with the swipe removal: the text "Remove" is not a separate stop.
10. The crate texts for TalkBack (`libraryItemWord`, `spoken`, `accessibilityName`, `spokenValue`): the words and
    the language.
11. The audit of step 6 on the emulator gives no result that is not in `scripts/a11y-baseline.tsv`.
12. The Live root: the live dot reads "Live now", **More** and **Add** read the row title, and **Stations** is a
    heading. The audit does not render this screen (choice 3).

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
- Do not change the look, the layout or a shown text of a screen. Change only the semantics.
- Do not change files in `~/build/musicindex-lib`.
- Put files of more than 100 MB in `build/`, not in `/tmp`. Delete your temporary files. Run `./gradlew --stop`
  after each build. Run one build at a time. Do not start an emulator.
- Stop and report when a step needs a design choice that this file does not give.

## Choices

1. Task writer choice: the audit items of low effect stay out of this task. These are a plain `clickable` with no
   role in a merged row, and a selection count with no live region.
2. Implementer choice: the row of `BoostRoutes` that opens in place has the click labels "Show address" and "Hide
   address". This file gave no words for them. The operator can change them.
3. Implementer choice: `AccessibilityAuditTest` does not render the Live root and the Up Next sheet. The Live root
   needs `StationsModel` and `LiveModel`, which have no fake state. The sheet is a modal window. The audit renders
   the queue rows (`QueueItemRow`) and one personal playlist row with its handle in their place. Visual item 12
   covers the Live root.
4. Main session choice: the states "Open" and "Closed" are one pair of strings, `state_open` and `state_closed`.
   The boost history of task wallet-010 and the payment rows use them.

## Result

- `TalkBackSemanticsTest` has 10 tests for mechanical criteria 1 to 9. The tests share the harness
  `SemanticsHarness.kt` with `ManualBoostSemanticsTest`.
- `AccessibilityAuditTest` renders Playback, the player screen, the mini player, the Up Next rows, a personal
  playlist row and the Library root. Criterion 10 is met by the gate. The run on the emulator is visual item 11.
- `ui/AccessibilitySemantics.kt` holds `politeLiveRegion()` and `loadingLabel()`, which steps 3 and 4 use.

## Walk

The main session did the walk on 2026-12-19 on the emulator with TalkBack 17. The device has 160 dpi and a screen of
320 x 640 dp. The shots are in `~/build/musicindex-research/check-apks/rainbrook-android-walk-2026-12-19-shots/`.

- Visual 1: met. The rail reads "L. Letter. Slider". A long swipe up or down moves one letter, TalkBack reads the
  letter, and the list goes to it. Shots 60 and 61.
- Visual 2: met. The seek bar reads "38 seconds behind live. Slider. Position". A swipe moves the position by about
  6 seconds, which is 5 % of the window, because the slider has no steps. Shot 75.
- Visual 3: met. TalkBack reads the text of the pill one time. **Undo** reads "Undo. Button" and restores the show.
  Shot 80.
- Visual 4: met. On an artist page, the back button is the first stop, and the mini player comes after the content.
  Shot 59.
- Visual 5: met after fix 1. TalkBack reads "Tab. N of 4". The four segments fit on 320 dp, so the walk did not try
  a segment out of view.
- Visual 6: met for Up Next and the description sheet. Shots 79 and 84. Open: the playlist picker, the override
  sheet and the boost sheet.
- Visual 7: TalkBack reads the help text "Scan the connection QR code of your wallet.". Shot 83. Open: the result
  of a scan, because the camera of the emulator has no QR code.
- Visual 8: met. A row that plays reads "Now playing", the title and the duration. Shot 78. The selected station row
  read "Selected". Fix 5 corrects that.
- Visual 9: met. Each row of Up Next is one stop, with no "Remove" stop.
- Visual 10: met. The durations, "behind live", "In Library" and the boost texts read in English. A second period
  followed the description of the link icon ("release.."), and **Follow** read "Double-tap to toggle" with no state
  word. Fixes 6 and 7 correct these points.
- Visual 11: met. `RAINBROOK_A11Y_NO_BUILD=1 scripts/a11y-audit.sh` gives 50 screen states and 2 results, and each
  result is in the baseline. The audit ran at 420 dpi on 1080 x 2160 px with `wm density` and `wm size`. At 160 dpi,
  ATF reads small text from few pixels, so it gives three more contrast results: the duration "3:05" of Up Next and
  the text node "100" of the Boost amount field on two screens. The check method causes these results, so the
  baseline does not change.
- Visual 12: met after fix 3. "Live now" is a heading, and the live dot reads it. **More** and **Add** read the row
  title. "Stations" is a heading. Shots 64 and 66.

Fixes from the walk:

1. `Tray.kt`: each segment read its label two times, because the merged segment has a description and a child
   `Text`. The `Text` now has `clearAndSetSemantics` with the tag `tray-label:LABEL` and the text layout.
   Test: `TalkBackSemanticsTest.traySegmentReadsItsSpokenLabelOneTime`.
2. `MiniPlayer.kt`: **Boost** read "Boost. Boost.". The `Text` of the button has no semantics now. Test: an
   assertion in `ManualBoostSemanticsTest`.
3. `LiveRoot.kt`: **Add** read "Add, title. Add. Button". The `Text` has no semantics while the row is not added.
   Test: `PodcastsFirstViewUiTest.aLiveAddButtonReadsItsNameOneTime`.
4. `UpNextSheet.kt`: the duration of a queue row uses `onSurfaceVariant`, as the durations of `TrackRows` and
   `LibraryTiles` do.

The orchestrator sent these three points as defects on 2026-12-19. No walk examines fixes 5 to 7:

5. `LiveRoot.kt`: the selected station row has the state "Now playing" while the player source is a station.
   `AppFrame` gives `sourceLoaded && stationSource`. Test: `PodcastsFirstViewUiTest.thePlayingStationReadsNowPlaying`.
6. `LinkMarker.kt`: the description of the link marker has no period at its end, because TalkBack adds one. Test:
   `TalkBackSemanticsTest.linkMarkerDescriptionHasNoPeriodAtItsEnd`.
7. `PageHeader.kt`: the label of **Follow** is always "Follow", and the state is "Followed" or "Not followed". The
   string "Following" is deleted. Test: `TalkBackSemanticsTest.followButtonStateIsTheFollowState`.

`SearchPodcastUiTest` and `PodcastsFirstViewUiTest` find a segment by its description now, because the segment
text has no semantics.

Second walk, 2026-12-20, at `76abb49` with TalkBack on the emulator at 360 x 780 dp. The shots are in
`build/emulator/shots/`.

- Visual 6: met for the playlist picker, the override sheet and the boost sheet. On each sheet, focus goes to the
  drag handle of the sheet first. After the last item of the sheet, focus goes back to the drag handle. The content
  behind the sheet is not reachable. The override sheet reads "Selected. Use the default. Radio button. 1 of 3".
  Shots `w36-tb-boostsheet`, `w38-tb-override` and `w43-tb-picker`.
- Visual 7: open. The camera of the emulator has no QR code, so the walk cannot get a scan result.
- Open for the operator: the words "Show address" and "Hide address" (choice 2).
