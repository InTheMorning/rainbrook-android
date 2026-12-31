# Download Settings Task 001: Music And Podcasts Have Separate Download Settings

Owner: musicindex ADR 0177, all rules. The file is
`/home/citizen/build/musicindex/docs/adr/0177-music-and-podcast-downloads-have-separate-settings.md`. Read it first. Do not
change that repository. ADR 0010 of this app owns the background work.
Status: complete.

## Goal

Settings › Library has the groups Music and Podcasts, each with **Auto-download** and **Wi-Fi only**. A download that waits
tells its reason. The removal of one episode keeps the saved show, and **Undo** puts the episode back.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Download center | extend | app/src/main/java/org/rainbrook/rainbrook/download/DownloadCenter.kt | It gives the settings, the network kind and the pause to the model. |
| Background work | extend | app/src/main/java/org/rainbrook/rainbrook/download/DownloadWorker.kt | The request gets the network condition of the start effect. |
| Library model owner | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryContent.kt | It makes the automatic jobs and runs the new effect. |
| Library binding | extend | app/src/main/java/org/rainbrook/rainbrook/search/ListRunner.kt | `LibraryBinding` ignores the new effect at this time. |
| Undo events | extend | app/src/main/java/org/rainbrook/rainbrook/library/LibraryRestore.kt | A saved show needs `RestoreEpisodes`. |
| Setting store | extend | app/src/main/java/org/rainbrook/rainbrook/player/QueueSettingsStore.kt | It has the old **Auto-download** value. |
| Switch rows | reuse | app/src/main/java/org/rainbrook/rainbrook/ui/SettingsScreens.kt | `SettingsSwitchRow` and `CardRow` draw each switch. |
| Track rows | extend | app/src/main/java/org/rainbrook/rainbrook/ui/TrackRows.kt | The rows get the line of the reason. |

## Rules

### The settings

1. The old stored value of **Auto-download** becomes the value of Music. Keep its key, so the value of an existing user
   stays. Podcasts starts off. **Wi-Fi only** starts on for each type. The three other values get their own keys in the
   preferences `rainbrook`. The defaults come from `defaultDownloadSettings`.
2. One object of the application holds the current `DownloadSettings` as a `StateFlow`. The screens, the download center
   and `LibraryContent` read that one object. A change applies immediately.
3. `downloadSettingsView` gives each heading, label, help text and the value of the row **Library** of the Settings root.
   Delete the strings that no code uses after this, in each language folder.

### The download center

4. The sequence at the start is `ExplicitItems`, `Settings`, `Network`, then `AppPaused` when no activity shows, then
   `Launch` and `Recovered`. WorkManager can start the process with no activity. Each later change sends its event.
   `AppPaused` and `AppResumed` follow `ProcessLifecycleOwner`.
5. The network kind comes from the default network of `ConnectivityManager`: no network gives `NONE`,
   `NET_CAPABILITY_NOT_METERED` gives `NOT_METERED`, and each other network gives `METERED`. Give the kind through an
   interface or a flow, so that a unit test can change it.
6. `Launch.podcastGuids` is necessary only for a stored queue from before this version. Read the GUIDs one time, with
   `podcastTrackGuids` of a `LibraryModel` that loads the stored files. Then store a mark, and give an empty list at each
   later start. With no `queue.json`, do not load the Library. Do not run the effects of that temporary model.
7. The WorkManager request has `UNMETERED` when `needsUnmetered` is true or when Data Saver is on. In the other cases it has
   `CONNECTED`.
8. A loss of Wi-Fi is not a failed try (R-WIFI-2 item 4). Two cases exist:
   - The system stops the worker, because its network condition is not true now.
   - The transfer ends with a connection error, and the request has the condition, and the network is not unmetered now.
   In the two cases, send no `Completed`. The same request must stay in WorkManager and run again when Wi-Fi comes. When
   the system stops the worker for its condition, WorkManager keeps the request. For the connection error, return
   `Result.retry()`. If the model cancels the task, the cancel continues to work as now. A real HTTP error and an error on
   Wi-Fi stay failures. Put this decision in one function with a unit test.

### The automatic downloads

9. Each add by the person uses `autoDownloadJobs` of the download model with its `LibraryAddItems`. **Download** and
   **Download All** continue to download all their tracks. An add of a show gives no automatic download.
10. `addPrivateFeed` uses the same function. A private show gives no job. A private music feed gives its tracks when
    **Auto-download** of Music is on.
11. Send `LibraryEvent.AutoDownloadPodcasts` after each `Load` of a `LibraryModel`, also after a node change that makes a new
    model, and after each change of the setting. The clock values are the values of the other Library events.
