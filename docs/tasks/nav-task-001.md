# Task nav-001: The Navigation Frame, The Mini Player, The Player Screen And Settings

Date: 2026-12-08. Source: ADR 0003 (accepted in `518e907`) and the orchestrator message of 2026-12-08. These
records own the rules: ADR 0003 R-NAV-1 to R-NAV-12 of this app and Rainbrook ADR 0040 §The tabs and §The player
screen. musicindex ADR 0087 R-WORD-13 owns the words. Example app: `~/build/xcode/rainbrook/Rainbrook/RootView.swift`.

## Goal

The app gets the frame of ADR 0003. It has four top-level destinations in a navigation bar or a navigation rail,
and one back stack for each destination. It also has the mini player, the player screen as a full-screen layer, and
Settings with **Diagnostics**. The station screen of today divides into the **Stations** section of the **Live** root and the player
screen. The debug line of `ValueProbe` moves to **Diagnostics**. **Library**, **Playlists** and **Search** show their
root with the title and no rows (ADR 0003 R-NAV-1 item 3).

## Rules For The Delegate

- Write prose and comments in Simplified Technical English: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not make an architecture decision. If the design of this file does not work, stop and report.
- Do not override `onBackPressed` and do not read `KEYCODE_BACK` (ADR 0003 R-NAV-8).
- Do not add a dependency. The main session added Navigation 3 1.2.2 and the navigation suite of the Compose BOM.
- Each shown word comes from `strings.xml`. Do not add a shown word that the list of §Strings does not name.
- Run `scripts/check.sh` at the end. It must pass. Give its last lines in the report.

## Sources On Disk

- Navigation 3 1.2.2 sources: `/tmp/claude-1000/s/495834220663/scratchpad/nav3-src/navigation3-ui-android` and
  `.../navigation3-runtime-android`. `NavDisplay(entries = ..., onBack = ...)` is in `ui/NavDisplay.kt` line 519.
  `rememberDecoratedNavEntries` is in `runtime/DecoratedNavEntries.kt`.
- The navigation suite 1.5.0 sources: `/tmp/claude-1000/s/495834220663/scratchpad/nav3-src/navsuite`.
- The recipe of multiple back stacks (Apache-2.0, read it, do not copy its files):
  `/tmp/claude-1000/s/495834220663/scratchpad/nav3-recipe/`. It gives each top-level stack its own saveable state
  decorator, and it shows the entries of the start stack and of the selected stack ("exit through home").
- The icons (Material Symbols Outlined, Apache-2.0): `/tmp/claude-1000/s/495834220663/scratchpad/icons/`. Each SVG has `viewBox="0 -960 960 960"`. A vector drawable
  uses `android:viewportWidth="960"`, `android:viewportHeight="960"` and a `<group android:translateY="960">`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Media3 controller and playback state | reuse | app/src/main/java/org/rainbrook/rainbrook/MainActivity.kt | The controller code stays in the activity. The screens get the state and the callbacks. |
| Playback state | reuse | app/src/main/java/org/rainbrook/rainbrook/PlaybackState.kt | No change. |
| Station list | reuse | app/src/main/java/org/rainbrook/rainbrook/Station.kt | The **Stations** section shows `Station.all`. |
| Track artwork view | extend | app/src/main/java/org/rainbrook/rainbrook/MainActivity.kt | `TrackArtwork` moves to the player file and gets a size parameter for the mini player. |
| Player service | extend | app/src/main/java/org/rainbrook/rainbrook/PlaybackService.kt | It sets the session activity (ADR 0003 R-NAV-9). |
| Binding probe line | reuse | app/src/main/java/org/rainbrook/rainbrook/ValueProbe.kt | **Diagnostics** shows `ValueProbe.line()`. |
| Navigation state | new | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | Searched this repository, `~/build/musicindex-lib` and `~/build/xcode/rainbrook/Rainbrook`: no navigation state exists in Kotlin, and ADR 0003 R-NAV-11 item 1 keeps it out of the crates. |
| Navigation frame | new | app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt | Searched this repository and `~/build/musicindex-lib`: the app has one screen and no frame. |

## Design

### The navigation state (`navigation/NavState.kt`)

A plain Kotlin model with no Android type and no Compose type (ADR 0003 R-NAV-11 item 2):

- `enum class Destination { Live, Library, Playlists, Search }` in this sequence. `Destination.start` is `Live`.
- `sealed interface Page`: the pages that a destination stack can hold. This task has no page above a root, so the
  type has the root of each destination only: `data class Root(val destination: Destination) : Page`. The search
  task adds pages.
