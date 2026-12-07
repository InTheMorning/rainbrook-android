package org.rainbrook.rainbrook.relay

import java.io.IOException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.FutureTask
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import uniffi.musicindex_ffi.RelayEventStreamClient
import uniffi.musicindex_ffi.RelayEventStreamCommand as EventCommand
import uniffi.musicindex_ffi.RelayEventStreamInput as EventInput
import uniffi.musicindex_ffi.RelaySocketIoEventClient
import uniffi.musicindex_ffi.RelaySocketIoCommand as SocketCommand
import uniffi.musicindex_ffi.RelaySocketIoInput as SocketInput
import uniffi.musicindex_ffi.RelayStatus
import uniffi.musicindex_ffi.RelayUpdate

private sealed interface Action<I> {
    class Work<I>(val token: ULong, val run: (Operation, (I, Boolean) -> Unit) -> Unit) : Action<I>
    class Timer<I>(val token: ULong, val seconds: UInt, val input: I) : Action<I>
    class Cancel<I>(val token: ULong) : Action<I>
    class Update<I>(val value: RelayUpdate) : Action<I>
}

private class Operation {
    @Volatile var canceled = false
        private set
    var task: Future<*>? = null
    val abort = Abort()
    private var stream: LineStream? = null

    @Synchronized fun attach(value: LineStream): Boolean {
        if (canceled) {
            value.close()
            return false
        }
        stream = value
        return true
    }

    fun cancel() {
        val open = synchronized(this) {
            canceled = true
            stream.also { stream = null }
        }
        task?.cancel(true)
        abort.abort()
        try {
            open?.close()
        } catch (_: Exception) {
            // Cancellation ends the operation if close fails.
        }
    }
}

/** The owner transfers the executors to the adapter. Stop shuts them down. */
private class Runner<I, C>(
    private val handle: (I) -> List<C>,
    private val action: (C) -> Action<I>,
    private val listener: (RelayUpdate) -> Unit,
    private val serial: ExecutorService,
    private val io: ExecutorService,
    private val scheduler: ScheduledExecutorService,
) {
    private val operations = mutableMapOf<ULong, Operation>()
    private var finished = false

    private fun enqueue(block: () -> Unit) {
        try {
            serial.execute { if (!finished) block() }
        } catch (_: RejectedExecutionException) {
            // An operation can send a late result after Stop closes the queue.
        }
    }

    fun send(input: I, stop: Boolean = false) = enqueue {
        try {
            for (command in handle(input)) {
                if (!finished) execute(action(command))
            }
        } finally {
            // Stop before Start gives no update. The runner must release the executors.
            if (stop) finish()
        }
    }

    private fun execute(action: Action<I>) {
        when (action) {
            is Action.Cancel -> operations.remove(action.token)?.cancel()
            is Action.Update -> {
                val stopped = (action.value as? RelayUpdate.Status)?.value is RelayStatus.Stopped
                try {
                    listener(action.value)
                } finally {
                    if (stopped) finish()
                }
            }
            is Action.Work -> {
                val operation = Operation()
                operations[action.token] = operation
                val task = FutureTask<Unit> {
                    try {
                        action.run(operation) { input, complete ->
                            enqueue {
                                if (operations[action.token] === operation && !operation.canceled) {
                                    if (complete) operations.remove(action.token)
                                    sendOnQueue(input)
                                }
                            }
                        }
                    } finally {
                        enqueue {
                            if (operations[action.token] === operation) operations.remove(action.token)
                        }
                    }
                }
                operation.task = task
                io.execute(task)
            }
            is Action.Timer -> {
                val operation = Operation()
                operations[action.token] = operation
                operation.task = scheduler.schedule({
                    enqueue {
                        if (operations[action.token] === operation) {
                            operations.remove(action.token)
                            sendOnQueue(action.input)
                        }
                    }
                }, action.seconds.toLong(), TimeUnit.SECONDS)
            }
        }
    }

    private fun sendOnQueue(input: I) {
        for (command in handle(input)) {
            if (!finished) execute(action(command))
        }
    }

    private fun finish() {
        if (finished) return
        finished = true
        operations.values.forEach { it.cancel() }
        operations.clear()
        io.shutdownNow()
        scheduler.shutdownNow()
        serial.shutdown()
    }
}

