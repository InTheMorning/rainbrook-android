# Task play-link-001: The Links And The Shortcuts For Play And Stop

- Status: done
- Date: 2026-12-25
- Owning decisions: Rainbrook ADR 0029 Decision 3 and Rainbrook ADR 0054 item 9. Rainbrook ADR 0003 gives the names
  of the two shortcuts.
- Example: `~/build/xcode/rainbrook/Rainbrook/Core/RadioURLAction.swift` and `RadioIntents.swift`.
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

A **launcher shortcut** is an entry in the menu of a long press on the app icon. It is an established Android term.

Operator choices, open for the operator:

- A shortcut and a link open the app, as the link on the iPhone does. The iPhone shortcuts do not open the app.
- With no selected station, **Play** opens **Live**, which has **Add Station**. The iPhone shows an error text.

## Work

1. `RadioLink.kt` parses a link to `PLAY` or `STOP`. The scheme is `rainbrook` and the host is `play` or `stop`, with
   the case ignored. The path is empty or "/". A user, a password, a port, a query or a fragment gives no action.
2. `RadioLinkActivity` has the intent filter for `VIEW` with `DEFAULT`, `BROWSABLE`, the scheme `rainbrook` and the
   hosts `play` and `stop`. It keeps the action in memory and starts `MainActivity` with no link. The system can start
   the app task again with its first intent, and that intent then has no action.
3. The action waits until the media controller connects. Then it runs one time.
4. `PLAY` plays the selected station. When the current item is that station, it does the same as the main control in
   the state **Play**. When the station plays or connects, `PLAY` does nothing. For a different item, use
   `StationsModel.shared.play(id, ::play)`. The selected station stays the same.
5. `STOP` stops the player for each source and keeps the queue position. Playback does not start. A `PLAY` that still
   waits for its station does not start after a `STOP`.
6. `res/xml/shortcuts.xml` has the static shortcuts **Play Rainbrook** and **Stop Rainbrook**. Each one opens
   `RadioLinkActivity` with its link. The icons use the plain glyphs `play` and `stop` of the app.
   Add the texts to `values` and `values-fr`. The French texts are drafts: "Lire Rainbrook" and "Arrêter Rainbrook".
   Add a draft row to `docs/tasks/language-task-002.md` for each one.
7. Add one bullet to `AGENTS.md` for the links and the shortcuts. Describe only the present.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Activity intents | extend | `app/src/main/java/org/rainbrook/rainbrook/MainActivity.kt` | `readPlayerIntent` reads the present extra. |
| Station play | extend | `app/src/main/java/org/rainbrook/rainbrook/station/StationsModel.kt` | It holds the play that waits. |
| Link parser | new | `app/src/main/java/org/rainbrook/rainbrook/RadioLink.kt` | Searched `wallet/WalletLinkActivity.kt`, `MainActivity.kt` and the binding. No code parses the scheme. |

## Acceptance criteria

Mechanical:

1. `RadioLinkTest` accepts `rainbrook://play`, `RAINBROOK://Stop` and `rainbrook://play/`. It refuses each part of
   Work item 1 that is not permitted, and an unknown host.
2. A test resolves the two links to `RadioLinkActivity` through the manifest.
3. An action before the connection of the controller runs one time after it. `MainActivity` starts with
   no link.
4. A `PLAY` for a station that plays sends no command. A `STOP` after a waiting `PLAY` gives no playback.
5. With no selected station, `PLAY` selects **Live** and starts no request.
6. A test reads `shortcuts.xml` and finds the two links. `LanguageTest` passes.

Visual, on the emulator:

1. A long press on the app icon shows the two shortcuts with their icons.
2. **Play Rainbrook** starts the selected station after a stop of the app process. **Stop Rainbrook** stops it.
3. After a Play link, a stop and an update of the open app, no playback starts.

## Rules for the delegate

- Do not commit. Do not change `../musicindex-lib` or `vendor/`.
- Put each Gradle log in `build/`. Run only the unit tests of the changed classes. The main session runs the gate.
