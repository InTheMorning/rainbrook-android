package org.rainbrook.rainbrook.push

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.unifiedpush.android.connector.FailedReason
import uniffi.musicindex_ffi.*

@OptIn(ExperimentalCoroutinesApi::class)
class PushCenterTest {
    private val base = "https://one.example/push"
    private val second = "https://two.example/push"
    private val endpoint = DeviceAddress.WebPush("https://push.example/device", "key", "auth")
    private val newEndpoint = endpoint.copy(endpoint = "https://push.example/new-device")
    private val code = PushMessage.Code("id", "code")

    private class Store(var text: String? = null, private val writes: MutableList<String>? = null) : PushTextStore {
        var fail = false
        var failNextRead = false
        var reads = 0
        override fun read(): String? {
            reads++
            if (failNextRead) {
                failNextRead = false
                throw PushRegistrationReadUnavailable()
            }
            return text
        }
        override fun write(text: String?) {
            if (fail) {
                writes?.add("save failed")
                throw IOException()
            }
            this.text = text
            writes?.add("save")
        }
    }

    private inner class Fixture(
        val scope: TestScope,
        storedChoices: String? = null,
        storedRegistration: String? = null,
    ) {
        private val dispatcher = StandardTestDispatcher(scope.testScheduler)
        val log = mutableListOf<String>()
        val requests = mutableListOf<PushRegistrationEffect.Send>()
        val choices = Store(storedChoices)
        val registration = Store(storedRegistration, log)
        val registrationId: String
            get() = JSONObject(requireNotNull(registration.text)).getJSONObject("registration").getString("id")
        val loaded = CompletableDeferred<Unit>()
        val catalog = MutableStateFlow(PushCatalog(base, true, false, emptyList(), emptyList(), true))
        val artists = mutableListOf<Boolean>()
        var allowed = true
        var available = true
        var distributor: String? = "distributor"
        var acceptsRegistration = true
        var embedded = false
        var vapidKey = "test-key"
        var limit = 1
        val registrations = mutableListOf<String>()
        var handler: ((PushRegistrationEffect.Send) -> PushReply?)? = null
        val center = PushCenter(scope.backgroundScope, object : PushTime {
            override fun elapsedMs() = scope.testScheduler.currentTime.toULong()
            override fun unixSeconds() = 1_800_000_000 + scope.testScheduler.currentTime / 1000
        }, PushRequests { request ->
            requests += request
            log += request.method.name
            handler?.invoke(request) ?: when {
                request.method == PushMethod.GET -> reply(200, """{"vapid_key":"$vapidKey","max_feeds":$limit}""")
                request.url.endsWith("/confirm") -> reply(204)
                request.method == PushMethod.POST -> reply(201, """{"id":"id","secret":"test-secret"}""")
                request.method == PushMethod.DELETE -> reply(204)
                else -> reply(200, """{"confirm":false}""")
            }
        }, choices, registration, object : PushServices {
            override fun available() = available
            override fun savedDistributor() = distributor
            override fun distributorName(id: String) = "Name of $id"
            override fun isEmbedded(id: String) = embedded
            override fun register(vapidKey: String): Boolean {
                registrations += vapidKey
                return acceptsRegistration
            }
        }, { allowed }, {
            object : PushSources {
                override suspend fun awaitLoaded() = loaded.await()
                override fun read() = catalog.value
                override val changes = catalog.map { Unit }
                override suspend fun pushArtists(on: Boolean) { artists += on }
            }
        }, dispatcher, dispatcher)

        fun open() {
            loaded.complete(Unit)
            center.opened()
            scope.runCurrent()
        }

        fun bell(guid: String = "show") {
            scope.launch { center.setBell(guid, true, MediumGroup.PODCAST, guid) }
            scope.runCurrent()
        }

        fun confirm() {
            center.endpoint(endpoint)
            scope.runCurrent()
            center.code(code)
            scope.runCurrent()
            assertEquals(PushRegistrationState.ON, center.state.value.registration)
        }

        fun register() {
            open()
            bell()
            confirm()
        }

        fun restored(): Fixture {
            register()
            return Fixture(scope, choices.text, registration.text)
        }

        fun assertUpdatedEndpoint() {
            assertEquals(listOf(PushMethod.PUT), requests.map { it.method })
            val address = JSONObject(requests.single().body!!).getJSONObject("address")
            assertEquals(newEndpoint.endpoint, address.getString("endpoint"))
        }
    }

