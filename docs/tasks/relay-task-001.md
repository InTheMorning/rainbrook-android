# Task relay-001: The Transport Adapter Of The Relay Clients

Date: 2026-12-06. Source: the brief `research_notes/client-apps/relay-events-move-brief.md` in
`~/build/musicindex-research` (Step 3), and the orchestrator message of 2026-12-06. Owner of the API form:
musicindex ADR 0121 (`~/build/musicindex/docs/adr/0121-a-client-crate-makes-no-network-call-and-gives-a-step-function.md`).

## Goal

Write the Android transport adapter of the two relay clients of the binding: `RelayEventStreamClient` and
`RelaySocketIoEventClient`. The adapter does the network calls and the timers. The crate keeps the client state.
Write JVM tests that run the real binding with a fake transport.

This task does not change a screen. It does not show the display. A later task does that, after musicindex-lib
gives a decoder for the display payload.

## Rules For The Delegate

- Write prose and comments in Simplified Technical English: `/home/citizen/.agents/skills/asd-ste100/SKILL.md`.
- Do not commit. Leave the change in the working tree. The main session reads the diff and commits.
- Do not parse a relay payload in Kotlin. The adapter gives `RelayUpdate` values to its listener without a
  change. Do not read JSON, SSE fields, Engine.IO packets or Socket.IO packets in Kotlin (brief mechanical
  criterion 5).
- Do not change `scripts/build-musicindex-ffi.sh`, the files in `vendor/`, or the screen code.
- Stop and report if the binding API does not permit an item of this task. Do not make an architecture decision.

## Files To Read

- `~/build/musicindex-lib/docs/plans/relay-client-plan.md`, sections "The API Form", "The Event Stream Client",
  "The Socket.IO Client" and "The Duties Of The App".
- `~/build/xcode/rainbrook/Rainbrook/URLSessionEventStream.swift`: the headers, the timeouts and the line reader.
- `vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt`: the types `RelayEventStreamClient`,
  `RelayEventStreamConfig`, `RelayEventStreamInput`, `RelayEventStreamCommand`, `RelaySocketIoEventClient`,
  `RelaySocketIoConfig`, `RelaySocketIoInput`, `RelaySocketIoCommand`, `RelayUpdate` and `RelayStatus`. Run
  `scripts/build-musicindex-ffi.sh` first if the folder is missing.
- `~/build/musicindex-lib/relay-client/src/event_stream.rs` and `socket_io.rs` at revision 6b269f7
  (`git -C ~/build/musicindex-lib show 6b269f7:relay-client/src/event_stream.rs`), to see which inputs each
  phase accepts.
- `app/build.gradle.kts` and `app/src/test/java/org/rainbrook/rainbrook/AmountCasesTest.kt`: how the JVM tests
  load the host library of the binding.

## Files To Change

New files in `app/src/main/java/org/rainbrook/rainbrook/relay/`:

1. `RelayTransport.kt`. An interface for the network calls, so that the tests can give a fake:
   - `fun get(url: String, accept: String?, timeoutSeconds: Double): HttpResult`
   - `fun post(url: String, body: ByteArray, timeoutSeconds: Double): HttpResult`
   - `fun openLines(url: String, lastEventId: String?, timeoutSeconds: Double): LineStream`
   - `HttpResult(status: Int, body: ByteArray)`. `LineStream : Closeable` with `val status: Int` and
     `fun readLine(): String?` (null at the end).
   - Each function blocks. It throws `IOException` when there is no response.
2. `LineReader.kt`. Reads lines from an `InputStream`. It ends a line at each LF (byte 10). It removes one
   trailing CR (byte 13). It keeps empty lines. It gives a last group of bytes with no LF as a last line. It decodes
   each line as UTF-8 with replacement of bad bytes. This is the line rule of the plan. It is not an SSE parser.
3. `HttpUrlConnectionTransport.kt`. The `RelayTransport` with `java.net.HttpURLConnection`:
   - `get`: method GET, the `Accept` header when `accept` is not null, connect and read timeout from
     `timeoutSeconds`.
   - `post`: method POST, `Content-Type: text/plain;charset=UTF-8`.
   - `openLines`: method GET, `Accept: text/event-stream`, `Cache-Control: no-cache`, `Last-Event-ID` when
     `lastEventId` is not null. For a status that is not 200, it closes the connection and gives a `LineStream`
     with no lines. `close()` disconnects, so that a blocked `readLine` stops.
   - The status of a response with no HTTP status is 0, the same as Swift.
4. `RelayAdapter.kt`. The adapters of the two clients. Both use one shared runner, not two copies:
   - One serial input queue: a single-thread executor. The adapter calls `client.handle(input)` only on this
     queue. It runs all commands of one list before the next input.
   - Each command starts at once and does not wait for a request to end. The network work runs on an IO
     executor. Its result goes back to the serial queue as an input with the token of the command.
   - The adapter keeps the open operations by token: a running request, an open `LineStream` and a timer.
     `Cancel { token }` stops the operation: cancel the task, close the `LineStream`, cancel the timer.
   - `StartTimer` uses a scheduler. It gives `TimerFired { token }` when the timer ends.
   - `Update` goes to the listener on the serial queue, without a change. After `Status(Stopped(...))` the
     adapter gives no more updates. It closes each open operation and ends its executors.
   - Public functions: `start()` gives `Start`, `networkChanged()` gives `NetworkChanged`, `stop()` gives `Stop`.
     The owner calls `stop()` when it does not want more updates (plan: the cancel of the consumer maps to Stop).
   - Event stream commands:
     - `FetchSnapshot` → `transport.get(url, "application/json", 15.0)` → `SnapshotResponse` or, after
       `IOException`, `SnapshotFailed`.
     - `OpenStream` → `transport.openLines(url, lastEventId, 60.0)`. `IOException` before the status →
       `StreamFailed`. Then `StreamResponse(status)`. With status 200: one `Line` for each line, then
       `StreamEnded` at the end or after an `IOException`. With a different status: close, and send no more
       input.
   - Socket.IO commands: `Get` → `transport.get(url, null, timeoutSeconds)`, `Post` → `transport.post(...)`.
     The result is `HttpResponse` or, after `IOException`, `HttpFailed`.
   - The constructors take the client, the transport, the listener, and the executors and the scheduler as
     parameters with real defaults, so that the tests can give their own.