12. `LibraryEffect.Download` gives its tracks to `DownloadCenter.enqueue`. No other jobs start for these tracks. Wait for
    `ready` of the center, and do not block the queue of the Library model.

### The removal of an episode

13. `restoreEvents` sends `RestoreEpisodes` for a show that is still saved and that lost episodes: the show record from
    before the removal, and the GUIDs of the episodes that the removal took away. Do not name an episode that a different
    action removed.
14. `restoreEvents` never sends `RemoveRelease` or `AddRelease` for a show that is still saved. The known episodes of the
    show go away with `RemoveRelease`. When a different release returns, the relative position of that show can change. That
    is acceptable.
15. Each copy of a `LibraryRelease` keeps `removedEpisodes`.
16. A music release keeps its present behavior: the removal of one track ends the release.
17. A saved show with no episodes stays in **Podcasts** of the Library, and its page stays open. A private show has the
    group `music`, so it stays in **Releases**, and its page also stays open (ADR 0177 open point 5). The page of a show with no episodes shows the text "No episodes.", in
    French "Aucun épisode.", in the secondary text color. Rainbrook has the same text. Add one string for it. This is a
    session choice, and the glossary row is open for the website session. **Play** is not active.
    A private music release with no tracks and a show that the person removed still close their page.

### The reason of a wait

18. `waitReason` of the download model gives the text. The app has no rule and no text of its own.
19. Each track row and each episode row that shows the library state icon shows the reason on its own line, below the other
    text lines, in the secondary text color. A row with no reason keeps its height.
20. TalkBack reads `libraryItemWordWithReason` as the label of the state icon. The reason line is not read a second time.
21. The page button shows no reason. Its accessibility label is the word with `releaseWaitReason` of the page tracks.
22. The line goes away immediately when the model no longer waits. The rows already read `DownloadCenter.revision`.
23. The tiles, the player and the queue show no reason line.

## Files

Change only the files of the table, their callers, the string files and the tests in `app/src/test`. Do not change
`AGENTS.md`, an ADR or `scripts/`. If the binding does not have a value
that a rule needs, complete the other rules and report it.

## Acceptance criteria

### Mechanical

1. A test: the old value on gives Music on and Podcasts off. With no stored value, the two are off. **Wi-Fi only** is on
   for each type.
2. A test: the four combinations give the value of the row **Library** from the binding in the Settings root.
3. A test: the request condition for each value of `needsUnmetered` and of Data Saver.
4. Tests of the center: a change from not metered to metered cancels the task of a job with **Wi-Fi only**, and a change
   back starts it. A change of the switch to off starts the waiting job.
5. A test: a start with no activity gives `AppPaused` before `Launch`, and a waiting job gets a request with the condition.
6. A test of the function of rule 8: a stop for the condition, a connection error on a mobile network, a connection error on
   Wi-Fi, an HTTP error and a success.
7. Tests of `LibraryContent`: an add of a release with Music on gives its tracks, an add of a show with Podcasts on gives
   none, and an add of an episode gives one. The effect `Download` gives jobs one time.
8. Tests: the removal of one episode keeps the show, for a public and for a private show, and **Undo** gives the earlier
   Library. The removal of the last episode keeps the show and its open page.
9. A Compose test: a waiting track row has the reason line and the spoken word with the reason. After the change of the
   network kind, the line is gone.
10. A Compose test: the Library page of Settings has the two headings and the four switches, and each switch has its name.
11. `LanguageTest` passes, and no unused string stays.

### Visual

1. Settings › Library shows the two groups and the four switches with full texts at 320 dp.
2. A waiting track row shows "Waits for Wi-Fi" below its other lines.

## Checks

Run the focused unit tests from the repository root with this command, and replace NAME:

```sh
env GRADLE_USER_HOME=$PWD/build/gradle-home GRADLE_RO_DEP_CACHE=$HOME/.gradle/caches 'ORG_GRADLE_PROJECT_kotlin.compiler.execution.strategy=in-process' ./gradlew --offline :app:testDebugUnitTest --tests 'NAME'
```

Then run all unit tests one time. Do not run `scripts/check.sh`. Do not start an emulator. Write comments in Simplified
Technical English (`/home/citizen/.agents/skills/asd-ste100/SKILL.md`). Do not commit. Do not make a test weaker. Put files of
more than 100 MB in `build/`. If a rule has a problem, complete the other rules first, then report the problem. At the end, report the changed files, the tests and each
rule that is not complete.
