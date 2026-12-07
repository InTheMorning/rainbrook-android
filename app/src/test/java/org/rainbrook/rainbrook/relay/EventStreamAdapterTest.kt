package org.rainbrook.rainbrook.relay

import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class EventStreamAdapterTest {
    private fun run(test: (AdapterHarness, EventStreamAdapter) -> Unit) {
        RelayEventStreamClient(RelayEventStreamConfig(
            "https://example.test/snapshot", "https://example.test/stream", "metadata", 0uL, emptyList(), 35u,
        )).use { client ->
            AdapterHarness().use { h ->
                val adapter = EventStreamAdapter(client, h.transport, h.listener, h.serial, h.io, h.scheduler)
                h.stop = adapter::stop
                test(h, adapter)
            }
        }
    }

    private fun connect(h: AdapterHarness, adapter: EventStreamAdapter): FakeLines {
        adapter.start()
        h.status(RelayStatus.Connecting)
        val snapshot = h.transport.requests.next()
        assertEquals("https://example.test/snapshot", snapshot.url)
        assertEquals("GET", snapshot.method)
        assertEquals("application/json", snapshot.accept)
        assertEquals(15.0, snapshot.timeout, 0.0)
        snapshot.respond(body = "snapshot bytes")
        assertArrayEquals("snapshot bytes".toByteArray(), (h.updates.next() as RelayUpdate.Snapshot).value)
        val open = h.transport.streams.next()
        assertEquals("https://example.test/stream", open.url)
        assertNull(open.lastEventId)
        assertEquals(60.0, open.timeout, 0.0)
        val stream = FakeLines()
        open.result.complete(stream)
        h.status(RelayStatus.Live)
        h.drain()
        assertEquals(35, requireNotNull(h.scheduler.timers.peek()).seconds.toInt())
        return stream
    }

    @Test fun givesUpdatesInOrderAndStopsTheStream() = run { h, adapter ->
        val stream = connect(h, adapter)
        stream.line("event: metadata")
        stream.line("id: 7")
        stream.line("data: opaque payload")
        stream.line("")
        val event = h.updates.next() as RelayUpdate.Event
        assertEquals("metadata", event.value.event)
        assertEquals("7", event.value.id)
        assertEquals("opaque payload", event.value.data)
        adapter.stop()
        h.stopped()
        assertTrue(stream.closed.await(5, TimeUnit.SECONDS))
        val count = h.history.size
        stream.line("data: late")
        stream.line("")
        adapter.networkChanged()
        adapter.start()
        assertEquals(count, h.history.size)
    }

    @Test fun watchdogClosesTheStreamAndRetriesAfterBackoff() = run { h, adapter ->
        val stream = connect(h, adapter)
        val watchdog = h.scheduler.nextTimer()
        assertEquals(35, watchdog.seconds.toInt())
        watchdog.run()
        h.status(RelayStatus.Waiting(1u))
        assertTrue(stream.closed.await(5, TimeUnit.SECONDS))
        val retry = h.scheduler.nextTimer()
        assertEquals(1, retry.seconds.toInt())
        retry.run()
        h.status(RelayStatus.Connecting)
        assertEquals("https://example.test/snapshot", h.transport.requests.next().url)
    }

    @Test fun networkChangeClosesStreamAndStartsSnapshotAtOnce() = run { h, adapter ->
        val stream = connect(h, adapter)
        adapter.networkChanged()
        h.status(RelayStatus.Connecting)
        assertTrue(stream.closed.await(5, TimeUnit.SECONDS))
        assertEquals("https://example.test/snapshot", h.transport.requests.next().url)
        h.drain()
        assertTrue(h.scheduler.timers.all { it.isCancelled })
    }

    @Test fun endStartsBackoffAndTimerStartsSnapshot() = run { h, adapter ->
        val stream = connect(h, adapter)
        stream.reads.put(FakeLines.Read.End)
        h.status(RelayStatus.Waiting(1u))
        val timer = h.scheduler.nextTimer()
        assertEquals(1, timer.seconds.toInt())
        timer.run()
        h.status(RelayStatus.Connecting)
        h.transport.requests.next()
    }

    @Test fun snapshotFailureStartsBackoff() = run { h, adapter ->
        adapter.start()
        h.status(RelayStatus.Connecting)
        h.transport.requests.next().fail()
        h.status(RelayStatus.Waiting(1u))
        assertEquals(1, h.scheduler.nextTimer().seconds.toInt())
    }

    @Test fun readFailureStartsBackoff() = run { h, adapter ->
        val stream = connect(h, adapter)
        stream.reads.put(FakeLines.Read.Fail)
        h.status(RelayStatus.Waiting(1u))
        assertEquals(1, h.scheduler.nextTimer().seconds.toInt())
        assertTrue(stream.closed.await(5, TimeUnit.SECONDS))
    }

    @Test fun lateStreamAfterNetworkChangeIsClosed() = run { h, adapter ->
        h.transport.allowLateOpen = true
        adapter.start()
        h.status(RelayStatus.Connecting)
        h.transport.requests.next().respond()
        assertTrue(h.updates.next() is RelayUpdate.Snapshot)
        val opening = h.transport.streams.next()
        try {
            adapter.networkChanged()
            h.status(RelayStatus.Connecting)
            h.transport.requests.next()
            val late = FakeLines()
            opening.result.complete(late)
            assertTrue(late.closed.await(5, TimeUnit.SECONDS))
            h.drain()
            assertTrue(h.updates.isEmpty())
            assertEquals(1L, late.reading.count)
        } finally {
            opening.result.complete(FakeLines())
        }
    }

    @Test fun streamFailureBeforeStatusStartsBackoff() = run { h, adapter ->
        adapter.start()
        h.status(RelayStatus.Connecting)
        h.transport.requests.next().respond()
        assertTrue(h.updates.next() is RelayUpdate.Snapshot)
        h.transport.streams.next().result.completeExceptionally(java.io.IOException("No status."))
        h.status(RelayStatus.Waiting(1u))
        assertEquals(1, h.scheduler.nextTimer().seconds.toInt())
    }

    @Test fun non200StreamStopsWithoutReadingLines() = run { h, adapter ->
        adapter.start()
        h.status(RelayStatus.Connecting)
        h.transport.requests.next().respond()
        assertTrue(h.updates.next() is RelayUpdate.Snapshot)
        val stream = FakeLines(404)
        h.transport.streams.next().result.complete(stream)
        h.status(RelayStatus.Stopped(RelayStopReason.NOT_FOUND))
        assertTrue(h.serial.awaitTermination(5, TimeUnit.SECONDS))
        assertTrue(stream.closed.await(5, TimeUnit.SECONDS))
        assertEquals(1L, stream.reading.count)
    }

    @Test fun stopBeforeStartShutsDownExecutors() = run { h, adapter ->
        adapter.stop()
        assertTrue(h.serial.awaitTermination(5, TimeUnit.SECONDS))
        assertTrue(h.io.isShutdown)
        assertTrue(h.scheduler.isShutdown)
        adapter.start()
        assertTrue(h.history.isEmpty())
    }

    @Test fun stopAbortsAPendingSnapshotRequest() = run { h, adapter ->
        adapter.start()
        h.status(RelayStatus.Connecting)
        val snapshot = h.transport.requests.next()
        adapter.stop()
        assertTrue(snapshot.aborted.await(5, TimeUnit.SECONDS))
        assertTrue(h.serial.awaitTermination(5, TimeUnit.SECONDS))
    }
}
