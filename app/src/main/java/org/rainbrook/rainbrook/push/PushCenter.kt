package org.rainbrook.rainbrook.push

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.unifiedpush.android.connector.FailedReason
import uniffi.musicindex_ffi.*

// Musicindex ADR 0172 R-PUSH-6 item 8 gives the time limit.
private const val PUSH_ANSWER_TIMEOUT_MS = 30_000L

internal data class PushCatalog(
    val base: String?,
    /** False until the app read the services of the node. No target goes to the crate then. */
    val baseKnown: Boolean,
    val showExplicit: Boolean,
    val stations: List<PushFeed>,
    val artists: List<LibraryPushFeed>,
    val artistsKnown: Boolean,
)

internal interface PushSources {
    suspend fun awaitLoaded()
    fun read(): PushCatalog
    val changes: Flow<Unit>
    suspend fun pushArtists(on: Boolean)
}

internal interface PushTime {
    fun elapsedMs(): ULong
    fun unixSeconds(): Long
}

internal enum class PushProblem { SETUP, NO_ANSWER }

internal data class PushState(
    val view: PushView = PushView(false, false, false, emptyList(), false, emptyList()),
    val registration: PushRegistrationState = PushRegistrationState.OFF,
    val maxFeeds: UInt? = null,
    val leftOut: UInt = 0u,
    val isAllowed: Boolean = false,
    val hasPushService: Boolean = false,
    val nodeKnown: Boolean = false,
    val serviceName: String? = null,
    val problem: PushProblem? = null,
) {
    val needsSetup: Boolean get() = problem != null
}

