# Task iphone-look-003: The Scrolled Title, The Station Name And The Error Text Follow The iPhone

- Status: done. The visual check is open for the operator.
- Date: 2026-12-27
- Owning decision: ADR 0012 R-LOOK-2 item 8 and R-LOOK-5 items 5, 14 and 15
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

The orchestrator session sent these points after the look at the images of task iphone-look-002.

## Work

1. The large title of **Live** becomes the small centered title when the list is scrolled. The title of **Search**
   stays large, because the iPhone does not change it.
2. An error before the first audio shows the text of the iPhone app, in English and in French.
3. A station with no track shows its name below the cover. This replaces the rule "in the title bar only" of an
   earlier task.
4. The info menu has the station group only while the station connects, plays or has a pause. With no group, **Info**
   is gray.

## Known limits

- The glyph of an empty cover does not change. `icons/map.json` of musicindex-assets has no Material Symbol for the
  meaning `station`.
- The error text is in the iPhone app and in this app. musicindex-lib has no such text. When the lib gives it, this app
  deletes `stream_could_not_play`.
- The iPhone has its own text for a stream with no audio in the time limit. This app shows "Cannot play the stream"
  of the binding for that case.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Root top bar | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/EmptyRoot.kt` | `RootBar` gets the parameter `scrolled`. |
| Error text of a play | extend | `app/src/main/java/org/rainbrook/rainbrook/PlaybackState.kt` | `playbackErrorResource` also gives the text of a player error. |
| State that can stop | reuse | `vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt` | `playbackCanStop` of the binding is the rule of the iPhone app. |

## Acceptance criteria

Mechanical:

1. `PodcastsFirstViewUiTest`: the title of **Live** has 34 sp at the top of the list and 17 sp after a scroll.
2. `BarTitleTest`: the scrolled title is semibold and in the center.
3. `PlaybackStateTest`: the text of a player error, and the player states that give the station group.
4. `PlayerScreenTitleTest`: the name of a station with no track shows in the top bar and below the cover.
5. `scripts/check.sh` passes.

Visual, for the operator:

1. **Live**, **Search** and the player after a stream error look like the iPhone app in dark and in light.