/**
 * Runs the commands of a [RelayEventStreamClient] (musicindex ADR 0121): the network calls and the timers.
 * Each exception of a network call is "no response". The listener gets each update on the serial queue thread,
 * not on the main thread. After `Status(Stopped)` it gets no more updates.
 */
class EventStreamAdapter(
    client: RelayEventStreamClient,
    transport: RelayTransport = HttpUrlConnectionTransport(),
    listener: (RelayUpdate) -> Unit,
    serial: ExecutorService = Executors.newSingleThreadExecutor(),
    io: ExecutorService = Executors.newCachedThreadPool(),
    scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor(),
) {
    private val runner = Runner<EventInput, EventCommand>(client::handle, { command ->
        when (command) {
            is EventCommand.Cancel -> Action.Cancel(command.token)
            is EventCommand.Update -> Action.Update(command.value)
            is EventCommand.StartTimer -> Action.Timer(command.token, command.seconds, EventInput.TimerFired(command.token))
            is EventCommand.FetchSnapshot -> Action.Work(command.token) { operation, emit ->
                val input = try {
                    val response = transport.get(command.url, "application/json", 15.0, operation.abort)
                    EventInput.SnapshotResponse(command.token, response.status.toUShort(), response.body)
                } catch (_: Exception) {
                    EventInput.SnapshotFailed(command.token)
                }
                emit(input, true)
            }
            is EventCommand.OpenStream -> Action.Work(command.token) { operation, emit ->
                val stream = try {
                    transport.openLines(command.url, command.lastEventId, 60.0, operation.abort)
                } catch (_: Exception) {
                    emit(EventInput.StreamFailed(command.token), true)
                    return@Work
                }
                stream.use {
                    if (!operation.attach(stream)) return@Work
                    emit(EventInput.StreamResponse(command.token, stream.status.toUShort()), stream.status != 200)
                    if (stream.status != 200) return@Work
                    try {
                        while (!operation.canceled) {
                            val line = stream.readLine() ?: break
                            emit(EventInput.Line(command.token, line), false)
                        }
                    } catch (_: Exception) {
                        // A read error ends a stream after its status.
                    }
                    emit(EventInput.StreamEnded(command.token), true)
                }
            }
        }
    }, listener, serial, io, scheduler)

    fun start() = runner.send(EventInput.Start)
    fun networkChanged() = runner.send(EventInput.NetworkChanged)
    fun stop() = runner.send(EventInput.Stop, stop = true)
}

/** Runs the commands of a [RelaySocketIoEventClient]. The rules of [EventStreamAdapter] apply. */
class SocketIoAdapter(
    client: RelaySocketIoEventClient,
    transport: RelayTransport = HttpUrlConnectionTransport(),
    listener: (RelayUpdate) -> Unit,
    serial: ExecutorService = Executors.newSingleThreadExecutor(),
    io: ExecutorService = Executors.newCachedThreadPool(),
    scheduler: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor(),
) {
    private val runner = Runner<SocketInput, SocketCommand>(client::handle, { command ->
        when (command) {
            is SocketCommand.Cancel -> Action.Cancel(command.token)
            is SocketCommand.Update -> Action.Update(command.value)
            is SocketCommand.StartTimer -> Action.Timer(command.token, command.seconds, SocketInput.TimerFired(command.token))
            is SocketCommand.Get -> http(command.token) { abort ->
                transport.get(command.url, null, command.timeoutSeconds, abort)
            }
            is SocketCommand.Post -> http(command.token) { abort ->
                transport.post(command.url, command.body, command.timeoutSeconds, abort)
            }
        }
    }, listener, serial, io, scheduler)

    fun start() = runner.send(SocketInput.Start)
    fun networkChanged() = runner.send(SocketInput.NetworkChanged)
    fun stop() = runner.send(SocketInput.Stop, stop = true)

    private fun http(token: ULong, request: (Abort) -> HttpResult): Action<SocketInput> =
        Action.Work(token) { operation, emit ->
            val input = try {
                val response = request(operation.abort)
                SocketInput.HttpResponse(token, response.status.toUShort(), response.body)
            } catch (_: Exception) {
                SocketInput.HttpFailed(token)
            }
            emit(input, true)
        }
}