internal class PushCenter(
    private val scope: CoroutineScope,
    private val time: PushTime,
    private val http: PushRequests,
    private val choicesStore: PushTextStore,
    private val registrationStore: PushTextStore,
    private val services: PushServices,
    private val permission: () -> Boolean,
    private val sources: () -> PushSources,
    private val events: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val commands = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val ready = CompletableDeferred<Unit>()
    private var catalog: PushSources? = null
    private lateinit var choices: PushChoices
    private lateinit var registration: PushRegistration
    private var inputs: PushInputs? = null
    private var target: PushTarget? = null
    private var artistsOn: Boolean? = null
    private var hasPushService = false
    private var isAllowed = false
    private var distributor: String? = null
    private var problem: PushProblem? = null
    private var address: DeviceAddress.WebPush? = null
    private var earlyEndpoint: DeviceAddress.WebPush? = null
    private var requestedKey: String? = null
    private var registeredKey: String? = null
    private var hasSetFirstTarget = false
    private var awaitingEndpoint = false
    private var answerWait: Job? = null
    private var keyRead: ULong? = null
    private var wake: Job? = null
    private var wakeEffect: PushRegistrationEffect.WakeAt? = null
    private var pendingSave: PushRegistrationEffect.Save? = null
    private val shown = MutableStateFlow(PushState())
    val state = shown.asStateFlow()
    private val needsChoice = MutableStateFlow(false)
    val needsDistributor = needsChoice.asStateFlow()

    init {
        scope.launch(events) {
            for (command in commands) command()
        }
    }

    private fun enqueue(command: suspend () -> Unit) {
        commands.trySend(command)
    }

    fun opened() = enqueue {
        if (catalog == null) {
            val source = sources()
            source.awaitLoaded()
            val (savedChoices, savedRegistration) = try {
                withContext(io) { choicesStore.read() to registrationStore.read() }
            } catch (_: PushRegistrationReadUnavailable) {
                ready.complete(Unit)
                return@enqueue
            }
            choices = try {
                savedChoices?.let { PushChoices.read(it) } ?: PushChoices()
            } catch (_: PushReadException) {
                PushChoices()
            }
            registration = try {
                savedRegistration?.let { PushRegistration.read(PushPlatform.Android, it) }
                    ?: PushRegistration(PushPlatform.Android)
            } catch (_: PushReadException) {
                PushRegistration(PushPlatform.Android)
            }
            catalog = source
            scope.launch(events) { source.changes.collect { enqueue { reconcile() } } }
        }
        refreshServices()
        clearRequest()
        val info = registration.view()
        val (current, view) = refreshChoices(info.nodeHasPush)
        target = targetFor(current, view, info)
        apply(PushRegistrationEvent.Start(target, time.elapsedMs(), time.unixSeconds()))
        reconcile()
        ready.complete(Unit)
    }

    fun servicesChanged() = updateServices(registerAgain = false)

    fun servicePicked() = updateServices(registerAgain = true)

    private fun updateServices(registerAgain: Boolean) = enqueue {
        if (catalog != null) {
            refreshServices()
            if (registerAgain) clearRequest()
            reconcile()
        }
    }

    private fun refreshServices() {
        hasPushService = services.available()
        isAllowed = hasPushService && permission()
        val saved = if (hasPushService) services.savedDistributor() else null
        if (saved == null || distributor != saved) problem = null
        if (distributor != null && distributor != saved) earlyEndpoint = null
        if (distributor != saved || !isAllowed) clearRequest()
        distributor = saved
    }

    private fun clearRequest() {
        stopAnswerWait()
        address = null
        requestedKey = null
        awaitingEndpoint = false
    }

    private fun stopAnswerWait() {
        answerWait?.cancel()
        answerWait = null
    }

    private fun startAnswerWait() {
        answerWait = scope.launch(events) {
            val wait = coroutineContext.job
            delay(PUSH_ANSWER_TIMEOUT_MS)
            enqueue {
                if (answerWait === wait) {
                    answerWait = null
                    if (problem != PushProblem.SETUP) problem = PushProblem.NO_ANSWER
                    reconcile()
                }
            }
        }
    }

    fun endpoint(value: DeviceAddress.WebPush?) = enqueue {
        when {
            value == null -> {
                stopAnswerWait()
                address = null
                earlyEndpoint = null
                awaitingEndpoint = false
                if (catalog != null) reconcile()
            }
            catalog == null || requestedKey == null -> earlyEndpoint = value
            requestedKey == registeredKey -> {
                stopAnswerWait()
                address = value
                problem = null
                earlyEndpoint = null
                awaitingEndpoint = false
                reconcile()
            }
        }
    }

    fun registrationFailed(reason: FailedReason) = enqueue {
        if (!awaitingEndpoint) return@enqueue
        stopAnswerWait()
        awaitingEndpoint = false
        when (reason) {
            FailedReason.NETWORK, FailedReason.INTERNAL_ERROR -> {
                if (problem == PushProblem.NO_ANSWER) problem = null
            }
            FailedReason.ACTION_REQUIRED, FailedReason.VAPID_REQUIRED -> {
                address = null
                problem = PushProblem.SETUP
                earlyEndpoint = null
            }
        }
        reconcile()
    }

    fun unregistered() = enqueue {
        clearRequest()
        problem = null
        earlyEndpoint = null
        if (catalog != null) {
            refreshServices()
            reconcile()
        }
    }

    fun code(message: PushMessage.Code) = enqueue {
        if (catalog != null) {
            apply(PushRegistrationEvent.Code(message.id, message.code, time.elapsedMs(), time.unixSeconds()))
            reconcile()
        }
    }

    suspend fun setBell(feedGuid: String, on: Boolean, group: MediumGroup, title: String): Boolean =
        set(on, PushEvent.SetBell(feedGuid, on, group, title))

    /** Clears the stored choice. The two switches then control the show again (musicindex ADR 0172 R-PUSH-11 item 8). */
    suspend fun removeBell(feedGuid: String): Boolean = set(false, PushEvent.RemoveBell(feedGuid))

    suspend fun setStations(on: Boolean): Boolean = set(on, PushEvent.SetStations(on))
    suspend fun setArtists(on: Boolean): Boolean = set(on, PushEvent.SetArtists(on))

    private suspend fun <T> query(command: suspend () -> T): T {
        val result = CompletableDeferred<T>()
        commands.send { result.complete(command()) }
        return result.await()
    }

    private suspend fun set(on: Boolean, event: PushEvent): Boolean = query { applyChoice(on, event) }

    private suspend fun applyChoice(on: Boolean, event: PushEvent): Boolean {
        if (catalog == null) return false
        refreshServices()
        reconcile()
        val state = shown.value
        if (on && (!state.nodeKnown || !state.view.nodeHasPush || !isAllowed)) return false
        val saved = choices.toJson()
        if (!choices.update(event)) return false
        val json = choices.toJson()
        val written = try {
            withContext(io) { choicesStore.write(json) }
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            choices.close()
            choices = PushChoices.read(saved)
            inputs = null
            false
        }
        reconcile()
        return written
    }

    suspend fun bell(feedGuid: String): Boolean? = query {
        if (shown.value.nodeKnown) choices.bell(feedGuid) else null
    }

    suspend fun awaitOpen() = ready.await()

    suspend fun group(feedGuid: String): MediumGroup? {
        awaitOpen()
        return query { if (catalog != null) choices.group(feedGuid) else null }
    }

    private suspend fun refreshChoices(nodeHasPush: Boolean): Pair<PushCatalog, PushView> {
        val source = checkNotNull(catalog)
        while (true) {
            val current = source.read()
            val nextInputs = PushInputs(nodeHasPush, isAllowed, current.showExplicit,
                current.stations, current.artists, current.artistsKnown)
            if (inputs != nextInputs) {
                choices.update(PushEvent.Inputs(nextInputs))
                inputs = nextInputs
            }
            val view = choices.view()
            if (artistsOn == view.artistsOn) return current to view
            source.pushArtists(view.artistsOn)
            artistsOn = view.artistsOn
        }
    }

    private fun targetFor(current: PushCatalog, view: PushView, info: PushRegistrationView): PushTarget? {
        if (!current.baseKnown) return null
        val activeAddress = address.takeIf {
            current.base == target?.base && keyRead == null && requestedKey == info.vapidKey
        }
        return PushTarget(current.base, activeAddress, view.notifiedFeeds.map { it.feedGuid }, view.feedsKnown)
    }

    private suspend fun reconcile() {
        while (true) {
            val info = registration.view()
            if (!hasSetFirstTarget && target != null) {
                hasSetFirstTarget = true
                registeredKey = info.vapidKey
                if (registeredKey == null) earlyEndpoint = null
            }
            val (current, view) = refreshChoices(info.nodeHasPush)
            val nextTarget = targetFor(current, view, info)
            if (nextTarget != null && target != nextTarget) {
                if (target?.base != nextTarget.base) clearRequest()
                target = nextTarget
                apply(PushRegistrationEvent.Target(nextTarget, time.elapsedMs(), time.unixSeconds()))
                continue
            }
            val hasFeeds = view.notifiedFeeds.isNotEmpty()
            if (view.feedsKnown && !hasFeeds) {
                stopAnswerWait()
                problem = null
                requestedKey = null
                awaitingEndpoint = false
            }
            val key = info.vapidKey
            val service = distributor
            if (target != null && hasFeeds && service != null && key != null &&
                keyRead == null && requestedKey != key) {
                stopAnswerWait()
                address = earlyEndpoint.takeIf { registeredKey == key }
                if (address != null) problem = null
                earlyEndpoint = null
                requestedKey = key
                awaitingEndpoint = services.register(key)
                if (awaitingEndpoint) {
                    registeredKey = key
                    if (address == null && !services.isEmbedded(service)) startAnswerWait()
                }
                continue
            }
            shown.value = PushState(view, info.state, info.maxFeeds, info.leftOut, isAllowed, hasPushService,
                current.baseKnown, service?.let(services::distributorName), problem)
            needsChoice.value = hasFeeds && distributor == null
            return
        }
    }

    private suspend fun savePending(): Boolean {
        val save = pendingSave ?: return true
        return try {
            withContext(io) { registrationStore.write(save.json) }
            pendingSave = null
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun apply(event: PushRegistrationEvent) {
        var saveFailed = false
        for (effect in registration.update(event)) {
            when (effect) {
                is PushRegistrationEffect.Save -> {
                    pendingSave = effect
                    saveFailed = !savePending()
                }
                is PushRegistrationEffect.WakeAt -> {
                    wake?.cancel()
                    wakeEffect = effect
                    wake = scope.launch(events) {
                        val now = time.elapsedMs()
                        delay((effect.atMs - minOf(effect.atMs, now)).coerceAtMost(Long.MAX_VALUE.toULong()).toLong())
                        enqueue {
                            if (wakeEffect === effect) {
                                wakeEffect = null
                                apply(PushRegistrationEvent.Clock(time.elapsedMs(), time.unixSeconds()))
                                reconcile()
                            }
                        }
                    }
                }
                is PushRegistrationEffect.Send -> {
                    if (effect.method == PushMethod.GET) keyRead = effect.request
                    if (saveFailed || !savePending()) {
                        enqueue { response(effect.request, null) }
                    } else {
                        scope.launch(events) {
                            val reply = if (catalog?.read()?.baseKnown == true) http.send(effect) else null
                            enqueue { response(effect.request, reply) }
                        }
                    }
                }
            }
        }
    }

    private suspend fun response(request: ULong, reply: PushReply?) {
        if (keyRead == request) keyRead = null
        val now = time.elapsedMs()
        val seconds = time.unixSeconds()
        apply(if (reply == null) PushRegistrationEvent.NetworkFailed(request, now, seconds)
            else PushRegistrationEvent.Response(request, reply.status, reply.retryAfter, reply.body, now, seconds))
        reconcile()
    }
}
