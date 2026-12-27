package org.rainbrook.rainbrook.node

import androidx.lifecycle.ViewModelStore
import java.io.IOException
import java.lang.reflect.Modifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.relay.Abort
import org.rainbrook.rainbrook.relay.HttpResult
import org.rainbrook.rainbrook.relay.RelayTransport
import uniffi.musicindex_ffi.Services
import uniffi.musicindex_ffi.defaultNode

@OptIn(ExperimentalCoroutinesApi::class)
class NodeSettingsModelTest {
    private val address = "https://node.example"
    private val listUrl = "$address/.well-known/musicindex.json"
    private val advertised = Services("https://index.example", "https://images.example", lyrics = null,
        "https://relay.example", push = null)
    private val list = HttpResult(200, """
        {"version":1,"index":"${advertised.index}/","image_cache":"${advertised.imageCache}","lyrics":"https://lyrics.example","relay":"${advertised.relay}"}
    """.trimIndent().toByteArray())
    private val now = 1_800_000_000L
    private val old = StoredNode(
        NodeFields("https://old-node.example", index = "https://old-index.example",
            imageCache = "https://old-images.example"),
        Services("https://old-index.example", "https://old-images.example", lyrics = null,
            "https://old-relay.example", push = null),
        now - 100,
    )

    private class FakeTransport : RelayTransport {
        val urls = mutableListOf<String>()
        val replies = mutableMapOf<String, HttpResult>()
        val failures = mutableSetOf<String>()

        override fun get(url: String, accept: String?, timeoutSeconds: Double, abort: Abort): HttpResult {
            assertEquals("application/json", accept)
            urls.add(url)
            if (url in failures) throw IOException("Connection failed.")
            return replies.getValue(url)
        }

        override fun post(url: String, body: ByteArray, timeoutSeconds: Double, abort: Abort, contentType: String): Nothing =
            error("Unexpected POST")

        override fun openLines(url: String, lastEventId: String?, timeoutSeconds: Double, abort: Abort): Nothing =
            error("Unexpected line stream")
    }

    private inner class Fixture(scope: TestScope, initial: StoredNode) {
        val values = mutableMapOf<String, String?>()
        val store = NodeStore(object : NodeValues {
            override fun read(key: String) = values[key]
            override fun write(values: Map<String, String?>) { this@Fixture.values.putAll(values) }
        }).also { it.write(initial) }
        val http = FakeTransport()
        val center = NodeCenter(store, http, StandardTestDispatcher(scope.testScheduler)) { now }
        val model = NodeSettingsModel(center)
    }

