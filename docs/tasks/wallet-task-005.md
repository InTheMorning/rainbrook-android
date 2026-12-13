# Task wallet-005: The Auto-boost Overrides

Date: 2026-12-13. Owner: Rainbrook ADR 0047 §Overrides items 1 to 11, and Rainbrook ADR 0048 items 29 and 32.4.
These items also bind this app. The files are in `~/build/xcode/rainbrook/docs/adr/`. Musicindex ADR 0142
R-PAGEHEADER-3 owns the items of the page menu.

The slice list is in [the step 6 plan](../plans/parity-step-6-payments-plan.md). This is parity step 6 slice 4,
part 2. [Task wallet-004](wallet-task-004.md) is part 1.

Musicindex ADR 0117 R-CORE-1 puts each rule in musicindex-lib. This task writes no Kotlin copy of a rule.

Status: the task can start. Lib part L9 is in lib `a4d7597`. The orchestrator accepted lib `c0f36ff` on 2026-12-13.
The targets are a release and a station (orchestrator choice, 2026-12-13).

## Goal

1. A public release page has the item **Auto-boost** in ⋯. The item shows the override of that release: "Auto-boost:
   N sats", "Auto-boost: Off", or "Auto-boost" when the release has no override (ADR 0048 item 32.4).
2. The item opens the override sheet. The sheet has three choices: **Use the default**, **A different amount** and
   **Never auto-boost**. It has **Save** and **Cancel** (ADR 0047 §Overrides).
3. The Auto-boost screen has the group **Overrides** when the list is not empty. A tap on a row opens the sheet for
   that target (ADR 0048 item 29).
4. The app keeps the override list in the stored form of lib L9. Each read, each write, each change and each amount
   comes from lib.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Override rules | reuse | /home/citizen/build/musicindex-lib/ffi/src/boost.rs | At lib `c0f36ff`: `boostReadOverrides`, `boostWriteOverrides`, `boostSetOverride`, `boostValidOverrides`, `boostOverrideAmount`, `boostOnDemandTarget`, `boostAmountRange` and `boostEditAmount`, with the records `BoostOverride`, `BoostStoredOverrides`, `BoostOverrideTarget` and `BoostOverrideChoice`. |
| Preference store | extend | app/src/main/java/org/rainbrook/rainbrook/boost/BoostSettingsStore.kt | The pattern: the SharedPreferences file `rainbrook` and the key prefix `rainbrook.autoBoost.`. The override store uses the same file. Do not add DataStore. |
| Boost settings model | extend | app/src/main/java/org/rainbrook/rainbrook/boost/BoostSettingsModel.kt | It holds the Auto-boost screen state. Add the override list and the sheet state to this model. Then the screen and the page menu read one state. |
| Auto-boost screen | extend | app/src/main/java/org/rainbrook/rainbrook/ui/BoostSettingsScreens.kt | Add the group **Overrides** after the group **Where it applies**. Use the row and the group header of this file. |
| Page menu | extend | app/src/main/java/org/rainbrook/rainbrook/page/PageHeaderText.kt | `PageMenu.supported` removes `AUTO_BOOST` now. Add it. |
| Page menu items | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | `PageMenuItems` hides an item that has no handler, as for `DOWNLOAD`. Add an `onAutoBoost` handler and the label. |
| Bottom sheet | extend | app/src/main/java/org/rainbrook/rainbrook/ui/PersonalPlaylists.kt | The `ModalBottomSheet` pattern. The override sheet uses the same pattern. |
| Lib case reader | extend | app/src/test/java/org/rainbrook/rainbrook/boost/BoostSettingsModelTest.kt | It reads `settings-cases.json` through a system property. The new tests read `override-cases.json` in the same way. |

## Files to read

- `~/build/xcode/rainbrook/docs/adr/0047-boosts.md` §Overrides items 1 to 11.
- `~/build/xcode/rainbrook/docs/adr/0048-the-tabs-settings-pages-player-and-boost-sheet.md` items 29 and 32.4.
- As the example only: `~/build/xcode/rainbrook/Rainbrook/BoostOverrideSheet.swift`,
  `AutoBoostSettingsView.swift` (the section "Overrides"), `BrowserPages.swift` (the target and the title of the
  menu item) and `Core/BoostOverride.swift`. The Swift JSON form is not the stored form here. Use the lib L9
  functions.