5. `app/src/main/AndroidManifest.xml` already has `INTERNET`. Do not add a permission.

New tests in `app/src/test/java/org/rainbrook/rainbrook/relay/`. They run the real binding (host library) and a
fake `RelayTransport`. Use a manual scheduler in the tests, not real time. Wait for the queues with a latch or a
drain function, not with `Thread.sleep` of a fixed time.

1. `LineReaderTest`: LF, CRLF, one CR only removed (`"a\r\r\n"` gives `"a\r"`), empty lines kept, last line
   with no LF, UTF-8 that crosses a buffer edge, bad UTF-8 bytes.
2. `HttpUrlConnectionTransportTest`: with `com.sun.net.httpserver.HttpServer` on `127.0.0.1` port 0, check the
   headers of each function (`Accept`, `Cache-Control`, `Last-Event-ID`, `Content-Type`), the status, the body,
   and the lines of a stream. Check that `close()` stops a `readLine` that waits.
3. `EventStreamAdapterTest` with the real `RelayEventStreamClient`:
   - Start: the fake gets the snapshot GET with `application/json` and timeout 15. Snapshot 200 → the listener
     gets `Status(Connecting)`, `Snapshot`, then `Status(Live)` after the stream status 200 (plan: update order).
     The stream open has timeout 60.
   - Lines of one SSE event with the configured event name → one `Event` update.
   - Stop: the open `LineStream` is closed, the last update is `Status(Stopped(Requested))`, and an input that
     comes after it gives no update.
   - The watchdog timer fires → the stream is closed and a new snapshot GET starts.
   - The stream ends → a backoff timer starts; it fires → a new attempt starts.
   - `networkChanged()` during an open stream → the stream is closed and a new snapshot GET starts at once.
   - Snapshot `IOException` → `SnapshotFailed` → a backoff timer.
4. `SocketIoAdapterTest` with the real `RelaySocketIoEventClient`: the first `Get` goes to the polling URL,
   an `IOException` gives a backoff timer, and `stop()` gives `Status(Stopped(Requested))` as the last update.
   Take the handshake answer for a full connect from
   `~/build/musicindex-lib/relay-client/cases/socket-io-client-cases.json` at revision 6b269f7, and add one test
   that reaches `Status(Live)` or the first `Event` if the cases give a short path. The test gives that text to
   the fake transport as bytes. It does not parse it.

## Checks

- `scripts/check.sh` passes. Run it with `< /dev/null`.
- `grep -rnE "JSONObject|org\.json|kotlinx\.serialization|\"data:|\"event:|split\(\":\"\)" app/src/main` finds
  nothing.

## Acceptance Criteria

Mechanical:

1. `EventStreamAdapterTest` and `SocketIoAdapterTest` pass with the real host library of the binding.
2. `LineReaderTest` and `HttpUrlConnectionTransportTest` pass.
3. No file in `app/src/main` parses a relay payload. The review of the diff checks this item.
4. `scripts/check.sh` passes, with lint.

Visual: none in this task. Visual criterion 3 of the brief stays open until the display task.

## Operator Choices

- The binding uses the UniFFI option `java_8_compatible` (`scripts/uniffi-android.toml`). Without it, each method
  call of a relay client calls `Reference.reachabilityFence` (API 28) and the app has minSdk 26. Lint `NewApi`
  stops the gate if the option goes away.
- The adapter gives a "failed" input for each exception of a network call, not only for `IOException`. Else the
  client could wait for ever in the snapshot phase, which has no watchdog.
- Each transport call gets an `Abort`. The transport registers `HttpURLConnection.disconnect` before it blocks.
  `Cancel` and `Stop` run it, so that a request that waits does not hold the connection until its timeout (review
  finding of 2026-12-06).
- After `close()` of a stream on the JVM, the helper threads `relay-line-read` and `relay-line-disconnect` can
  stay until the read timeout of 60 s. They are daemon threads and they give no input after the close. On Android,
  `disconnect` of the OkHttp connection is expected to stop the read. This is an inference, not a test result.
  The task does not change this.

## Base components

| Component | Status | Location | Reason |
| --- | --- | --- | --- |
| Relay client state machines | reuse | `vendor/musicindex-ffi/kotlin/uniffi/musicindex_ffi/musicindex_ffi.kt` | The binding gives both clients (musicindex ADR 0121). |
| Swift transport adapter | reuse | `/home/citizen/build/xcode/rainbrook/Rainbrook/URLSessionEventStream.swift` | The example for the headers, the timeouts and the line reader. |
| Binding test setup | reuse | `app/build.gradle.kts` | The JVM tests already load the host library. |
| Android HTTP transport and command runner | new | `app/src/main/java/org/rainbrook/rainbrook/relay` | Searched this repository and `~/build/musicindex-lib`. The app has no HTTP client, and musicindex-lib makes no network call (musicindex ADR 0121). |