- `sealed interface SettingsPage { SettingsRoot, Diagnostics }`.
- `data class NavState(selected, stacks: Map<Destination, List<Page>>, settings: List<SettingsPage>,
  playerOpen: Boolean)`. Each stack starts with its root and is never empty. An empty `settings` list means that
  Settings is closed.
- Pure functions on `NavState` that give a new state. They do not change the old state:
  - `select(destination)`: R-NAV-3 items 2 and 3. It gives the new state and the effect `ScrollToTop(destination)`
    when the destination was selected and its stack is only its root.
  - `push(page)`: adds a page to the stack of the selected destination.
  - `openPlayer()`, `closePlayer()`, `openSettings()`, `pushSettings(page)`.
  - `back()`: R-NAV-8 steps 4 to 8, in this sequence. Steps 1 to 3 belong to the Compose layer: a dialog, a menu
    and a bottom sheet close with their own back handler, and the system closes the keyboard. The result has the new
    state, `handled` (`false` only on the root of **Live** with the player and Settings closed), and the list of the
    pages that left a stack.
  - `visibleEntries()`: the stack of **Live**, then the stack of the selected destination when it is not **Live**
    (the recipe "exit through home").
- `NavState.encode(): List<String>` and `NavState.decode(List<String>): NavState` for the saved state. The decode of
  a list that it cannot read gives the start state.
- The model has no reference to the player. Thus no back step can change the playback (ADR 0003 criterion 5).

### The Compose frame (`ui/`)

- `AppFrame.kt`: `NavigationSuiteScaffold` with the four destinations, each with an icon and a label that always
  shows (`alwaysShowLabel = true`). The content is a `Column`: the destination content with `weight(1f)`, then the
  mini player while a source is loaded. Thus the mini player is above the bar, and in the rail layout it is at the
  bottom of the content area (R-NAV-5 items 1 and 4).
- The destination content is `NavDisplay(entries = ..., onBack = ...)`. Each destination stack has its own
  `rememberSaveableStateHolderNavEntryDecorator`, as the recipe does. The entries are those of `visibleEntries()`.
- An outer layer shows the frame, then the Settings pages, then the player screen when it is open. Use a second
  `NavDisplay` over the keys `Frame`, each `SettingsPage`, and `Player`. The player entry enters with a slide from
  the bottom and leaves with a slide to the bottom.
- Each `onBack` calls `NavState.back()` and stores the result. The model decides the step, so the result is the same
  when the inner or the outer display gets the back event.
- When `back()` gives `handled = false`, the app does not consume the event. On the **Live** root with no layer
  open, no `NavDisplay` has more than one entry, so the system gets the event and moves the app to the background.
  Confirm this in the walk of the main session. Do not call `finish()`.
- The state lives in `rememberSaveable` with a `Saver` that uses `encode` and `decode` (R-NAV-3 item 4).
- `LiveRoot.kt`: a top app bar with the title **Live** and the Settings action. Then the section heading
  **Stations** and one row for each station: the name, and a check mark on the selected station. A tap selects and
  plays the station (R-NAV-10 item 1). The row has the selected state for TalkBack.
- `EmptyRoot.kt`: the root of **Library**, **Playlists** and **Search**: a top app bar with the title and the
  Settings action, and no rows.
- A tap on the selected item with `ScrollToTop` scrolls the root list to the top (R-NAV-3 item 3). Only the **Live**
  root has a list in this task.
- `MiniPlayer.kt`: the artwork of 48 dp, the title and the artist, and the main control as an icon button with the
  label **Play** or **Stop**. The title is the track title, else the station name. A tap on the artwork or the text
  opens the player screen. The clickable area has the TalkBack action label **Open player** (R-NAV-5 item 3).
- `PlayerScreen.kt`: the content of the player of today without the station row and without the debug line. Its top
  bar has the close button at the start (the arrow down icon, label **Close player**) and the station name as the
  title (Rainbrook ADR 0040 item 40). A drag down of the screen by more than a quarter of its height closes it
  (R-NAV-6 item 4).
- `SettingsScreens.kt`: the Settings root with the Up button and the title **Settings**, and one row
  **Diagnostics** with a chevron. The **Diagnostics** screen has the Up button, the title **Diagnostics** and the
  debug line of `ValueProbe` (ADR 0003 R-NAV-7 item 4). Settings has no **Done**. The Up button calls the same
  function as back.