- `~/build/musicindex-lib/ffi/src/boost.rs` and `~/build/musicindex-lib/api/cases/boost/override-cases.json` at lib
  `c0f36ff`.
- [Task wallet-004](wallet-task-004.md): the stores, the model and the screens of part 1.
- `~/.agents/skills/asd-ste100/SKILL.md`. Write each comment and the result text in that language.

## Files to change

- `scripts/build-musicindex-ffi.sh`: `lib_revision` becomes `c0f36fff42dc519e0c2d27c86d78ab7274c0ea32`. Add
  `api/cases/boost/override-cases.json` to `case_files`, and name it in the comment at line 10. Then run the script.
  It writes `vendor/musicindex-ffi/`, which Git excludes.
- `app/build.gradle.kts`: add `"override"` to the case list `listOf("settings", "limit")`.
- New: `app/src/main/java/org/rainbrook/rainbrook/boost/BoostOverrideStore.kt`.
- `boost/BoostSettingsModel.kt`, `ui/BoostSettingsScreens.kt`, `page/PageHeaderText.kt`, `ui/PageHeader.kt`,
  `ui/FeedPageScreen.kt`, `ui/AppFrame.kt` and `res/values/strings.xml`.
- New: `ui/BoostOverrideSheet.kt`, if the sheet does not fit in `ui/BoostSettingsScreens.kt`.
- Tests in `app/src/test/java/org/rainbrook/rainbrook/boost/`, and `page/PageHeaderTextTest.kt`.
- `AGENTS.md`: the lib revision, the case files and the present state of the Auto-boost screen.
- This file: write only the §Result section.

## Do not touch

- musicindex-lib. Each document except this file and `AGENTS.md`.
- The player, the relay clients and `PlaybackService`. Part 3 changes them.
- The private release page (`PrivateReleaseScreen` in `ui/PageScreen.kt`). It gets no item **Auto-boost** (open
  point 2).

## What to build

1. **The override store.** `BoostOverrideStore` keeps the bytes of the L9 form in the SharedPreferences file
   `rainbrook` under the key `rainbrook.autoBoost.overrides`. The bytes are UTF-8 text, so the store keeps them as a
   string.
   - `read()` gives `boostReadOverrides(bytes).overrides`. With no stored value, it gives `boostReadOverrides` of an
     empty byte array. When `rewrite` is true, the store writes the list again through `boostWriteOverrides`
     (ADR 0047 §Overrides item 10).
   - `write(list)` calls `boostWriteOverrides(list)`. A `null` result is a save failure: the store keeps the earlier
     value and gives `false`.
2. **The model.** `BoostSettingsModel` gets the override store as a third constructor parameter.
   - The state has the override list and the sheet state: the target, the name, the selected choice, the amount
     text, the amount error and the save error.
   - `openOverride(target, name)` starts the sheet with the stored choice of that target. **A different amount**
     starts the field with the stored amount, or with the default amount of the settings when the target has no
     amount.
   - The amount field calls `boostEditAmount(text, stored)` with the last valid amount. `Invalid` shows the lib text
     below the field and disables **Save**.
   - `saveOverride()` calls `boostSetOverride(list, choice, target, name)`. **Use the default** gives `null` as the
     choice, which removes the override. A `null` result, or a `false` result of the store, keeps the sheet open
     with the save error. A good result stores the list and closes the sheet.
   - `cancelOverride()` closes the sheet and stores nothing.
3. **The menu item.** Add `AUTO_BOOST` to `PageMenu.supported`. `PageMenuItems` gets an `onAutoBoost` handler.
   - `FeedPageScreen` gives the handler only for `Page.Release` with a feed GUID. The target is
     `BoostOverrideTarget.Release(feedGuid)` and the name is the release title.
   - The label is "Auto-boost: N sats" for an amount, "Auto-boost: Off" for **Never auto-boost**, and "Auto-boost"
     when the release has no override. "N sats" uses a `plurals` resource, so a count of 1 gives "1 sat".
   - The item opens the sheet over the release page.
