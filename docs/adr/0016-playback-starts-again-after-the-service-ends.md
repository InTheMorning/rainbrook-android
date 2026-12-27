# ADR 0016: Playback Starts Again After The Service Ends

- Status: accepted
- Date: 2026-12-26
- Owner: operator
- Class: situational. Supersede this record when the app gets a media library for other apps, such as Android Auto.
  Also supersede it when the last source changes its form.
- Bar: opposite choice by mistake. An agent can remove the library service because the app has no library, or add
  content to it for other apps.
- Uses: Rainbrook ADR 0034 §Persistence (the last source), ADR 0001 R-ANDROID-6 item 3 (the service owns the player).
- Operator choice, 2026-12-26: the app gets playback resumption. The alternative was no change.
- Task: [playback-resumption-001](../tasks/playback-resumption-task-001.md)

## Context

Media3 ends the foreground state of the service 10 minutes after a pause. Android then stops the service.
On an emulator with API 37, this occurred 11 minutes after the pause. The controls went away from the lock screen, and
the Play key of a headset did nothing. The person had to open the app.

Playback resumption is the Media3 function that starts the service again. It has two paths:

- A headset or a Bluetooth device sends the Play key to `MediaButtonReceiver`.
- The system controls ask a `MediaLibraryService` for the recent item. The Media3 documentation says that a
  `MediaSessionService` is not sufficient for this path.

## Decision

### R-RESUME-1: The Play key starts the last source

1. The manifest declares a receiver for `android.intent.action.MEDIA_BUTTON`. The Play key, the Play/Pause key and the
   headset key start the service when no session is active.
2. The service plays the item that it loads at its start. The function `launchShown` of the binding selects that item
   (Rainbrook ADR 0034 §Persistence). A track continues at its stored position.
3. When there is no item that the player can play, the receiver does not start the service. Android stops an app that
   starts a foreground service and shows no notification.
4. The service gives the known live rows to `launchShown` while the process is alive. In a new process, the live rows
   are not known, and the key plays the queue item.

### R-RESUME-2: The system controls keep the last source

1. `PlaybackService` is a `MediaLibraryService`. It gives the recent item only to the system controls.
2. The app gives no content to other apps. The root for each other browser stays refused.
3. `onPlaybackResumption` gives the item of the player with its title, artist and artwork. With no item, it fails.
4. Playback does not start without a command from the person.
5. Android selects where the item shows. On API 37, the full quick settings show it. The lock screen and the first
   view of the shade do not show it.

## Acceptance Criteria

Mechanical:

- R-RESUME-1 items 2 to 4 and R-RESUME-2 items 2 and 3: `PlaybackResumptionTest`.

Emulator, by an agent, because Robolectric does not have the limits of Android for a foreground service:

1. After the service ends, the Play key starts a station and a track.
2. After the service ends, the full quick settings show the last source, and the Play button there starts it.
3. With an empty queue and no last station, the Play key starts nothing, and the app does not stop with an error.

Visual. A person must examine this item with a real phone. It stays open until the check:

1. Play on a Bluetooth headset starts the last source 15 minutes after a pause.

## What This Record Leaves Open

1. A stored live item in a new process. The service can read the Live tab before playback, but the person then waits
   for the network. The present rule plays the queue item.
2. Android 8.0 and 8.1 give an app 5 seconds to show the notification. Later versions give more time. A station can
   need 5 seconds for its playlist, and Android 8 can then stop the app. This is an inference from the Android code. No
   check on Android 8 was done.
3. The first card after a restart of the phone. On the API 37 emulator, System UI showed only the top part of the card,
   with no title and no Play button. This occurred after two restarts of two. A new layout of System UI showed the
   complete card, and the app sent no new data. Thus the fault is in the drawing of System UI. No check on a real phone
   was done. The Play key operates in this state.
4. The cover on that card. It did not show after the restart. The cause is not known.