- The mini player does not show on the player screen and on Settings (R-NAV-5 item 5).
- Keep `RainbrookTheme`. Move it to `ui/Theme.kt`.

### The activity and the service

- `MainActivity.kt` keeps the controller code. `setContent` shows `AppFrame` with the playback state, the track, the
  station and the callbacks.
- `PlaybackService.kt`: `setSessionActivity` with a `PendingIntent` to `MainActivity` and the extra
  `org.rainbrook.rainbrook.OPEN_PLAYER`. Use `FLAG_IMMUTABLE` and `FLAG_UPDATE_CURRENT`.
- `MainActivity` reads the extra in `onCreate` and in `onNewIntent` (`launchMode="singleTop"` stays), and calls
  `openPlayer()` (R-NAV-9 item 1).

## Strings

Add these to `app/src/main/res/values/strings.xml`. Keep the strings of today.

| Name | Text |
| --- | --- |
| `destination_live` | Live |
| `destination_library` | Library |
| `destination_playlists` | Playlists |
| `destination_search` | Search |
| `stations` | Stations |
| `settings` | Settings |
| `diagnostics` | Diagnostics |
| `open_player` | Open player |
| `close_player` | Close player |
| `back` | Back |

`back` is the TalkBack label of the Up button.

## Icons

Make one vector drawable for each icon from the SVG of the same name. Use the `fill1` SVG for the selected
destination and the `default` SVG for the other destinations.

| Use | SVG |
| --- | --- |
| **Live** | `sensors` |
| **Library** | `library_music` |
| **Playlists** | `queue_music` |
| **Search** | `search` |
| Settings action | `settings_default` |
| Close player | `keyboard_arrow_down_default` |
| Play, Stop | `play_arrow_fill1`, `stop_fill1` |
| The Diagnostics row | `chevron_right_default` |
| Up button | `arrow_back_default` |

The Up button uses `arrow_back_default` with `android:autoMirrored="true"`. The class path has no
`material-icons-core`, so the app uses no `Icons` object.

## Acceptance Criteria

### Mechanical

`NavStateTest` in `app/src/test/java/org/rainbrook/rainbrook/navigation/` proves each item:

1. The start state has the four destinations in the sequence of R-NAV-1 item 1, and **Live** is selected.
2. A change of destination and a change back give the same stacks as before (R-NAV-3 item 2). The test pushes a test
   page through a test-only `Page` value or through the root of a different destination. If `Page` cannot hold a
   test page, the test uses the stack map of the state.
3. `select` of the selected destination with pages above the root gives the root and the closed pages. A second
   `select` gives `ScrollToTop` (R-NAV-3 item 3).
4. `back()` gives the steps of R-NAV-8 in sequence: the player closes first, then the last Settings page, then
   Settings, then a page of the selected stack. On the root of **Search**, `back()` selects **Live** and keeps the
   stack of **Search**. On the root of **Live**, `back()` gives `handled = false` and the same state.
5. `back()` gives each page that left a stack (R-NAV-11 item 4).
6. `decode(encode(state))` gives the same state for a state with Settings at **Diagnostics**, the player open and
   **Search** selected. `decode` of an empty list and of a list with an unknown value gives the start state.
7. The Settings model gives the row **Diagnostics** (R-NAV-7 item 4): `SettingsPage.SettingsRoot` has the one row
   `Diagnostics`.
8. `scripts/check.sh` passes.

The last review of the main session examines these items:

- `app/src/main` has no `onBackPressed` and no `KEYCODE_BACK`.
- `NavState.kt` imports no `android.` and no `androidx.` package.

### Visual

The main session does an emulator walk. Then a person examines ADR 0003 §Acceptance Criteria, Visual. Report each
item as open until a person completes it.

## Operator Choices

- Orchestrator choice, relayed on 2026-12-08: the operator checks the app only when it is ready for a human test.
  The main session walks the emulator before it reports.
- Main session choice: ADR 0003 criterion 5 ("a fake player finds no call") is met by the type. `NavState` has no
  reference to a player, and the last review examines that. A fake player test would prove nothing more.
- Main session choice: the Up button label is "Back", a new shown word. It goes to the glossary request of the
  orchestrator.
- Main session choice: the version line of musicindex ADR 0083 R-VERSION-4 is not in this task (ADR 0003 §Open
  Points item 2).
