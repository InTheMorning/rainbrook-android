# Task not-responding-001: The Cause Of The "Rainbrook isn't responding" Dialog

Date: 2026-12-11. Owner: ADR 0001 R-ANDROID-7 (the gate). This task makes no change in the app.

## Goal

Find the cause of the three dialogs of `browse-tabs-task-002.md` and `browse-tabs-task-003.md`. The two files
are in `docs/tasks/` at commit 51d3175. Android shows this dialog when a touch waits 5 seconds for the app.
The usual name of the fault is ANR.

## Result

The evidence shows a slow emulator. It shows no cause in the app. This is not proved for each of the three dialogs,
because only one of them has a trace.

Two waits outside the app code can stop a frame for some seconds:

1. **A wait for the disk of the emulator.** In run 5-0, with no added load, the main thread waited 8.91 s for one page
   of memory from the disk. This was in the start frame. In a fling of the same run, the render thread waited 4.0 s for
   one page, and the main thread waited for the render thread. That frame took 4,136 ms, with 96 ms of work on the main
   thread.
2. **A wait for the graphics of the emulator.** With 96 busy processes on the host, the dialog occurred in two runs. In
   the two traces, the render thread is in `rcCreateSyncKHR` and `qemu_pipe_read`. This is a wait for the graphics
   program on the host. The main thread waits for the render thread and runs no app code.

The trace of the old dialog (06:05) shows the two waits at the same time. The main thread has the state `D` in
`folio_wait_bit_common`, the wait for a page. The render thread is in `rcCreateSyncKHR` and `qemu_pipe_read`.

Inference: the disk wait alone can cause the dialog, if it occurs while a touch waits. No run showed that.

## The Runs

The cases are:

- A: a tap on an artist.
- B: fast flings of **Tracks**, as in `browse-tabs-task-002.md`.
- C: flings of **Tracks** with a read of the screen between them, as in `browse-tabs-task-003.md`.
- L: flings through the longest list of **Artists**.
- S: one touch each 0.5 s from the start of the app.

A run with load has busy processes on the host and one process that writes to the host disk.

| Busy processes | Runs | Cases | Host load average | Longest frame | Dialogs |
| --- | --- | --- | --- | --- | --- |
| 0 | 7 | A 1, B 3, C 1, L 1, S 1 | 5 to 56 | 0.9 s in six runs, 9.8 s in run 5-0 | 0 |
| 24 | 7 | A 2, B 2, C 2, L 1 | 15 to 37 | 4.3 to 5.6 s | 0 |
| 48 | 10 | A 2, B 3, C 3, S 2 | 10 to 67 | 7.5 to 11.4 s | 0 |
| 96 | 4 | B 2, C 2 | 37 to 108 | 16.5 to 20.2 s | 2 |

- The load average is the one-minute value at the start and at the end of each run. Other sessions used the host
  during the runs, so the value is not zero without added load.
- The longest frame with load is usually the start frame. It gives no dialog, because no touch arrives at the app
  before its window shows. The log of case S shows this.
- The two runs with 96 processes and no dialog are not complete. The app was too slow, and the run did not find the
  **Tracks** tab.
- Six runs of block 1 used the build of commit `02742a5`. The other 22 used the same code with time measurements.
- The dialogs with 96 processes are forced. They show what a slow host does. They do not prove the host load at the
  time of the three dialogs, because that load was not recorded.
- Six more runs stopped before their result was saved, because of a defect in the run script. They are not in the
  table.

## The Main Thread

The longest list of **Artists** had 2,023 items. The times are from 1,550 recompositions with no added load:

| Part of `ArtistBrowseRows` | Median | 99 % | Maximum |
| --- | --- | --- | --- |
| `SideEffect` | 0.41 ms | 3.59 ms | 15.24 ms |
| Composition | 2.22 ms | 10.45 ms | 24.88 ms |

With 24 busy processes and 397 items, the maximum was 23 ms for the `SideEffect` and 118 ms for the composition. This
work can make a frame late, but it cannot stop a touch for 5 seconds.

A search of the app code for file work found one read on the main thread. `SavedFilterStore` reads its small
preferences file one time, when the app starts. The Library files and the cover files use `Dispatchers.IO`.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Capture script | new | scripts/capture-anr.sh | Searched `scripts/` and `~/build/musicindex-lib`. No script saves the data of a dialog. |

## Capture Steps

Do these steps when the dialog shows, and before the emulator stops. A start with `-wipe-data` deletes the evidence.

1. Run `scripts/capture-anr.sh build/anr-capture`. The folder must be new or empty.
2. Read `anr-block.txt`. It has the reason, the load, the pressure values and the processor time of each process.
3. Read the threads `main` and `RenderThread` in the file of the folder `anr`. An app fault shows app code in `main`.
   A slow emulator shows `main` in `DrawFrameTask::drawFrame` and `RenderThread` in `qemu_pipe_read`.
4. Find the process number of the app at the end of the same file. A value of `folio_wait_bit_common` is a wait for a
   page of memory.
5. Compare `host-load.txt` with the table of this task.

One trace shows one moment. Thus examine the processor time of the thread also.

## Evidence

The folder is `~/build/musicindex-research/sources/captures/2026-12-11-rainbrook-anr`.

- `runs.jsonl` has one line for each of the 28 runs.
- `anr-5-1-Cl` and `anr-5-2-Bl` are the captures of the two forced dialogs.
- `anr-trace-0605.txt` is the trace of the old dialog.
- `logs` has the logs, the frame data and the thread times. `scripts` has the run scripts.

## Acceptance criteria

Mechanical:

- `scripts/check.sh` passes.
- `scripts/capture-anr.sh` saves `/data/anr`, the log, the ANR block and the frame data of a dialog. The main session
  proved this with the two forced dialogs. No gate test can do this, because it needs an emulator with the dialog.

Visual: none.

## Open checks

- The cause of the two old dialogs with no trace.
- The dialog on a real phone. No phone was in these runs. A dialog on a phone is not explained by this result.
- A dialog from the disk wait alone.