    private fun withModel(initial: StoredNode = old, test: suspend TestScope.(Fixture) -> Unit) = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val owner = ViewModelStore()
        val fixture = Fixture(this, initial)
        owner.put("node", fixture.model)
        try {
            test(fixture)
        } finally {
            owner.clear()
            runCurrent()
            Dispatchers.resetMain()
        }
    }

    @Test fun readsStoredServicesWithoutARelay() = withModel { f ->
        val services = requireNotNull(old.services)
        f.values.remove("rainbrook.node.services.relay")
        assertEquals(old.copy(services = services.copy(relay = services.index)), f.store.read())
    }

    /** musicindex ADR 0157 R-NODE-4 item 5 and Check 2. */
    @Test fun theSettingsHaveNoLyricsOverrideAndIgnoreAStoredOne() = withModel { f ->
        assertEquals("musicindex ADR 0157 R-NODE-4 item 5: the node settings have no lyrics override. Remove the field.",
            listOf("address", "index", "imageCache"),
            NodeFields::class.java.declaredFields.filterNot { Modifier.isStatic(it.modifiers) }.map { it.name })
        f.values["rainbrook.node.override.lyrics"] = "ftp://lyrics.example"
        f.values["rainbrook.node.services.lyrics"] = "https://lyrics.example"
        assertEquals(old, f.store.read())

        f.http.replies[listUrl] = list
        f.http.replies["${advertised.index}/v1/node/capabilities"] = HttpResult(200, byteArrayOf())
        val center = NodeCenter(f.store, f.http, StandardTestDispatcher(testScheduler)) { now }
        assertEquals(NodeResult.Saved, center.save(NodeFields(address)))
        assertNull(center.services.value.lyrics)
        assertTrue(f.values.filterKeys { "lyrics" in it }.values.all { it == null })
    }

    @Test fun savesTheNodeAndTheCheckedServices() = withModel { f ->
        val capabilities = "${advertised.index}/v1/node/capabilities"
        f.http.replies[listUrl] = list
        f.http.replies[capabilities] = HttpResult(200, byteArrayOf())
        val draft = NodeFields("$address/")
        f.model.edit(draft)
        f.model.save()
        assertTrue(f.model.state.value.checking)
        assertEquals(old, f.store.read())
        runCurrent()
        assertEquals(listOf(listUrl, capabilities), f.http.urls)
        assertEquals(StoredNode(draft, advertised, now), f.store.read())
        assertEquals(draft, f.center.fields.value)
        assertEquals(advertised, f.center.services.value)
        assertEquals(NodeSettingsState(draft, result = NodeResult.Saved), f.model.state.value)
    }

    @Test fun notFoundUsesTheNodeAddressWithNoOptionalServices() = withModel { f ->
        val capabilities = "$address/v1/node/capabilities"
        f.http.replies[listUrl] = HttpResult(404, byteArrayOf())
        f.http.replies[capabilities] = HttpResult(200, byteArrayOf())
        f.model.edit(NodeFields(address))
        f.model.save()
        runCurrent()
        assertEquals(listOf(listUrl, capabilities), f.http.urls)
        assertEquals(Services(address, null, null, address, null), f.store.read().services)
        assertEquals(address, f.center.index)
    }

    @Test fun readFailuresKeepTheStoredSettingsAndTheDraft() = withModel { f ->
        val capabilities = "${advertised.index}/v1/node/capabilities"
        val draft = NodeFields(address)
        f.model.edit(draft)

        fun checkFailure(cause: NodeResult.Cause, vararg requests: String) {
            f.http.urls.clear()
            f.model.save()
            runCurrent()
            assertEquals(requests.toList(), f.http.urls)
            assertEquals(NodeSettingsState(draft, result = cause), f.model.state.value)
            assertEquals(old, f.store.read())
            assertEquals(old.fields, f.center.fields.value)
            assertEquals(old.services, f.center.services.value)
        }

        f.http.replies[listUrl] = HttpResult(200, "{}".toByteArray())
        checkFailure(NodeResult.Cause.InvalidList, listUrl)
        f.http.replies[listUrl] = HttpResult(503, byteArrayOf())
        checkFailure(NodeResult.Cause.Connection, listUrl)
        f.http.failures.add(listUrl)
        checkFailure(NodeResult.Cause.Connection, listUrl)
        f.http.failures.clear()
        f.http.replies[listUrl] = list
        f.http.replies[capabilities] = HttpResult(500, byteArrayOf())
        checkFailure(NodeResult.Cause.IndexStatus(500), listUrl, capabilities)
        f.http.failures.add(capabilities)
        checkFailure(NodeResult.Cause.Connection, listUrl, capabilities)
    }

    @Test fun invalidNodeOrOverrideSendsNoRequest() = withModel { f ->
        for (draft in listOf(NodeFields("bad"), NodeFields(address, imageCache = "http://localhost"))) {
            f.model.edit(draft)
            f.model.save()
            runCurrent()
            assertTrue(f.model.state.value.result is NodeResult.Cause.InvalidAddress)
            assertEquals(draft, f.model.state.value.fields)
            assertEquals(old, f.store.read())
            assertTrue(f.http.urls.isEmpty())
        }
    }

    @Test fun resetKeepsTheDefaultsEvenWhenTheReadFails() = withModel { f ->
        val default = defaultNode()
        val url = "$default/.well-known/musicindex.json"
        f.http.failures.add(url)
        f.model.reset()
        runCurrent()
        assertEquals(listOf(url), f.http.urls)
        assertEquals(StoredNode(NodeFields()), f.store.read())
        assertEquals(NodeSettingsState(NodeFields(), result = NodeResult.Cause.Connection), f.model.state.value)
        assertEquals(Services(default, null, null, default, null), f.center.services.value)

        f.http.failures.clear()
        f.http.replies[url] = list
        f.http.replies["${advertised.index}/v1/node/capabilities"] = HttpResult(200, byteArrayOf())
        f.model.reset()
        runCurrent()
        assertEquals(StoredNode(NodeFields(), advertised, now), f.store.read())
        assertEquals(NodeResult.Saved, f.model.state.value.result)
    }

    @Test fun recentReadSkipsStartupRequests() = withModel { f ->
        f.center.refreshAtStart()
        assertTrue(f.http.urls.isEmpty())
        assertEquals(old.services, f.center.services.value)
        assertEquals(old, f.store.read())
    }

    @Test fun startupReadsServicesWhenThePushKeyIsMissing() = withModel(
        old.copy(fields = NodeFields(address), pushKnown = false),
    ) { f ->
        assertFalse(f.store.read().pushKnown)
        val push = "https://push.example"
        f.http.replies[listUrl] = HttpResult(200, """
            {"version":1,"index":"${advertised.index}","push":"$push"}
        """.trimIndent().toByteArray())
        f.http.replies["${advertised.index}/v1/node/capabilities"] = HttpResult(200, byteArrayOf())
        f.center.refreshAtStart()
        assertEquals(push, f.center.services.value.push)
        assertEquals(push, f.values["rainbrook.node.services.push"])
        val count = f.http.urls.size
        f.center.refreshAtStart()
        assertEquals(count, f.http.urls.size)
    }

    @Test fun staleStartupReadKeepsLastGoodBasesOnFailureAndUpdatesThemOnSuccess() {
        val stale = old.copy(fields = NodeFields(address), readAt = now - 24 * 60 * 60 - 1)
        withModel(stale) { f ->
            assertEquals(old.services, f.center.services.value)
            f.http.replies[listUrl] = HttpResult(200, "{}".toByteArray())
            f.center.refreshAtStart()
            assertEquals(listOf(listUrl), f.http.urls)
            assertEquals(stale, f.store.read())
            assertEquals(old.services, f.center.services.value)

            f.http.replies[listUrl] = list
            f.http.replies["${advertised.index}/v1/node/capabilities"] = HttpResult(200, byteArrayOf())
            f.center.refreshAtStart()
            assertEquals(StoredNode(stale.fields, advertised, now), f.store.read())
            assertEquals(advertised, f.center.services.value)
        }
    }

    @Test fun anOverrideReplacesOnlyItsService() = withModel { f ->
        val override = "https://other-index.example"
        val capabilities = "$override/v1/node/capabilities"
        val draft = NodeFields(address, index = override)
        f.http.replies[listUrl] = list
        f.http.replies[capabilities] = HttpResult(200, byteArrayOf())
        f.model.edit(draft)
        f.model.save()
        runCurrent()
        assertEquals(listOf(listUrl, capabilities), f.http.urls)
        assertEquals(StoredNode(draft, advertised.copy(index = override), now), f.store.read())
    }
}