4. **The sheet**, title **Auto-boost**, as a `ModalBottomSheet`.
   - The name of the target shows below the title.
   - A radio group with **Use the default**, **A different amount** and **Never auto-boost**.
   - With **A different amount**, the field **Boost amount** with "sats" and the number keyboard, and the lib error
     below the field.
   - **Save** and **Cancel**. The save error is "The override was not saved. Tap Save to try again."
   - The sheet shows one target at a time. The iPhone picker for two targets comes with the boost sheet of slice 5
     (open point 1).
5. **The group Overrides** on the Auto-boost screen, after the group **Where it applies**. It shows only when the
   list is not empty.
   - Each row shows the name and "N sats" or "Off". A tap opens the sheet for that target.
   - A release row and a station row use the same row.
6. Each label is a string resource. Use the iPhone label text without a change.

## Acceptance criteria

### Mechanical

Each criterion has a test in `app/src/test/`. `scripts/check.sh` runs each test.

1. A store test replays each `read_overrides` and `write_overrides` step of
   `vendor/musicindex-ffi/cases/override-cases.json` through `BoostOverrideStore` with a fake preference file. A read
   with `rewrite` true writes the list again. A write with a `null` lib result keeps the earlier stored value.
2. A model test replays each `set_override` step through `openOverride` and `saveOverride` with a fake store. The
   stored list is the list of the case. **Use the default** removes the override.
3. A model test: when the save fails, the sheet stays open with the save error, and the store keeps the earlier
   list.
4. A model test: an invalid amount gives the text of `boostEditAmount` as the field error, and **Save** is disabled.
   `cancelOverride()` stores nothing.
5. A model test: `openOverride` for a target with an amount starts **A different amount** with that amount. For a
   target with no override, it starts **Use the default**.
6. `PageHeaderTextTest`: the menu of a release page has `AUTO_BOOST` at the position that the crate gives.
7. A label test: the menu label is "Auto-boost: 250 sats", "Auto-boost: 1 sat", "Auto-boost: Off" or "Auto-boost"
   for the four states. Put the label choice in a function that the test can call.
8. The binding is at lib `c0f36ff`: `boostReadOverrides` resolves in the unit tests. The part 1 settings replay
   passes with the new singular cases of `settings-cases.json`.
9. `scripts/check.sh` passes.

### Visual

A person must examine these items on the emulator or a phone. Report each item as open until that examination is
complete.

1. On a public release page, ⋯ shows **Auto-boost**. A private release page does not show it.
2. The item opens the sheet with the release name and **Use the default** selected.
3. **A different amount** shows the field. An amount of 0 shows the lib error and **Save** is disabled.
4. After **Save** with 500, ⋯ shows "Auto-boost: 500 sats", and the Auto-boost screen shows the group **Overrides**
   with the release and "500 sats".
5. After **Never auto-boost**, the row shows "Off" and the menu shows "Auto-boost: Off". After **Use the default**,
   the row goes away, and the group goes away when the list is empty.
6. The override stays after a restart of the app.
7. The sheet is correct in the dark theme and after a rotation.

## Open Points

1. Inference: in this part, no screen creates a station override. The boost sheet of slice 5 opens the override
   sheet for the station and the song (ADR 0047 §Overrides item 9). This part keeps the station target in the
   store, the model, the group and the sheet. The picker for two targets comes in slice 5.
2. The iPhone app gives no target for a private release (`BrowserPages.swift` builds the target only for the route
   `.release`). This task follows the iPhone app. A change goes through the Rainbrook ADR.
3. Task writer choice: the amount error comes from `boostEditAmount`, not from an app text. The iPhone sheet uses
   `boostParseAmount` with its own text "Enter 1 to 100,000 sats.". The lib text keeps the rule and the text in
   lib. The orchestrator can change this choice.

## Checks

- Start the gate with this command, from the repository root:

  ```sh
  MUSICINDEX_LIB=$HOME/build/musicindex-lib MUSICINDEX_ASSETS=$HOME/build/musicindex-assets env 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' timeout 1500 scripts/check.sh > build/gate/wallet5-codex.log 2>&1
  ```

- Stop Gradle with `./gradlew --stop` after each gate. Do not start two builds at the same time.
- Put logs and other temporary files in `build/`, not in `/tmp`. Remove the temporary files that you made at the
  end.
- Do not start an emulator.

## Report

Write §Result: the changed files, the result of each mechanical criterion, and the test count before and after. Do
not commit. Leave each change in the working tree. The main session reads the diff and makes the commit.

## Result

Not started.