    @Test fun bellNeedsPermissionAndStoresTheFeedTitle() = runTest {
        val f = Fixture(this)
        f.allowed = false
        f.open()
        assertFalse(f.center.setBell("show", true, MediumGroup.PODCAST, "Feed title"))
        assertEquals(emptyList<PushBell>(), f.center.state.value.view.bells)
        f.allowed = true
        assertTrue(f.center.setBell("show", true, MediumGroup.PODCAST, "Feed title"))
        val bell = PushBell("show", MediumGroup.PODCAST, "Feed title")
        assertEquals(listOf(bell), f.center.state.value.view.bells)
        assertEquals(true, f.center.bell("show"))
        f.allowed = false
        assertTrue(f.center.removeBell(bell.feedGuid))
        assertEquals(emptyList<PushBell>(), f.center.state.value.view.bells)
    }

    @Test fun aRemovedBellFollowsTheSwitchAgain() = runTest {
        val f = Fixture(this)
        f.catalog.value = f.catalog.value.copy(stations = listOf(PushFeed("station", MediumGroup.MUSIC)))
        f.open()
        assertTrue(f.center.setStations(true))
        assertTrue(f.center.setBell("station", true, MediumGroup.MUSIC, "Station"))
        assertTrue(f.center.removeBell("station"))
        assertEquals(emptyList<PushBell>(), f.center.state.value.view.bells)
        assertEquals(true, f.center.bell("station"))
    }

    @Test fun failedChoiceSaveRestoresTheBellAndAllowsARetry() = runTest {
        val f = Fixture(this)
        f.open()
        f.choices.fail = true
        assertFalse(f.center.setBell("show", true, MediumGroup.PODCAST, "Feed title"))
        assertEquals(false, f.center.bell("show"))
        f.choices.fail = false
        assertTrue(f.center.setBell("show", true, MediumGroup.PODCAST, "Feed title"))
    }

    @Test fun waitsForTheFirstOpenAndLibraryLoad() = runTest {
        val f = Fixture(this, """{"stations":true}""")
        f.center.code(code)
        runCurrent()
        assertEquals(0, f.registration.reads)
        assertTrue(f.artists.isEmpty())
        assertTrue(f.requests.isEmpty())
        f.center.opened()
        runCurrent()
        assertEquals(0, f.choices.reads)
        assertFalse(f.center.state.value.view.feedsKnown)
        assertTrue(f.requests.isEmpty())

        f.catalog.value = f.catalog.value.copy(stations = listOf(PushFeed("station", MediumGroup.MUSIC)))
        f.loaded.complete(Unit)
        runCurrent()
        assertTrue(f.center.state.value.view.stationsOn)
        assertEquals(listOf(PushMethod.GET), f.requests.map { it.method })
        assertEquals(listOf("test-key"), f.registrations)
    }

    @Test fun bellRegistersAndConfirmsAfterEachSave() = runTest {
        val f = Fixture(this)
        f.open()
        f.bell()
        assertEquals(PushRegistrationState.NEEDS_ADDRESS, f.center.state.value.registration)
        assertEquals(true, f.center.bell("show"))
        assertEquals(MediumGroup.PODCAST, f.center.group("show"))
        assertEquals(listOf("test-key"), f.registrations)
        f.confirm()
        assertEquals(listOf("GET", "save", "POST", "save", "POST", "save"), f.log)
        assertEquals("test-secret", f.requests.last().bearer)
        assertEquals("code", JSONObject(f.requests.last().body!!).getString("code"))
        f.center.opened()
        runCurrent()
        assertEquals(listOf("test-key", "test-key"), f.registrations)
    }

    @Test fun openWithAKnownBaseKeepsTheStoredRegistration() = runTest {
        val first = Fixture(this)
        first.register()
        val restored = Fixture(this, first.choices.text, first.registration.text)

        restored.open()
        assertEquals(listOf("test-key"), restored.registrations)
        restored.center.endpoint(endpoint)
        runCurrent()

        assertEquals(PushRegistrationState.ON, restored.center.state.value.registration)
        assertEquals(first.registrationId, restored.registrationId)
        assertFalse(restored.requests.any { it.method == PushMethod.DELETE })
    }

