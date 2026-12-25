# Task episode-songs-003: The Song List And The Song Marks

- Status: done
- Date: 2026-12-25
- Owning decisions: Rainbrook ADR 0035 §The songs of an episode items 2, 4, 7 and 11 to 14. Rainbrook ADR 0058 items
  39 and 110. musicindex ADR 0141 R-TRACKROW-3 for the bars icon. ADR 0014 for the covers.
- Example: `~/build/xcode/rainbrook/docs/tasks/episode-songs-task-003-song-list.md`, `Rainbrook/EpisodeSongSheet.swift`
  and `Rainbrook/PlayerTransport.swift`
- Depends on: `docs/tasks/episode-songs-task-002.md`
- Prose rules: `~/.agents/skills/asd-ste100/SKILL.md`

The player shows the button "Song 2 of 19" between the two times of the seek bar. The button opens a sheet with the
songs of the episode. The seek bar has a mark at the start of each song.

## Work

1. `EpisodeSongs` of the binding gives the rows (`songs(language)`), the index of the current song
   (`currentIndex(position)`), the button text (`buttonText(position, language)`) and the fractions of the marks
   (`marks(duration)`). Give the raw player position, and null for an unknown duration. Do not write a rule in Kotlin.
2. `PlaybackCenter` gives the rows, the index and the fractions of the current queue item to the user interface. It
   changes them only when a value changes. A different item, a station and a live item give no songs.
3. `PlayerSeekRow` draws the marks on the track of the slider, in the player and in the full screen video. A mark is at
   the center of the thumb when its song starts. The marks have no semantics and are not a control.
4. The button shows only on the player screen, between the two times, with a touch target of 48 dp. It shows "Song 2
   of 19". Before the first song, it shows "Songs". An episode with no songs has no button. The Material Symbol
   `music_note` with no fill is before the text, with no content description (musicindex-assets 08830b0).
5. The sheet has the title "Songs" and **Done**. It opens at the current song. A tap on a row seeks to the start of the
   song, and the sheet stays open. The sheet closes when the list becomes empty.
6. A row has the cover, the title, the artist and the start time:
   - The current song has the bars icon on its cover and a semibold title.
   - A song with no image has the placeholder of the app, not the cover of the episode.
   - The binding gives the title "Unknown song". With `isTitleUnknown`, the title has the muted color.
   - A row that is not read, or that failed, shows only its start time.
   - From a font scale of 1.8, the text wraps and the time is below the artist.
   - TalkBack reads the title, the artist and the start time as one button. The current song is selected.
7. `EarlyCovers` loads the covers of the next rows.
8. The app gets no new string for these texts. The sheet title "Songs" is `buttonText` with the position
   `Double.NEGATIVE_INFINITY`, which is before each song. The texts have the language of the shown labels. After a
   language change, they show in the new language.
9. Change `AGENTS.md`: describe the button, the sheet and the marks. Describe only the present.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Songs of one play | extend | `app/src/main/java/org/rainbrook/rainbrook/boost/EpisodePlaySongs.kt` | It does not give the rows. |
| Playback state | extend | `app/src/main/java/org/rainbrook/rainbrook/player/PlaybackCenter.kt` | It gives the playback state to the screens. |
| Seek row | extend | `app/src/main/java/org/rainbrook/rainbrook/ui/PlayerSeekRow.kt` | It has no marks and no button. |
| Track row | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/TrackRows.kt` | It has the bars icon on a cover. Share the part, do not copy it. |
| Early covers | reuse | `app/src/main/java/org/rainbrook/rainbrook/ui/EarlyCovers.kt` | It loads the covers of the next rows. |
| Song sheet | new | `app/src/main/java/org/rainbrook/rainbrook/ui/EpisodeSongSheet.kt` | Searched `UpNextSheet.kt`, `InformationSheet.kt` and `TrackRows.kt`. Their rows have a drag, a payment or a duration, not a start time. |

## Acceptance criteria

Mechanical. Write the tests before the code:

1. The state has one row for each song. A different item gives an empty list, and an equal value gives no new state.
2. The button has the text "Songs" before the first song and "Song 2 of 2" in the second song of two.
3. The button does not show for an item with no songs, and it does not show in the full screen video.
4. A tap on a row seeks to its start and keeps the sheet open. An empty list closes the sheet.
5. A row shows the title of the binding. With `isTitleUnknown`, the title has the muted color.
6. A row that is not read shows only its start time.
7. The current row has the selected property, and each row is one TalkBack button.
8. The drawing input of the seek row has one mark for each fraction of the binding, and the marks add no semantics.
9. `LanguageTest` passes.

Visual, on the emulator with Episode 164 of Homegrown Hits:

1. The button and the marks show. They do not show for a music track.
2. The sheet opens at the current song. A tap on a row plays that song.
3. The seventh song shows "Unknown song".
4. The marks are at the position of the thumb when a song starts, in light and in dark.
5. At the largest text size, the button, the times and the rows show their complete text.

## Rules for the delegate

- Do not commit. Do not change `../musicindex-lib` or `vendor/`.
- Put each Gradle log in `build/`. Run only the unit tests of the changed classes. The main session runs the gate.
