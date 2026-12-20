# Settings Task 001: A Library Row In Settings

Operator finding of 2026-12-20: a listener does not find **Download what you add** in the **Playback** row of
Settings. Rainbrook revises ADR 0048 items 12 and 22 on 2026-12-20: the Settings root gets the row **Library** before
**Playback**, with the value "On" or "Off". The row opens the **Library** screen with **Download what you add**. The
Playback screen no longer has that switch. The Rainbrook task is
`~/build/xcode/rainbrook/docs/tasks/settings-task-001-library-row.md`. This app does the same change.
This app restates the rule in ADR 0013 R-NAV-7 item 3. The main session changes that ADR.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Settings root rows | extend | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | `SettingsRows.rows` gets `Page.LibrarySettings` first. |
| Settings pages | extend | app/src/main/java/org/rainbrook/rainbrook/navigation/NavState.kt | `Page` gets `LibrarySettings`, with its saved key, as `Page.Playback` has. |
| Download what you add setting | reuse | app/src/main/java/org/rainbrook/rainbrook/player/QueueSettingsStore.kt | The stored value does not change. |
| Settings screens | extend | app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt | The root row and the new screen use the layout of the Playback row and screen. |
| Page routing | extend | app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt | Push and show the new page as `Page.Playback` does. |

## Steps

1. `navigation/NavState.kt`: add `data object LibrarySettings : Page` (use the same form as `Page.Playback`). Give it
   the saved key `librarySettings` in the encode and decode functions. Put it first in `SettingsRows.rows`.
2. `ui/SettingsScreens.kt`:
   - `SettingsRoot` gets the parameters `downloadWhatYouAdd: Boolean` and `onLibrary: () -> Unit`. The row
     `Page.LibrarySettings` shows the title "Library" and the value "On" or "Off" in the same form as the Playback
     row value, and a tap calls `onLibrary`.
   - Add `LibrarySettingsScreen(onBack: () -> Unit)` with a top app bar "Library" and one switch row
     **Download what you add**, with the help line "Downloads each release and track that you add to the Library."
     Move the switch row, its state and its store call from `PlaybackSettingsScreen`. Use the row form of the
     **Chime while connecting** row (label, help text, switch with no own semantics).
   - Remove the switch from `PlaybackSettingsScreen`.
3. `ui/AppFrame.kt`: give `downloadWhatYouAdd` from `QueueSettingsStore` to `SettingsRoot`. Read it again when the
   Settings root shows again, so that the value is correct after a change on the Library screen. Push
   `Page.LibrarySettings` from `onLibrary`, and show `LibrarySettingsScreen(onBack)` for it.
4. `app/src/main/res/values/strings.xml`: add `library_settings` "Library", `setting_on` "On", `setting_off` "Off"
   (reuse a string with the same text if one exists), and `download_what_you_add_help`.
5. Tests:
   - Update each test that asserts `SettingsRows.rows` or the root rows: the first row is `Page.LibrarySettings`.
   - Add a test that the saved key of `Page.LibrarySettings` encodes and decodes.
   - Add a Robolectric test that the Settings root shows "Library" with "Off" for `downloadWhatYouAdd = false` and
     "On" for `true`, before "Playback".
   - Add a Robolectric test that `LibrarySettingsScreen` has the switch **Download what you add**, and that
     `PlaybackSettingsScreen` does not have it.

## Acceptance criteria

Mechanical:

1. The tests of step 5 pass.
2. `scripts/check.sh` passes. Do not run it. The main session runs it.

Visual (a person checks):

1. The Settings root shows **Library** above **Playback**, with "Off" at its end.
2. The Library screen shows the switch. The Playback screen does not show it.

## Rules

- Write comments in Simplified Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`).
- Do not commit. Do not run an emulator. Do not change files out of this task. Put temporary files in `build/`.
- Do not change `ui/PageHeader.kt`, `ui/LibraryStateIcon.kt` or `ReleaseStateControlTest.kt`. Another task changes
  them.
- If a step needs a decision that this file does not give, stop and report it.