    @Test fun endpointBeforeFirstOpenUpdatesTheRestoredRegistration() = runTest {
        val f = Fixture(this).restored()
        f.center.endpoint(newEndpoint)
        runCurrent()

        f.open()

        assertEquals(listOf("test-key"), f.registrations)
        f.assertUpdatedEndpoint()
    }

    @Test fun earlyEndpointAppliesWhenRegisterReturnsFalse() = runTest {
        val f = Fixture(this).restored()
        f.acceptsRegistration = false
        f.center.endpoint(newEndpoint)
        runCurrent()

        f.open()

        assertEquals(listOf("test-key"), f.registrations)
        f.assertUpdatedEndpoint()
    }

    @Test fun earlyEndpointDoesNotApplyAfterTheNodeChangesItsKey() = runTest {
        val f = Fixture(this).restored()
        advanceTimeBy(86_401_000)
        f.vapidKey = "new-key"
        f.center.endpoint(newEndpoint)
        runCurrent()

        f.open()

        assertEquals(listOf("new-key"), f.registrations)
        assertEquals(listOf(PushMethod.GET), f.requests.map { it.method })
        assertEquals(PushRegistrationState.NEEDS_ADDRESS, f.center.state.value.registration)
        f.requests.clear()
        f.center.endpoint(newEndpoint)
        runCurrent()
        f.assertUpdatedEndpoint()
    }

    @Test fun endpointWhileTheNodeBaseIsUnknownAppliesWhenTheBaseIsKnown() = runTest {
        val f = Fixture(this).restored()
        val known = f.catalog.value
        f.catalog.value = known.copy(base = null, baseKnown = false)
        f.open()
        f.center.endpoint(newEndpoint)
        runCurrent()
        assertTrue(f.requests.isEmpty())

        f.catalog.value = known
        runCurrent()

        assertEquals(listOf("test-key"), f.registrations)
        f.assertUpdatedEndpoint()
    }

    @Test fun unregisteredDropsAnEarlyEndpoint() = runTest {
        val f = Fixture(this).restored()
        f.center.endpoint(newEndpoint)
        f.center.unregistered()
        runCurrent()

        f.open()

        assertTrue(f.requests.isEmpty())
        assertEquals(PushRegistrationState.NEEDS_ADDRESS, f.center.state.value.registration)
    }

    @Test fun changedDistributorDropsAnEarlyEndpoint() = runTest {
        val f = Fixture(this).restored()
        val known = f.catalog.value
        f.catalog.value = known.copy(base = null, baseKnown = false)
        f.open()
        f.center.endpoint(newEndpoint)
        f.distributor = "another-distributor"
        f.center.servicesChanged()
        runCurrent()

        f.catalog.value = known
        runCurrent()

        assertEquals(listOf("test-key"), f.registrations)
        assertTrue(f.requests.isEmpty())
        assertEquals(PushRegistrationState.NEEDS_ADDRESS, f.center.state.value.registration)
    }

    @Test fun networkErrorKeepsTheEarlyEndpointUntilTheNextOpen() = runTest {
        checkTemporaryRegistrationFailure(FailedReason.NETWORK)
    }

    @Test fun internalErrorKeepsTheEarlyEndpointUntilTheNextOpen() = runTest {
        checkTemporaryRegistrationFailure(FailedReason.INTERNAL_ERROR)
    }

    private fun TestScope.checkTemporaryRegistrationFailure(reason: FailedReason) {
        val f = Fixture(this).restored()
        f.center.endpoint(newEndpoint)
        f.open()

        f.center.registrationFailed(reason)
        advanceTimeBy(3_600_000)
        runCurrent()

        assertEquals(listOf("test-key"), f.registrations)
        assertEquals(PushRegistrationState.ON, f.center.state.value.registration)
        assertFalse(f.center.state.value.needsSetup)
        f.assertUpdatedEndpoint()
        f.open()
        assertEquals(listOf("test-key", "test-key"), f.registrations)
    }

    @Test fun actionRequiredClearsTheEarlyEndpoint() = runTest {
        checkRequiredRegistrationFailure(FailedReason.ACTION_REQUIRED)
    }

    @Test fun vapidRequiredClearsTheEarlyEndpoint() = runTest {
        checkRequiredRegistrationFailure(FailedReason.VAPID_REQUIRED)
    }

