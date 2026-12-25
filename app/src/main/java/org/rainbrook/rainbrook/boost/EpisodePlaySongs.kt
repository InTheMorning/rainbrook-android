package org.rainbrook.rainbrook.boost

import java.io.IOException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import org.rainbrook.rainbrook.relay.Abort
import org.rainbrook.rainbrook.search.EpisodeSongsBinding
import org.rainbrook.rainbrook.search.ListHttp
import org.rainbrook.rainbrook.search.ListRunner
import uniffi.musicindex_ffi.*

/** The songs and waiting visits of one episode play. The events dispatcher owns this object. */
internal class EpisodePlaySongs<C> private constructor(
    private val songs: EpisodeSongs,
    private val base: String,
    private val playId: String,
    private val scope: CoroutineScope,
    private val events: CoroutineDispatcher,
    private val io: CoroutineDispatcher,
    language: StateFlow<String>,
    private val http: ListHttp,
    clock: () -> Long,
) {
    data class Payment<C>(
        val moment: PlayMoment,
        val payload: RelayValuePayload,
        val show: BoostShow?,
        val artist: String?,
        val context: C,
    )

    private data class Visit<C>(val split: UInt, val moment: PlayMoment, val context: C)

    val ranges = songs.ranges()
    private val starts = ranges.associate { it.split to it.start }
    private val runner = ListRunner(EpisodeSongsBinding(songs), http, clock, scope, events, io, language)
    private val waiting = mutableListOf<Visit<C>>()
    private val optionsAbort = Abort()
    private var reads: Job? = null
    private var ended = false
    private var closed = false
    val canRemove get() = ended && waiting.isEmpty()

    fun start(onUpdate: () -> Unit) {
        check(!closed)
        if (reads != null) return
        reads = scope.launch(events) {
            val options = try {
                val result = runInterruptible(io) { http(nodeOptionsUrl(base), null, optionsAbort) }
                nodeOptions(result.status.toUShort(), result.body)
            } catch (_: IOException) {
                nodeOptions(0u, ByteArray(0))
            } finally {
                optionsAbort.abort()
            }
            runner.sendNow(EpisodeSongsEvent.NodeOptions(options))
            runner.sendNow(EpisodeSongsEvent.Open)
            runner.views.collect { onUpdate() }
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

    fun close() {
        if (closed) return
        closed = true
        reads?.cancel()
        optionsAbort.abort()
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
        ): EpisodePlaySongs<C>? = newEpisodeSongs(base, value)?.let {
            EpisodePlaySongs(it, base, playId, scope, events, io, language, http, clock)
        }
    }
}