- Not confirmed: the Material 3 guideline pages of the navigation bar and the navigation rail did not render on
  2026-12-08. The rule "the label always shows" and the rule "a tap on the selected item scrolls to the top" come
  from ADR 0003 and the iPhone app, not from a page of today.

## Delegate Report, 2026-12-08

This section comes from the delegate (gpt-6.1-sol, medium). The main session did not repeat each item. The section
"Main Session Checks" below gives what the main session verified.

- Reused: `PlaybackState`, `Station.all` and `ValueProbe`.
- Extended: the activity controller, `TrackArtwork` and `PlaybackService`.
- New: `NavState`, the Compose navigation frame and the screen components in `ui/`.
- Each destination has its own saved stack and entry decorator.
- The frame creates new entries when the screen inputs change. This keeps navigation and playback data current.
- Each of the 14 Material Symbols drawables has the Apache-2.0 notice in an XML comment. The delegate also put the
  notice into the two launcher icon files. Those files are the Rainbrook mark, so the main session removed it.
- `scripts/check.sh` passed. The 68 unit tests include six navigation tests. The build and Android lint passed.
- The source check found no `onBackPressed` or `KEYCODE_BACK` in `app/src/main`.
- `NavState.kt` imports no Android or Compose package and has no player reference.

The automated emulator walk used a 320 × 640 window and a 1280 × 800 window. It checked these behaviors:

- Search opens. Back returns to Live.
- Settings opens Diagnostics. The probe line shows only in Diagnostics.
- A station tap loads a source. The mini player shows above the navigation bar.
- The mini player opens the player screen. The close button returns to the frame.
- A short drag down keeps the player screen open. A drag of more than one quarter of its height closes it.
- The `OPEN_PLAYER` intent opens the player screen when the app is open.
- Back from the Live root returns to the launcher.
- A tap on the media notification opens the player screen.
- The wide window shows a navigation rail. Settings and the selected destination survive the window change.
- Settings and the player screen show no mini player.

In the walk of the delegate, the emulator had no internet access. The walk of the main session had network access.

## Main Session Checks, 2026-12-08

The main session made two corrections to the delegate code:

- `MainActivity` reads the `OPEN_PLAYER` extra only when `savedInstanceState` is null. After the end of the process,
  the system sends the old intent again, and the player must not open again.
- The station row of Live uses a `RadioButton`, because the row has the radio role. The delegate used a `Checkbox`.

`scripts/check.sh` passed after the corrections. `NavStateTest` ran six tests with no failure. The review found no
`onBackPressed` or `KEYCODE_BACK` in `app/src/main`. `NavState.kt` has no Android import.

The emulator walk of the main session used a 1080 × 2340 window at density 440 with network access. Each of these
checks passed:

- The bar shows the four labels Live, Library, Playlists and Search. Live shows the Stations section.
- No mini player shows before a source loads.
- A tap on HeyCitizen starts the playback. The mini player shows the track above the bar.
- The mini player opens the player screen. Back, the close button and a drag down each close it. The playback
  continues.
- Search opens. Back selects Live.
- Settings opens Diagnostics, and Diagnostics shows `95000 50000 | 812250 42750`. Back goes to Settings, then to
  Live.
- Back on the Live root shows the launcher. The playback continues.
- A tap on the media control of the notification shade opens the player screen.
- A rotation keeps Search selected.
- A 2560 × 1600 window at density 320 shows the rail with the four labels and the mini player.
- With "Don't keep activities" on, Diagnostics, Settings and Search come back when the app opens again.
- With no playback, `am kill` ends the process. Search is selected when the app opens again.

All visual criteria of ADR 0003 remain open for a person:

| Criterion | Item | Status |
| --- | --- | --- |
| 1 | Navigation bar labels and icons | Open |
| 2 | Landscape tablet rail | Open |
| 3 | Station playback and mini player | Open |
| 4 | Player dismissal and continued playback | Open |
| 5 | Predictive back preview | Open |
| 6 | Back behavior and background playback | Open |
| 7 | Media notification entry | Open |
| 8 | Last list row above the mini player | Open |
| 9 | TalkBack labels and actions | Open |

Use these three tasks for the person who examines the app:

1. Select a station. Open the player screen. Close it with the close button. Repeat with back and a drag down. Make sure that playback continues.
2. Open Search. Use back. Make sure that Live shows. Use back again. Make sure that playback continues.
3. Open Settings. Open Diagnostics. Go back to Live. Open the media notification. Make sure that the player screen shows.
