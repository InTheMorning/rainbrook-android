package org.rainbrook.rainbrook.boost

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.search.EpisodeSongsBinding
import org.rainbrook.rainbrook.search.ListHttp
import org.rainbrook.rainbrook.search.ListRunner
import uniffi.musicindex_ffi.*

/**
 * The songs of the queue item for the screens (Rainbrook ADR 0035 §The songs of an episode). The binding gives each
 * value. [title] is the button text before each song.
 */
data class EpisodeSongList(
    val rows: List<EpisodeSongRow> = emptyList(),
    val currentIndex: Int? = null,
    val buttonText: String = "",
    val title: String = "",
    val marks: List<Double> = emptyList(),
    val showingSong: Boolean = false,
)

/** The songs of one episode for the player. The player holds them while the episode is the current queue item. */
interface EpisodePlayerSongs {
    val ranges: List<EpisodeSongRange>
    fun shownSong(position: Double): EpisodeSongDisplay?
    fun previous(position: Double): Double
    fun next(position: Double, duration: Double?): Double?
    fun songList(position: Double, duration: Double?, language: String): EpisodeSongList
    /** The songs stay open until [release]. [onRead] runs after each new read. */
    fun hold(onRead: () -> Unit)
    fun release()
}

/** The songs and waiting visits of one episode play. The events dispatcher owns this object. */
internal class EpisodePlaySongs<C> private constructor(
    private val songs: EpisodeSongs,
    private val playId: String,
    private val scope: CoroutineScope,
    private val events: CoroutineDispatcher,
    io: CoroutineDispatcher,
    language: StateFlow<String>,
    http: ListHttp,
    clock: () -> Long,
    private val options: Flow<NodeOptionsView?>,
    private val processStarted: StateFlow<Boolean>,
) : EpisodePlayerSongs {
    data class Payment<C>(
        val moment: PlayMoment,
        val payload: RelayValuePayload,
        val show: BoostShow?,
        val artist: String?,
        val context: C,
    )

    private data class Visit<C>(val split: UInt, val moment: PlayMoment, val context: C)

    override val ranges = songs.ranges()
    private val starts = ranges.associate { it.split to it.start }
    private val runner = ListRunner(EpisodeSongsBinding(songs), http, clock, scope, events, io, language)
    private val waiting = mutableListOf<Visit<C>>()
    private var optionsUpdates: Job? = null
    private var reads: Job? = null
    private var ended = false
    private var closed = false
    private var held = false
    private var closeRequested = false
    private var onRead: (() -> Unit)? = null
    val canRemove get() = ended && waiting.isEmpty()

    fun start(onUpdate: () -> Unit) {
        check(!closed)
        if (reads != null) return
        optionsUpdates = scope.launch(events) {
            var opened = false
            var known: NodeOptions? = null
            var wasStarted = processStarted.value
            // Songs skip AppPaused for background playback and use defaults when node options are unavailable.
            combine(options, processStarted, ::Pair).collect { (view, started) ->
                val received = view?.options
                if (received != null && received != known) {
                    known = received
                    runner.sendNow(EpisodeSongsEvent.NodeOptions(received))
                }
                if (opened && started && !wasStarted) runner.resume()
                if (!opened && (known != null || view == null || view.state is NodeOptionsState.Failed || !started)) {
                    opened = true
                    runner.sendNow(EpisodeSongsEvent.Open)
                }
                wasStarted = started
            }
        }
        reads = scope.launch(events) {
            runner.views.collect {
                onRead?.invoke()
                onUpdate()
            }
        }
    }

    fun move(position: Double) {
        if (position.isFinite()) runner.sendNow(EpisodeSongsEvent.Position(position))
    }

    fun sheetOpened(position: Double) = runner.sendNow(EpisodeSongsEvent.SheetOpened(position))

    fun manual(position: Double, language: String): EpisodeBoost {
        check(!closed)
        return songs.boost(position, playId, language)
    }

    fun heartValue(song: CurrentSong?): Boolean? {
        check(!closed)
        if (song == null) return false
        return when (songs.songPayment(song.split, song.playId)) {
            is EpisodeSongPayment.Known -> true
            EpisodeSongPayment.Reading -> null
            EpisodeSongPayment.Unknown, EpisodeSongPayment.Failed -> false
        }
    }

    /** The payload of the song of a visit, or null when the value reads give no payable song. */
    fun songPayload(song: CurrentSong): RelayValuePayload? =
        if (closed) null else (songs.songPayment(song.split, song.playId) as? EpisodeSongPayment.Known)?.payload

    fun songLeft(split: UInt, moment: PlayMoment, context: C) {
        waiting.add(Visit(split, moment, context))
    }

    fun takePayments(): List<Payment<C>> {
        check(!closed)
        return buildList {
            val visits = waiting.iterator()
            while (visits.hasNext()) {
                val visit = visits.next()
                when (val result = songs.songPayment(visit.split, visit.moment.playId)) {
                    EpisodeSongPayment.Reading -> continue
                    EpisodeSongPayment.Unknown, EpisodeSongPayment.Failed -> Unit
                    is EpisodeSongPayment.Known -> add(Payment(visit.moment, result.payload, result.show,
                        starts[visit.split]?.let(songs::shownSong)?.artist, visit.context))
                }
                visits.remove()
            }
        }
    }

    fun end() { ended = true }

    override fun shownSong(position: Double): EpisodeSongDisplay? = if (closed) null else songs.shownSong(position)

    override fun previous(position: Double): Double = if (closed) position else songs.previous(position)

    override fun next(position: Double, duration: Double?): Double? =
        if (closed) null else songs.next(position, duration)

    override fun songList(position: Double, duration: Double?, language: String): EpisodeSongList =
        if (closed) EpisodeSongList() else EpisodeSongList(songs.songs(language), songs.currentIndex(position)?.toInt(),
            songs.buttonText(position, language), songs.buttonText(Double.NEGATIVE_INFINITY, language),
            songs.marks(duration))

    override fun hold(onRead: () -> Unit) {
        held = true
        this.onRead = onRead
    }

    override fun release() {
        held = false
        onRead = null
        if (closeRequested) close()
    }

    /** A held object closes at its release, because the player can stay on the episode after the play ends. */
    fun close() {
        if (held) closeRequested = true
        if (closed || held) return
        closed = true
        reads?.cancel()
        optionsUpdates?.cancel()
        runner.close()
    }

    companion object {
        fun <C> create(
            base: String,
            value: BoostTrackValue,
            playId: String,
            scope: CoroutineScope,
            events: CoroutineDispatcher,
            language: StateFlow<String>,
            http: ListHttp,
            io: CoroutineDispatcher = Dispatchers.IO,
            clock: () -> Long = { System.nanoTime() / 1_000_000 },
            options: Flow<NodeOptionsView?> = flowOf(null),
            processStarted: StateFlow<Boolean> = MutableStateFlow(false),
        ): EpisodePlaySongs<C>? = newEpisodeSongs(base, value)?.let {
            EpisodePlaySongs(it, playId, scope, events, io, language, http, clock, options, processStarted)
        }
    }
}
