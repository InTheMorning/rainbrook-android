package org.rainbrook.rainbrook.wallet

import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class NwcSessionDriverTest {
    private fun cases(): List<JSONObject> {
        val array = JSONObject(File(System.getProperty("musicindex.nwcCases")!!).readText()).getJSONArray("sessions")
        return (0 until array.length()).map(array::getJSONObject)
    }

    private fun input(v: JSONObject): NwcSessionInput {
        val now = v.getLong("now_ms").toULong()
        return when (v.getString("type")) {
            "start" -> NwcSessionInput.Start(now)
            "opened" -> NwcSessionInput.Opened(now)
            "received" -> NwcSessionInput.Received(v.getString("text"), now)
            "connection_failed" -> NwcSessionInput.ConnectionFailed(now)
            "wake" -> NwcSessionInput.Wake(now)
            "request_made" -> {
                val result = v.getJSONObject("result")
                NwcSessionInput.RequestMade(v.getLong("number").toULong(),
                    if (result.has("error")) NwcRequestResult.Failure(NwcException.Encrypt()) else {
                        val event = result.getJSONObject("event")
                        NwcRequestResult.Success(NwcRequestEvent(event.getString("event_id"), event.getString("event_json")))
                    }, now)
            }
            else -> error("The case input is unknown.")
        }
    }

    private fun replay(name: String) = runTest {
        val case = cases().single { it.getString("name") == name }
        val steps = case.getJSONArray("steps")
        val active = (0 until steps.length()).map(steps::getJSONObject).takeWhile {
            it.getJSONObject("input").getLong("now_ms") != 99999L
        }
        val expectedInputs = active.map { input(it.getJSONObject("input")) }
        val sends = active.flatMap { step ->
            val effects = step.getJSONArray("effects")
            (0 until effects.length()).map(effects::getJSONObject).filter { it.getString("type") == "send" }
                .map { it.getString("text") }
        }
        val received = mutableListOf<NwcSessionInput>()
        val sent = mutableListOf<String>()
        val timerWakes = Channel<ULong>(Channel.UNLIMITED)
        lateinit var callbacks: NwcSocketCallbacks
        var now = 100uL
        var closed = false
        val requestInput = expectedInputs.filterIsInstance<NwcSessionInput.RequestMade>().singleOrNull()
        val driver = NwcSessionDriver(
            open = { relay, cb ->
                assertEquals(parseNwcUri(case.getString("uri")).relays.first(), relay)
                callbacks = cb
                object : NwcSocket {
                    override fun send(text: String): Boolean { sent += text; return true }
                    override fun close() { closed = true }
                }
            },
            nowMs = { now }, nowSeconds = { 42uL },
            waitUntil = { at, wake ->
                assertEquals(10100uL, at)
                while (true) wake(timerWakes.receive())
            },
            request = { uri, info, request, seconds ->
                assertEquals(case.getString("uri"), uri)
                assertEquals(42uL, seconds)
                assertEquals(NwcRequest.GetInfo, request)
                assertTrue(info.methods.contains("get_info"))
                now = requestInput!!.nowMs
                when (val result = requestInput.result) {
                    is NwcRequestResult.Success -> result.event
                    is NwcRequestResult.Failure -> throw result.error
                }
            },
            onInput = { received += it },
        )
        NwcSession.test(case.getString("uri")).use { session ->
            val running = async { driver.run(case.getString("uri"), session) }
            runCurrent()
            expectedInputs.drop(1).forEach { next ->
                now = when (next) {
                    is NwcSessionInput.Opened -> next.nowMs
                    is NwcSessionInput.Received -> next.nowMs
                    is NwcSessionInput.ConnectionFailed -> next.nowMs
                    is NwcSessionInput.Wake -> next.nowMs
                    is NwcSessionInput.RequestMade -> next.nowMs
                    else -> error("The case input is unknown.")
                }
                when (next) {
                    is NwcSessionInput.Opened -> callbacks.opened()
                    is NwcSessionInput.Received -> callbacks.received(next.text)
                    is NwcSessionInput.ConnectionFailed -> callbacks.failed()
                    is NwcSessionInput.Wake -> timerWakes.send(next.nowMs)
                    is NwcSessionInput.RequestMade, is NwcSessionInput.Start -> Unit
                }
                runCurrent()
            }
            val result = (running.await() as NwcSessionEffect.TestFinished).result
            val lastEffects = active.last().getJSONArray("effects")
            val expected = lastEffects.getJSONObject(lastEffects.length() - 1).getJSONObject("result")
            if (expected.getString("type") == "success") {
                val methods = expected.getJSONArray("methods")
                assertEquals(NwcTestResult.Success(expected.getString("alias"),
                    (0 until methods.length()).map(methods::getString), NwcCipher.NIP44_V2), result)
            } else {
                val failure = when (expected.getJSONObject("failure").getString("failure")) {
                    "timeout" -> NwcTestFailure.Timeout
                    "relay_connection" -> NwcTestFailure.RelayConnection
                    else -> error("The case failure is unknown.")
                }
                assertEquals(NwcTestResult.Failure(failure), result)
            }
            assertEquals(expectedInputs, received)
            assertEquals(sends, sent)
            assertTrue(closed)
        }
    }

    @Test fun testSuccess() = replay("test success")
    @Test fun testTimeLimit() = replay("test time limit")
    @Test fun testConnectionFailureOpening() = replay("test connection failure opening")
    @Test fun testRequestError() = replay("test request error")

    @Test fun cancellationClosesTheSocket() = runTest {
        var closed = false
        val driver = NwcSessionDriver(open = { _, _ -> object : NwcSocket {
            override fun send(text: String) = true
            override fun close() { closed = true }
        } }, waitUntil = { _, _ -> awaitCancellation() })
        val uri = cases().first().getString("uri")
        NwcSession.test(uri).use { session ->
            val running = async { driver.run(uri, session) }
            runCurrent()
            running.cancel()
            running.join()
            assertTrue(closed)
        }
    }

    @Test fun relayCloseGivesConnectionFailed() = runTest {
        lateinit var callbacks: NwcSocketCallbacks
        val inputs = mutableListOf<NwcSessionInput>()
        val driver = NwcSessionDriver(open = { _, cb ->
            callbacks = cb
            object : NwcSocket {
                override fun send(text: String) = true
                override fun close() = Unit
            }
        }, waitUntil = { _, _ -> awaitCancellation() }, onInput = { inputs += it })
        val uri = cases().first().getString("uri")
        NwcSession.test(uri).use { session ->
            val running = async { driver.run(uri, session) }
            runCurrent()
            callbacks.opened()
            runCurrent()
            callbacks.closed()
            runCurrent()
            assertEquals(NwcSessionEffect.TestFinished(NwcTestResult.Failure(NwcTestFailure.RelayConnection)), running.await())
            assertTrue(inputs.last() is NwcSessionInput.ConnectionFailed)
        }
    }
}