    private fun TestScope.checkRequiredRegistrationFailure(reason: FailedReason) {
        val f = Fixture(this).restored()
        f.center.endpoint(newEndpoint)
        f.open()
        f.assertUpdatedEndpoint()
        assertEquals(PushRegistrationState.ON, f.center.state.value.registration)

        f.center.registrationFailed(reason)
        runCurrent()

        assertEquals(listOf("test-key"), f.registrations)
        assertEquals(PushRegistrationState.NEEDS_ADDRESS, f.center.state.value.registration)
        assertTrue(f.center.state.value.needsSetup)
        f.open()
        assertEquals(listOf("test-key", "test-key"), f.registrations)
        assertTrue(f.center.state.value.needsSetup)
        f.center.endpoint(newEndpoint)
        runCurrent()
        assertFalse(f.center.state.value.needsSetup)
    }

    @Test fun endpointClearsSetupWithoutAnotherRegistration() = runTest {
        val f = Fixture(this)
        f.open()
        f.bell()
        f.center.registrationFailed(FailedReason.ACTION_REQUIRED)
        runCurrent()
        assertTrue(f.center.state.value.needsSetup)

        f.center.endpoint(endpoint)
        runCurrent()
        assertFalse(f.center.state.value.needsSetup)
        assertEquals(listOf("test-key"), f.registrations)
    }

    @Test fun selectingAPushServiceRequestsAnotherEndpoint() = runTest {
        val f = Fixture(this)
        f.open()
        f.bell()
        f.center.registrationFailed(FailedReason.ACTION_REQUIRED)
        runCurrent()
        assertTrue(f.center.state.value.needsSetup)
        assertEquals("Name of distributor", f.center.state.value.serviceName)

        f.center.servicePicked()
        runCurrent()
        assertEquals(listOf("test-key", "test-key"), f.registrations)
        assertTrue(f.center.state.value.needsSetup)

        f.center.registrationFailed(FailedReason.INTERNAL_ERROR)
        runCurrent()
        assertTrue(f.center.state.value.needsSetup)

        f.distributor = "other"
        f.center.servicePicked()
        runCurrent()
        assertEquals(listOf("test-key", "test-key", "test-key"), f.registrations)
        assertEquals("Name of other", f.center.state.value.serviceName)
        assertFalse(f.center.state.value.needsSetup)
    }

    @Test fun turningOffTheLastBellClearsSetupAndTheNextBellRegisters() = runTest {
        val f = Fixture(this)
        f.open()
        f.bell()
        f.center.registrationFailed(FailedReason.VAPID_REQUIRED)
        runCurrent()
        assertTrue(f.center.state.value.needsSetup)

        assertTrue(f.center.setBell("show", false, MediumGroup.PODCAST, "show"))
        assertFalse(f.center.state.value.needsSetup)
        f.bell()
        assertEquals(listOf("test-key", "test-key"), f.registrations)
    }

    @Test fun noAnswerAppearsAtThirtySeconds() = runTest {
        val f = Fixture(this)
        f.open()
        f.bell()

        advanceTimeBy(29_999)
        runCurrent()
        assertNull(f.center.state.value.problem)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(PushProblem.NO_ANSWER, f.center.state.value.problem)
    }

    @Test fun anEndpointClearsTheWaitAndTheProblem() = runTest {
        val f = Fixture(this)
        f.open()
        f.bell()
        advanceTimeBy(20_000)
        f.center.endpoint(endpoint)
        runCurrent()
        advanceTimeBy(30_000)
        runCurrent()
        assertNull(f.center.state.value.problem)

        f.open()
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(PushProblem.NO_ANSWER, f.center.state.value.problem)
        f.open()
        assertEquals(PushProblem.NO_ANSWER, f.center.state.value.problem)
        f.center.endpoint(endpoint)
        runCurrent()
        assertNull(f.center.state.value.problem)

        f.open()
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(PushProblem.NO_ANSWER, f.center.state.value.problem)
        f.center.endpoint(endpoint)
        runCurrent()
        assertNull(f.center.state.value.problem)
    }

