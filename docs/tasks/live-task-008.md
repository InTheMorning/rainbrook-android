# Live Task 008: The Bell Of A Release Page

- Status: done on 2026-12-28.
- Owner: musicindex ADR 0172 R-PUSH-11 item 11
- Prose rules: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`. Read it first.
- Limits: do not commit. Do not start an emulator. Put no large file in `/tmp`, and delete your temporary files. Do not
  change `docs/`, `AGENTS.md`, `scripts/` or `vendor/`. The main session does that.

## Goal

A release page has the bell in the top bar, as the show page has. The bell stays in the top bar while the page is
scrolled and the bar shows the title.

## Files to change

- `app/src/main/java/org/rainbrook/rainbrook/ui/FeedPageScreen.kt`
- `app/src/main/java/org/rainbrook/rainbrook/ui/AppFrame.kt`
- `app/src/test/java/org/rainbrook/rainbrook/ui/PageSelectionUiTest.kt`

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Bell | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/LiveBell.kt | `LiveFeedBell` has the state, the permission question and the pill. |
| Top bar of a page | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/PageHeader.kt | `PageScaffold` has `beforeInformation`. |

## Rules

1. `FeedPageScreen` shows the bell when `podcast` is true or the kind of the header is `PageKind.RELEASE`. The other
   conditions stay: no episode, `push`, `feedGuid` and the header are not null, and `hasLiveItem` is true.
2. The group of the bell is `MediumGroup.PODCAST` when `podcast` is true, and `MediumGroup.MUSIC` for a release page.
3. `AppFrame` gives `push = app.push` and `onNotifications = { nav = nav.openNotifications() }` also to the call for
   `Page.Release` and `Page.Playlist`. Rule 1 keeps the bell off a public playlist page.

## Mechanical criteria

1. `PageSelectionUiTest`: the release page with a live item has one bell at the left of **Information**.
2. `PageSelectionUiTest`: a release page with no live item, a public playlist page and an episode page have no bell.
3. `PageSelectionUiTest`: a tap on the bell of a release page stores the group `MUSIC`. `PushCenter.group` gives it. If
   the test push center cannot turn a bell on, report that and do not change the push center.
4. `PageSelectionUiTest`: after a scroll that puts the title in the top bar, the bell is displayed and does not overlap
   the title or **Information**. The width is 360 dp and the font scale is 1.0 and 2.0.
5. The full unit test task passes.

## Checks

The emulator walk of 2026-12-28 used a local test node that gives the live index and a push address. The live node gives
no push address, so it gives no bell (ADR 0172 R-PUSH-2 item 3). The bell stayed in the scrolled top bar of a show page
and of the release page of "HeyCitizen's Test Album". That release had a live item, so the walk also showed its live row.
