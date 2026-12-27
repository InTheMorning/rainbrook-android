# Task settings-cards-001: The Pages Below Settings Are In Cards

- Status: done. The visual check is open for the operator.
- Date: 2026-12-27
- Owning decision: ADR 0012 R-LOOK-2 items 1 to 3, 5 and 9
- Source: the operator choice of 2026-12-27 for the iPhone look, as the orchestrator session relayed
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

ADR 0012 R-LOOK-2 item 1 puts each list of rows on the pages of **Settings** in cards. These pages have no cards now.
The iPhone app has an inset grouped `Form` on each page. The lists of **Live** already have the cards of `CardRows.kt`.

Read these files first:

- `app/src/main/java/org/rainbrook/rainbrook/ui/CardRows.kt` and `LiveRoot.kt`
- The iPhone pages in `~/build/xcode/rainbrook/Rainbrook/`: `SettingsView.swift`, `LibrarySettingsView.swift`,
  `PlaybackSettingsView.swift`, `NodeSettingsView.swift`, `BoostsSettingsView.swift`, `AutoBoostSettingsView.swift` and
  `WalletSettingsView.swift`. They give the group of each row, the headings and the footers. Read them only.

## Work

1. Put the rows of these pages in cards with `CardRow`, `CardText`, `CardHeader` and `CardFooter`: **Library**,
   **Playback**, **Saved filter**, **Wallet**, **Boosts**, **Auto-boost**, **Boost history**, **Node**, **Diagnostics**,
   **About** and **Licenses**. Use the groups of the iPhone page when the page has the same rows.
2. The page color shows between the cards. A row has a minimum height of 52 dp and the inset `CARD_INSET`. The full
   width of a row with a tap reacts to the tap.
3. A help text that belongs to a group is the footer of its card. A heading is above its card.
4. A row that does an action and opens no page has the accent color (item 3). **Disconnect** keeps the error color.
5. A text field is in a card row. It keeps its label, its placeholder, its unit, its error text, its keyboard and its
   save behavior.
6. **Playback log** and the license text page are texts and not lists. They keep their layout.
7. `BoostHistoryList` with `closedRow` is in the boost sheet, and a sheet has the card color. It keeps its look there.
   **Auto-boost** in a sheet gets the same cards as the page, on the page color.
8. In **Music** and **Podcasts** of **Live**, the first item of the list has 8 dp more space above it than **Stations**
   in **My Stations**. Remove that space for the first item only. The subsequent cards and headings keep it.
9. `app/src/test/resources/live/` has the item "b" in the upcoming answer with the status `live`. Give it the status
   `pending` and a start time, so the row below **Starting soon** shows a date. Correct each test that depends on it.

## Rules

- Change no text, no setting, no order of the settings and no state logic. Report a difference from the iPhone page
  that needs one of these changes.
- Keep each test tag, each TalkBack name, role, state, heading and live region. The row stays the switch or the radio
  button for TalkBack.
- Do not change the root of **Settings** (item 7 of R-LOOK-2).
- Extend the parts of `CardRows.kt` when a page needs more. Do not make a second card.
- Do not change `docs/`, `AGENTS.md`, `.claude/` or a different repository. Do not commit.
- Put temporary files of more than 100 MB in `build/`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Card parts | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/CardRows.kt` | The Settings pages use the cards of Live. |
| Switch row | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt` | `SettingsSwitchRow` replaces the copy in the Playback page. |
| Boost fields | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/BoostSettingsScreens.kt` | The field goes in a card row. |

## Acceptance criteria

Mechanical:

1. The present tests of these pages pass. Only the test of the item "b" has a changed expected result.
2. A Compose test for **Playback**, **Auto-boost** and **About** finds each switch, radio button and link row with its
   role and state, and finds each heading as a heading.
3. A test finds the first heading of **Music** at the same distance from the tray as **Stations** of **My Stations**.
4. `assembleDebug testDebugUnitTest lintDebug` passes with this command form:
   `env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process ./gradlew --offline --project-cache-dir build/gradle-project-cache assembleDebug testDebugUnitTest lintDebug`

Visual, for the main session and the operator:

1. Each page, light and dark, beside the iPhone page: cards, corners, separators, headings and footers.
2. The pages at a font scale of 2.0 show each text.

## Results on 2026-12-27

- The walk on the emulator opened the eleven pages, light and dark, at font scale 1.0 and 2.0. Each page showed its cards
  and its texts.
- **Playback**, **Boosts** and **Node** are compared with the iPhone app on an iOS simulator. The corners, the insets, the
  headings and the footers agree. ADR 0012 R-LOOK-2 items 1 and 2 now give these values for each card.
- These differences from the iPhone remain, and they are open for the operator:
  1. A text field has the outline of Material 3. On the iPhone the field has no outline.
  2. **At end of queue** and **Daily limit** are radio rows. On the iPhone they are menus.
  3. On the iPhone, **Playback** also has **Stream quality** and **HLS buffer**.
  4. **Node** shows an error above the address field. The iPhone shows it below the action rows.
