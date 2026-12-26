# Boost Name Task 001: The Sender Name Comes First And Applies To Each Boost

- Owner: musicindex ADR 0145 R-ABOUT-5 items 1 to 12 at musicindex `aaa557b`. The texts P5, P7 and P8 are in
  `~/build/musicindex/docs/glossary.md`.
- Status: done, 2026-12-26. The gate passes.

## Goal

The field **Your name** is the first section of the Boosts screen. The boost sheet has a row **Your name** that changes
the name of one boost.

## Files to read

- `~/.agents/skills/asd-ste100/SKILL.md` for each comment and test message
- `~/build/musicindex/docs/adr/0145-the-about-screen-and-the-boost-text-notice-of-the-phone-apps.md`, R-ABOUT-5
- `ui/BoostSettingsScreens.kt`, `ui/BoostSheet.kt`, `ui/AppFrame.kt` (`openBoost`) and `boost/AutoBoostModel.kt`
  (`sendManualBoost`) of the app
- The tests `BoostSheetStateTest`, `ManualBoostSemanticsTest`, `LastBoostSettingsTest`, `AutoBoostModelTest` and
  `BoostHistoryStoreTest`

## Files to change

The files in the list above, and `strings.xml` of `values`, `values-fr` and `values-fr-rCA`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Settings field | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/BoostSettingsScreens.kt | `BoostFieldRow` has a label that stays visible with a value. |
| Sheet state | extend | app/src/main/java/org/rainbrook/rainbrook/ui/BoostSheet.kt | `BoostSheetState` gets the name of one boost. |
| Manual send | extend | app/src/main/java/org/rainbrook/rainbrook/boost/AutoBoostModel.kt | `sendManualBoost` gets the name. |
| Name limit | reuse | vendor/musicindex-ffi | `boostCutName`. |

## Steps

1. On `BoostsScreen`, move **Your name** above the **Auto-boost** row, and below the wallet notice and **Connect a
   Wallet**. Add the footer P7 below it, in the style of the other footer. Add no heading. The field is active only with
   a wallet. **Each boost** keeps **Boost amount**, **Boost message** and its footer.
2. `BoostSheetState` gets the parameter `initialName: String`, with no default value. The two `open` functions of
   `ManualBoostSheetModel` get it too. `openBoost` gives the stored name after `boosts.openBoosts()`.
3. The sheet shows **Your name** directly after **Message**, and the footer P5 below the two fields. The field is on one
   line. It is not active during a send.
4. The label **Your name** and the prompt P8 show together when the field is empty and has no focus. A usual
   `OutlinedTextField` hides the placeholder in that condition. Use the overload with `TextFieldState` and
   `TextFieldLabelPosition.Attached(alwaysMinimize = true)`. Give **Message** and **Amount** no change.
5. A name of more than 64 characters is cut with `boostCutName`, as `editMessage` does with `boostCutMessage`.
6. `send` gives the name to its function, and `sendManualBoost` gets the parameter `senderName: String` with no default
   value. A name with no text gives `BoostSender` a null name. The function does not read `settings.senderName`.
   The auto-boost continues to use the stored name.
7. A change in the sheet does not change the stored name.
8. Write the strings P5, P7 and P8 with the exact text of the glossary in English, French and Canadian French.
   `values-fr-rCA` has only the texts that differ from `values-fr`. Change the text of `boost_sheet_message_notice`.
   In XML, write each apostrophe in the form that the file uses now.

## Acceptance criteria

### Mechanical

1. A Robolectric test shows the sequence of the Boosts screen: **Your name**, P7, **Auto-boost**, **Each boost**,
   **Boost amount**, **Boost message**, P4. With no wallet, the notice is first and the name field is not active.
2. A test shows that the sheet starts with the stored name and that a change stays only in the sheet.
3. A test reads the boost record of a manual boost: a changed name is `sender_name`, and an empty name gives no
   `sender_name` when a stored name exists.
4. A test shows that an auto-boost sends the stored name.
5. A test shows that a name of 100 characters becomes the result of `boostCutName`.
6. A Robolectric test shows that the empty name row has its label and P8, and that a row with a name has its label and
   no P8.

### Visual

1. The label stays visible on the two screens with a name and with no name.
2. The sheet and the screen have no cut text in French at a font scale of 1.5.

## Checks

Run the test classes of this task with this command from the repository root:

```bash
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches \
  'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' \
  ./gradlew --console=plain --project-cache-dir build/gradle-project-cache :app:testDebugUnitTest --tests '*Boost*' --tests '*LanguageTest'
```

- Do not commit. Do not run `scripts/check.sh`. Do not change a different repository.
- Put temporary files of more than 100 MB in `build/`, not in `/tmp`.

## Results

- The tests and the full gate pass.
- An emulator check at 360 dp shows the two screens with a name and with no name. The same check in French at a font
  scale of 1.5 shows no cut text.
- On the emulator, a change of the name in the sheet did not change the stored name.
- After **Send**, the sheet hides its fields and shows the result, as before this task. The next open of the sheet shows
  the stored name. R-ABOUT-5 item 9 says that the row shows the stored name in the open sheet. This difference is open
  for the owner of the record.
- An independent review found no defect in the payment and in the batch. The main session corrected the no-break space
  of P8 in French and the cursor position at the name limit. No test examines that cursor position.
- Not examined: TalkBack, the accessibility audit, the release APK, a phone and a real payment.
- The operator has not judged the visual criteria.