    @Test fun registrationErrorsStopTheWaitAndReplaceNoAnswer() = runTest {
        for (reason in FailedReason.entries) {
            val expected = when (reason) {
                FailedReason.ACTION_REQUIRED, FailedReason.VAPID_REQUIRED -> PushProblem.SETUP
                FailedReason.NETWORK, FailedReason.INTERNAL_ERROR -> null
            }
            for (beforeLimit in listOf(true, false)) {
                val f = Fixture(this)
                f.open()
                f.bell()
                advanceTimeBy(if (beforeLimit) 20_000 else 30_000)
                runCurrent()
                assertEquals(reason.name, if (beforeLimit) null else PushProblem.NO_ANSWER, f.center.state.value.problem)

                f.center.registrationFailed(reason)
                runCurrent()
                assertEquals(reason.name, expected, f.center.state.value.problem)
                advanceTimeBy(30_000)
                runCurrent()
                assertEquals(reason.name, expected, f.center.state.value.problem)
            }
        }
    }

    @Test fun pickingADistributorRestartsTheWait() = runTest {
        val f = Fixture(this)
        f.open()
        f.bell()
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(PushProblem.NO_ANSWER, f.center.state.value.problem)

        f.center.servicePicked()
        runCurrent()
        assertEquals(PushProblem.NO_ANSWER, f.center.state.value.problem)
        f.center.registrationFailed(FailedReason.NETWORK)
        runCurrent()
        assertNull(f.center.state.value.problem)

        f.center.servicePicked()
        runCurrent()
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(PushProblem.NO_ANSWER, f.center.state.value.problem)
        f.distributor = "other"
        f.center.servicePicked()
        runCurrent()
        assertNull(f.center.state.value.problem)
        assertEquals(List(4) { "test-key" }, f.registrations)
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(PushProblem.NO_ANSWER, f.center.state.value.problem)
    }

    @Test fun turningOffTheLastBellStopsTheWaitAndClearsNoAnswer() = runTest {
        val f = Fixture(this)
        f.open()
        for (beforeLimit in listOf(true, false)) {
            f.bell()
            advanceTimeBy(if (beforeLimit) 20_000 else 30_000)
            runCurrent()
            assertEquals(if (beforeLimit) null else PushProblem.NO_ANSWER, f.center.state.value.problem)

            assertTrue(f.center.setBell("show", false, MediumGroup.PODCAST, "show"))
            assertNull(f.center.state.value.problem)
            advanceTimeBy(30_000)
            runCurrent()
            assertNull(f.center.state.value.problem)
        }
    }

    @Test fun reopeningRestartsTheWait() = runTest {
        val f = Fixture(this)
        f.open()
        f.bell()
        advanceTimeBy(20_000)
        f.open()
        advanceTimeBy(10_000)
        runCurrent()
        assertNull(f.center.state.value.problem)
        advanceTimeBy(20_000)
        runCurrent()
        assertEquals(PushProblem.NO_ANSWER, f.center.state.value.problem)
    }

    @Test fun noAnswerKeepsAnExistingSetupProblem() = runTest {
        val f = Fixture(this)
        f.open()
        f.bell()
        f.center.registrationFailed(FailedReason.ACTION_REQUIRED)
        runCurrent()
        f.open()
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(PushProblem.SETUP, f.center.state.value.problem)
    }

    @Test fun theEmbeddedDistributorHasNoAnswerLimit() = runTest {
        val f = Fixture(this)
        f.embedded = true
        f.open()
        f.bell()
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(listOf("test-key"), f.registrations)
        assertNull(f.center.state.value.problem)
    }

    @Test fun aRegistrationThatReturnsFalseHasNoAnswerLimit() = runTest {
        val f = Fixture(this)
        f.acceptsRegistration = false
        f.open()
        f.bell()
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(listOf("test-key"), f.registrations)
        assertNull(f.center.state.value.problem)
    }

    @Test fun registrationErrorAfterAnEndpointChangesNothing() = runTest {
        val f = Fixture(this).restored()
        f.open()
        f.center.endpoint(newEndpoint)
        runCurrent()
        f.assertUpdatedEndpoint()
        val state = f.center.state.value
        assertEquals(PushRegistrationState.ON, state.registration)
        assertFalse(state.needsSetup)

        f.center.registrationFailed(FailedReason.ACTION_REQUIRED)
        runCurrent()

        assertEquals(state, f.center.state.value)
        assertEquals(listOf("test-key"), f.registrations)
        f.assertUpdatedEndpoint()
    }

    @Test fun registrationErrorWithoutAnOpenRequestKeepsTheEarlyEndpoint() = runTest {
        val f = Fixture(this).restored()
        f.acceptsRegistration = false
        f.center.endpoint(newEndpoint)
        f.open()
        f.center.registrationFailed(FailedReason.ACTION_REQUIRED)
        runCurrent()

        assertEquals(PushRegistrationState.ON, f.center.state.value.registration)
        f.assertUpdatedEndpoint()
    }

