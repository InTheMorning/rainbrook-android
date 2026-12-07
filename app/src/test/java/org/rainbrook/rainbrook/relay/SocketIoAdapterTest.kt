package org.rainbrook.rainbrook.relay

import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

class SocketIoAdapterTest {
    private val polling = "https://example.test/socket.io/?EIO=4&transport=polling&event_id=id"

    private fun run(test: (AdapterHarness, SocketIoAdapter) -> Unit) {
        RelaySocketIoEventClient(RelaySocketIoConfig(polling, "/event", "remoteValue")).use { client ->
            AdapterHarness().use { h ->
                val adapter = SocketIoAdapter(client, h.transport, h.listener, h.serial, h.io, h.scheduler)
                h.stop = adapter::stop
                test(h, adapter)
            }
        }
    }

    @Test fun failureStartsBackoffAndStopIsLast() = run { h, adapter ->
        adapter.start()
        h.status(RelayStatus.Connecting)
        val get = h.transport.requests.next()
        assertEquals("GET", get.method)
        assertEquals("$polling&t=1", get.url)
        assertNull(get.accept)
        assertEquals(30.0, get.timeout, 0.0)
        get.fail()
        h.status(RelayStatus.Waiting(1u))
        val timer = h.scheduler.nextTimer()
        assertEquals(1, timer.seconds.toInt())
        adapter.stop()
        h.stopped()
        assertTrue(timer.isCancelled)
        timer.run()
        adapter.networkChanged()
        assertTrue(h.updates.isEmpty())
    }

    @Test fun handshakeConnectPingAndEventUseTheRealBinding() = run { h, adapter ->
        adapter.start()
        h.status(RelayStatus.Connecting)
        // Source: musicindex-lib 6b269f7, socket-io-client-cases.json, testHandshakeConnectPingEventAndStop.
        h.transport.requests.next().respond(body = "0{\"sid\":\"s1\",\"pingInterval\":1000,\"pingTimeout\":2000}")
        val connect = h.transport.requests.next()
        assertEquals("POST", connect.method)
        assertEquals("$polling&sid=s1&t=2", connect.url)
        assertEquals(15.0, connect.timeout, 0.0)
        assertEquals("40/event,", String(connect.body!!))
        connect.respond(body = "")
        val poll = h.transport.requests.next()
        assertEquals("GET", poll.method)
        assertNull(poll.accept)
        assertEquals(8.0, poll.timeout, 0.0)
        poll.respond(body = "40/event,\u001e2\u001e42/event,[\"remoteValue\",{\"title\":\"Song\"}]")
        h.status(RelayStatus.Live)
        val pong = h.transport.requests.next()
        assertEquals("POST", pong.method)
        assertEquals("3", String(pong.body!!))
        pong.respond(body = "")
        val event = h.updates.next() as RelayUpdate.Event
        assertEquals("remoteValue", event.value.event)
        assertEquals("{\"title\":\"Song\"}", event.value.data)
        val pending = h.transport.requests.next()
        adapter.stop()
        h.stopped()
        pending.respond(body = "40/event,")
        adapter.start()
        assertTrue(h.updates.isEmpty())
    }

    @Test fun timerAndNetworkChangeStartNewRequests() = run { h, adapter ->
        adapter.start()
        h.status(RelayStatus.Connecting)
        h.transport.requests.next().fail()
        h.status(RelayStatus.Waiting(1u))
        h.scheduler.nextTimer().run()
        h.status(RelayStatus.Connecting)
        val old = h.transport.requests.next()
        adapter.networkChanged()
        h.status(RelayStatus.Connecting)
        val current = h.transport.requests.next()
        assertEquals("$polling&t=3", current.url)
        old.respond(body = "late")
        h.drain()
        assertTrue(h.updates.isEmpty())
    }
}