    @Test fun openWithAnUnknownBaseWaitsForTheStoredBase() = runTest {
        val first = Fixture(this)
        first.register()
        val restored = Fixture(this, first.choices.text, first.registration.text)
        restored.catalog.value = restored.catalog.value.copy(base = null, baseKnown = false)

        restored.open()
        assertTrue(restored.requests.isEmpty())
        assertTrue(restored.registrations.isEmpty())
        restored.catalog.value = restored.catalog.value.copy(base = base, baseKnown = true)
        runCurrent()
        assertEquals(listOf("test-key"), restored.registrations)
        restored.catalog.value = restored.catalog.value.copy(base = null, baseKnown = false)
        restored.open()
        assertTrue(restored.requests.isEmpty())
        assertEquals(listOf("test-key"), restored.registrations)
        restored.catalog.value = restored.catalog.value.copy(base = base, baseKnown = true)
        runCurrent()
        assertEquals(listOf("test-key", "test-key"), restored.registrations)
        restored.center.endpoint(endpoint)
        runCurrent()

        assertEquals(PushRegistrationState.ON, restored.center.state.value.registration)
        assertEquals(first.registrationId, restored.registrationId)
        assertFalse(restored.requests.any { it.method == PushMethod.DELETE })
    }

    @Test fun openWithoutPermissionDoesNotRetryARegistrationWrite() = runTest {
        val f = Fixture(this)
        f.handler = { if (it.method == PushMethod.POST) reply(500) else null }
        f.open()
        f.bell()
        f.center.endpoint(endpoint)
        runCurrent()
        assertEquals(listOf(PushMethod.GET, PushMethod.POST), f.requests.map { it.method })
        f.requests.clear()

        f.allowed = false
        f.open()

        assertFalse(f.requests.any { it.method == PushMethod.POST || it.method == PushMethod.PUT })
    }

    @Test fun codeSendsNoRequestWhileTheNodeBaseIsUnknown() = runTest {
        val first = Fixture(this)
        first.open()
        first.bell()
        first.center.endpoint(endpoint)
        runCurrent()
        val restored = Fixture(this, first.choices.text, first.registration.text)
        restored.open()
        assertTrue(restored.requests.isEmpty())

        restored.catalog.value = restored.catalog.value.copy(base = null, baseKnown = false)
        restored.center.code(code)
        runCurrent()
        assertTrue(restored.requests.isEmpty())
        assertEquals(first.registrationId, restored.registrationId)

        restored.catalog.value = restored.catalog.value.copy(base = base, baseKnown = true)
        restored.open()
        assertTrue(restored.requests.single().url.endsWith("/confirm"))
    }

    @Test fun temporaryReadFailureReleasesTheTapAndRetriesOnTheNextOpen() = runTest {
        val first = Fixture(this)
        first.register()
        val restored = Fixture(this, first.choices.text, first.registration.text)
        restored.registration.failNextRead = true
        val group = async { withTimeout(1_000) { restored.center.group("show") } }
        restored.open()
        assertNull(group.await())
        assertNull(restored.center.bell("show"))
        assertTrue(restored.requests.isEmpty())
        assertTrue(restored.registrations.isEmpty())
        assertEquals(first.registration.text, restored.registration.text)

        restored.open()
        assertEquals(2, restored.registration.reads)
        assertEquals(MediumGroup.PODCAST, restored.center.group("show"))
        assertEquals(listOf("test-key"), restored.registrations)
        assertEquals(first.registrationId, restored.registrationId)
    }

    @Test fun unregistrationReadsServicesAndRequestsAnEndpointAgain() = runTest {
        val f = Fixture(this)
        f.register()
        f.center.unregistered()
        runCurrent()
        assertEquals(listOf("test-key", "test-key"), f.registrations)

        f.distributor = null
        f.center.unregistered()
        runCurrent()
        assertTrue(f.center.needsDistributor.value)
        assertEquals(2, f.registrations.size)
    }

    @Test fun openWithAnUnknownBaseResendsTheSameTargetWhenTheBaseBecomesKnown() = runTest {
        val f = Fixture(this)
        f.handler = { if (f.requests.size == 1) reply(500) else null }
        f.open()
        f.bell()
        assertEquals(listOf(PushMethod.GET), f.requests.map { it.method })

        f.catalog.value = f.catalog.value.copy(base = null, baseKnown = false)
        f.open()
        assertEquals(1, f.requests.size)
        f.catalog.value = f.catalog.value.copy(base = base, baseKnown = true)
        runCurrent()

        assertEquals(listOf(PushMethod.GET, PushMethod.GET), f.requests.map { it.method })
        assertEquals(listOf("test-key"), f.registrations)
    }

    @Test fun failedSaveStopsConfirmUntilTheTextIsStored() = runTest {
        val f = Fixture(this)
        f.open()
        f.bell()
        f.center.endpoint(endpoint)
        f.center.code(code)
        f.registration.fail = true
        runCurrent()
        assertEquals(listOf("GET", "save", "POST", "save failed"), f.log)
        f.registration.fail = false
        f.center.opened()
        runCurrent()
        assertEquals(listOf("save", "POST", "save"), f.log.takeLast(3))
        assertTrue(f.requests.last().url.endsWith("/confirm"))
        f.center.endpoint(endpoint)
        runCurrent()
        assertEquals(PushRegistrationState.ON, f.center.state.value.registration)
    }

    @Test fun lostPermissionOrServiceDeletesAndKeepsTheChoice() = runTest {
        for (permissionLost in listOf(true, false)) {
            val f = Fixture(this)
            f.register()
            val stored = f.choices.text
            f.allowed = !permissionLost
            f.available = permissionLost
            f.center.opened()
            runCurrent()
            assertFalse(f.center.state.value.isAllowed)
            assertEquals(permissionLost, f.center.state.value.hasPushService)
            assertEquals(PushMethod.DELETE, f.requests.last().method)
            assertTrue(f.center.state.value.view.notifiedFeeds.isEmpty())
            assertEquals(stored, f.choices.text)
            assertFalse(f.center.setStations(true))
            runCurrent()
            assertEquals(stored, f.choices.text)
        }
    }

    @Test fun nodeChangeDeletesBeforeItRegistersWithANewAddress() = runTest {
        val f = Fixture(this)
        f.register()
        f.catalog.value = f.catalog.value.copy(base = second)
        runCurrent()
        assertEquals(listOf(PushMethod.DELETE, PushMethod.GET), f.requests.takeLast(2).map { it.method })
        assertTrue(f.requests[f.requests.lastIndex - 1].url.startsWith(base))
        assertTrue(f.requests.last().url.startsWith(second))
        f.confirm()
        assertEquals(PushMethod.POST, f.requests.last().method)
        assertTrue(f.requests.last().url.startsWith(second))
    }

    @Test fun unreadServicesOfTheNodeAreNotAMissingPushSender() = runTest {
        val f = Fixture(this)
        f.register()
        val stored = f.registration.text
        val count = f.requests.size
        f.catalog.value = f.catalog.value.copy(base = null, baseKnown = false)
        runCurrent()
        assertEquals(count, f.requests.size)
        assertEquals(stored, f.registration.text)
        f.catalog.value = f.catalog.value.copy(baseKnown = true)
        runCurrent()
        assertEquals(PushMethod.DELETE, f.requests.last().method)
    }

    @Test fun feedLimitAndDistributorChoiceReachTheState() = runTest {
        val f = Fixture(this)
        f.distributor = null
        f.open()
        f.bell()
        f.bell("another")
        assertTrue(f.center.needsDistributor.value)
        assertTrue(f.registrations.isEmpty())
        assertEquals(1u, f.center.state.value.maxFeeds)
        assertEquals(1u, f.center.state.value.leftOut)
        f.distributor = "selected"
        f.center.servicesChanged()
        runCurrent()
        assertFalse(f.center.needsDistributor.value)
        assertEquals(listOf("test-key"), f.registrations)
    }

    @Test fun clockRetriesAfterTheServerWait() = runTest {
        val f = Fixture(this)
        f.handler = { if (f.requests.size == 1) PushReply(429u, "2", byteArrayOf()) else null }
        f.open()
        f.bell()
        advanceTimeBy(1_999)
        runCurrent()
        assertEquals(1, f.requests.size)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(2, f.requests.size)
        assertEquals(listOf("test-key"), f.registrations)
    }

    private fun reply(status: Int, body: String = "") = PushReply(status.toUShort(), null, body.toByteArray())
}
