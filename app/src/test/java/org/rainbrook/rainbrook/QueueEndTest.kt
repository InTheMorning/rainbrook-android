@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook

import android.net.Uri
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.ListenerSet
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.library.AtomicFiles
import org.rainbrook.rainbrook.library.LibraryFiles
import org.rainbrook.rainbrook.player.NextTrackPreload
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.player.queueMediaItem
import org.rainbrook.rainbrook.player.stationMediaItem
import org.rainbrook.rainbrook.station.StationsModel
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import org.robolectric.util.ReflectionHelpers
import uniffi.musicindex_ffi.LastSource
import uniffi.musicindex_ffi.MediaCandidate
import uniffi.musicindex_ffi.MediaCandidateKind
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.PlaybackState
import uniffi.musicindex_ffi.QueueEndAction
import uniffi.musicindex_ffi.QueueEvent
import uniffi.musicindex_ffi.QueueItem
import uniffi.musicindex_ffi.QueueResult
import uniffi.musicindex_ffi.StationEvent
import uniffi.musicindex_ffi.StationPlay
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QueueEndTest {
    @Test fun nextItemAgreesWithTheQueueAndKeepsTheViewAndFile() {
        val app = RuntimeEnvironment.getApplication()
        PlaybackCenter.initialize(app)
        StationsModel.initialize(app)
        val first = playableItem()
        val last = first.copy(id = "last", trackGuid = "last")
        val queued = first.copy(id = "queued", trackGuid = "queued")
        val files = ReflectionHelpers.getField<AtomicFiles>(PlaybackCenter, "files")
        val serial = ReflectionHelpers.getField<ExecutorService>(PlaybackCenter, "serial")

        fun check(expected: QueueItem?): QueueResult {
            PlaybackCenter.queue(QueueEvent.SetResumeSeconds(3.0))
            serial.submit {}.get(10, TimeUnit.SECONDS)
            val view = PlaybackCenter.queue.value
            val stored = requireNotNull(files.read("queue.json"))
            val next = PlaybackCenter.nextItem()
            serial.submit {}.get(10, TimeUnit.SECONDS)
            assertEquals(expected, next)
            assertSame(view, PlaybackCenter.queue.value)
            assertArrayEquals(stored, files.read("queue.json"))
            return PlaybackCenter.queue(PlaybackCenter.nextEvent()).also {
                assertEquals(next, (it as? QueueResult.Play)?.item)
            }
        }

        try {
            PlaybackCenter.queue(QueueEvent.StartContext(listOf(first, last), 0u, "Playlist"))
            PlaybackCenter.queue(QueueEvent.AddToQueue(listOf(queued)))
            check(queued)
            check(last)
            assertTrue(check(null) is QueueResult.Cue)

            PlaybackCenter.queue(QueueEvent.StartContext(listOf(first, last), 1u, "Playlist"))
            PlaybackCenter.setEndAction(QueueEndAction.REPEAT_CONTEXT)
            check(first)

            selectStation()
            PlaybackCenter.setEndAction(QueueEndAction.PLAY_STATION)
            PlaybackCenter.queue(QueueEvent.StartContext(listOf(first, last), 1u, "Playlist"))
            assertEquals(QueueResult.PlayStation, check(null))
        } finally {
            PlaybackCenter.queue(QueueEvent.ClearUpNext)
            PlaybackCenter.setEndAction(QueueEndAction.STOP)
        }
    }

    @Test fun queueEditsReplaceThePreloadWhileThePlayerIsPaused() {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        val first = playableItem()
        val next = first.copy(id = "next")
        val queued = first.copy(id = "queued")
        val moved = first.copy(id = "moved")
        val inserted = first.copy(id = "inserted")
        PlaybackCenter.queue(QueueEvent.StartContext(listOf(first, next), 0u, "Playlist"))
        PlaybackCenter.queue(QueueEvent.AddToQueue(listOf(queued, moved)))
        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            val engine = ReflectionHelpers.getField<ExoPlayer>(service.get(), "engine")
            engine.prepare()
            awaitBufferedEnd(engine)
            ReflectionHelpers.callInstanceMethod<Unit>(service.get(), "updateNextTrack",
                ReflectionHelpers.ClassParameter.from(Boolean::class.javaPrimitiveType, false))
            assertEquals(listOf("queue:queued"), preloadStarts())

            PlaybackCenter.queue(QueueEvent.MoveUpNext(listOf(1u), 0u))
            awaitPlayback("reordered preload") { preloadStarts().last() == "queue:moved" }
            PlaybackCenter.queue(QueueEvent.RemoveUpNext(listOf(0u)))
            awaitPlayback("preload after removal") { preloadStarts().last() == "queue:queued" }
            PlaybackCenter.queue(QueueEvent.PlayNext(listOf(inserted)))
            awaitPlayback("Play Next preload") { preloadStarts().last() == "queue:inserted" }

            assertFalse(engine.isPlaying)
            assertEquals(listOf("queue:queued", "queue:moved", "queue:queued", "queue:inserted"), preloadStarts())
            assertEquals("queue:first", engine.currentMediaItem?.mediaId)
        } finally {
            service.destroy()
            PlaybackCenter.queue(QueueEvent.ClearUpNext)
        }
    }

    @Test fun theEndOfATrackUsesThePreloadAndLeavesThePlayOnce() {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        val first = playableItem()
        val next = first.copy(id = "next", trackGuid = "next")
        PlaybackCenter.queue(QueueEvent.StartContext(listOf(first, next), 0u, "Playlist"))
        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            val engine = ReflectionHelpers.getField<ExoPlayer>(service.get(), "engine")
            ReflectionHelpers.getField<MediaSession>(service.get(), "session").player.play()
            awaitBufferedEnd(engine)
            awaitPlayback("current play") { PlaybackCenter.plays.view().current?.itemId == first.id }
            val play = PlaybackCenter.plays.view()
            val resumeSeconds = PlaybackCenter.queue.value.resumeSeconds
            val playEnds = PlaybackCenter.log.value.count { it.text.startsWith("Play end:") }
            shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
            assertEquals(listOf("queue:next"), preloadStarts())
            // The item and the log tell which start replaced the play when the two IDs are different.
            val later = PlaybackCenter.plays.view().current
            assertEquals("${later?.itemId}, ${PlaybackCenter.log.value.joinToString { it.text }}",
                play.current?.playId, later?.playId)
            assertEquals(resumeSeconds, PlaybackCenter.queue.value.resumeSeconds, 0.0)
            assertEquals("first", PlaybackCenter.queue.value.current?.id)

            engine.seekTo(engine.duration)
            awaitPlayback("next track after the current track ends") { engine.currentMediaItem?.mediaId == "queue:next" }
            assertEquals("queue:next", engine.currentMediaItem?.mediaId)
            assertEquals("next", PlaybackCenter.queue.value.current?.id)
            assertEquals(0.0, PlaybackCenter.queue.value.resumeSeconds, 0.0)
            assertEquals(playEnds + 1, PlaybackCenter.log.value.count { it.text.startsWith("Play end:") })
            assertTrue(ShadowLog.getLogsForTag("Rainbrook").any { it.msg == "Preload use: queue:next" })
            assertFalse(PlaybackCenter.log.value.any { it.text.startsWith("Preload ") })
        } finally {
            service.destroy()
        }
    }

    @Test fun aPlayingStationClearsThePreloadAndStartsNoPreload() {
        val app = RuntimeEnvironment.getApplication()
        PlaybackCenter.initialize(app)
        StationsModel.initialize(app)
        selectStation()
        val first = playableItem()
        PlaybackCenter.queue(QueueEvent.StartContext(listOf(first, first.copy(id = "next")), 0u, "Playlist"))
        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            val engine = ReflectionHelpers.getField<ExoPlayer>(service.get(), "engine")
            engine.prepare()
            awaitBufferedEnd(engine)
            ReflectionHelpers.callInstanceMethod<Unit>(service.get(), "updateNextTrack",
                ReflectionHelpers.ClassParameter.from(Boolean::class.javaPrimitiveType, false))
            assertEquals(listOf("queue:next"), preloadStarts())
            val station = stationMediaItem(StationPlay("station", emptyList(), emptyList(), emptyList(), null, null),
                "Station", "en").buildUpon().setUri(first.audioUrl).build()
            engine.setMediaItem(station)
            engine.prepare()
            engine.play()
            awaitPlayback("station playing") { engine.isPlaying }
            shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
            assertEquals("station", engine.currentMediaItem?.mediaId)
            val preload = ReflectionHelpers.getField<NextTrackPreload>(service.get(), "nextTrackPreload")
            assertFalse(preload.hasPending)
            assertEquals(listOf("queue:next"), preloadStarts())
        } finally {
            service.destroy()
            PlaybackCenter.setLastSource(LastSource.Queue)
        }
    }

    @Test fun libraryTracksStayAvailableAfterTheMainActivityEnds() {
        val app = RuntimeEnvironment.getApplication() as RainbrookApplication
        val fixture = File(requireNotNull(System.getProperty("musicindex.iphonePrivateLibrary"))).readBytes()
        LibraryFiles(app.filesDir).saveLibrary(fixture)
        val activity = Robolectric.buildActivity(MainActivity::class.java).create()
        try {
            val deadline = System.nanoTime() + 10_000_000_000L
            while (app.libraryContent.views.value.allTracks.isEmpty() && System.nanoTime() < deadline) {
                shadowOf(Looper.getMainLooper()).idle()
                Thread.yield()
            }
            assertTrue(app.libraryContent.views.value.allTracks.isNotEmpty())
            assertEquals(app.libraryContent.views.value.allTracks, PlaybackCenter.libraryTracks())
        } finally {
            activity.destroy()
        }
        assertEquals(app.libraryContent.views.value.allTracks, PlaybackCenter.libraryTracks())
    }

    @Test fun nextAtQueueEndCuesTheFirstTrackAndPlayStartsIt() {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        val first = QueueItem(group = MediumGroup.MUSIC, id = "first", feedGuid = "feed", trackGuid = "first", title = "First track",
            artist = null, imageUrl = null, audioUrl = "android.resource://org.musicindex.rainbrook/${R.raw.chime}",
                candidates = emptyList(), durationSeconds = null, isExplicit = false, versions = emptyList())
        val last = first.copy(id = "last", trackGuid = "last", title = "Last track")
        PlaybackCenter.queue(QueueEvent.StartContext(listOf(first, last), 1u, "Playlist"))

        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            val player = ReflectionHelpers.getField<MediaSession>(service.get(), "session").player
            assertEquals("queue:last", player.currentMediaItem?.mediaId)
            player.seekTo(59_000)
            player.play()
            player.seekToNext()

            assertEquals("queue:first", player.currentMediaItem?.mediaId)
            assertEquals(0L, player.currentPosition)
            assertEquals(0.0, PlaybackCenter.queue.value.resumeSeconds, 0.0)
            assertFalse(player.playWhenReady)
            assertNotEquals(Player.STATE_IDLE, player.playbackState)

            player.play()
            assertTrue(player.playWhenReady)
            assertEquals(0L, player.currentPosition)
        } finally {
            service.destroy()
        }
    }

    @Test fun anEpisodeEndStartsTheNextItem() {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        val episode = playableItem().copy(group = MediumGroup.PODCAST)
        val next = playableItem().copy(id = "next", trackGuid = "next")
        PlaybackCenter.queue(QueueEvent.StartContext(listOf(episode, next), 0u, "Playlist"))

        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            val session = ReflectionHelpers.getField<MediaSession>(service.get(), "session")
            val player = session.player
            player.play()
            assertEquals("queue:first", player.currentMediaItem?.mediaId)
            assertFalse(player.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))
            assertEquals(2, session.mediaButtonPreferences.size)

            val engine = ReflectionHelpers.getField<ExoPlayer>(service.get(), "engine")
            val info = ReflectionHelpers.getField<Any>(engine, "playbackInfo")
            val ended = ReflectionHelpers.callInstanceMethod<Any>(info, "copyWithPlaybackState",
                ReflectionHelpers.ClassParameter.from(Int::class.javaPrimitiveType, Player.STATE_ENDED))
            ReflectionHelpers.setField(engine, "playbackInfo", ended)
            ReflectionHelpers.getField<Player.Listener>(service.get(), "listener").onPlaybackStateChanged(Player.STATE_ENDED)
            shadowOf(Looper.getMainLooper()).idle()

            assertEquals("queue:next", player.currentMediaItem?.mediaId)
            assertEquals("next", PlaybackCenter.queue.value.current?.id)
            assertTrue(player.playWhenReady)
            assertTrue(session.mediaButtonPreferences.isEmpty())
        } finally {
            service.destroy()
        }
    }

    /** The player reports an item change of a listener call after that call ends. The play and its trial must stay. */
    @Test fun aSourceChangeInAPlayerErrorKeepsThePlayAndTheTrial() {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        val urls = listOf("https://example.com/first.mp3", "https://example.com/second.mp3", "https://example.com/third.mp3")
        val item = playableItem().copy(audioUrl = urls[0], candidates = urls.map { url ->
            MediaCandidate(kind = MediaCandidateKind.ENCLOSURE, mimeType = "audio/mpeg", sources = listOf(url),
                title = null, bitrate = null, height = null, lang = null, codecs = null, rel = null)
        })
        PlaybackCenter.queue(QueueEvent.StartContext(listOf(item), 0u, "Playlist"))

        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            val engine = ReflectionHelpers.getField<ExoPlayer>(service.get(), "engine")
            ReflectionHelpers.getField<MediaSession>(service.get(), "session").player.play()
            val order = ReflectionHelpers.getField<Any?>(service.get(), "sourceOrder")
            val play = PlaybackCenter.playingSources.value?.play
            assertNotNull(order)
            assertNotNull(play)

            val listeners = ReflectionHelpers.getField<ListenerSet<Player.Listener>>(engine, "listeners")
            val listener = ReflectionHelpers.getField<Player.Listener>(service.get(), "listener")
            val error = PlaybackException("Format", null, PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED)
            for (next in urls.drop(1)) {
                listeners.sendEvent(-1) { if (it === listener) it.onPlayerError(error) }
                shadowOf(Looper.getMainLooper()).idle()
                assertEquals(next, engine.currentMediaItem?.localConfiguration?.uri.toString())
                assertSame(order, ReflectionHelpers.getField<Any?>(service.get(), "sourceOrder"))
                assertSame(play, PlaybackCenter.playingSources.value?.play)
                assertEquals(next, PlaybackCenter.playingSources.value?.currentUrl)
            }

            // After the last source, the item shows its error and the trial does not start again.
            listeners.sendEvent(-1) { if (it === listener) it.onPlayerError(error) }
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(urls.last(), engine.currentMediaItem?.localConfiguration?.uri.toString())
        } finally {
            service.destroy()
        }
    }

    /** A version is a different recording, so its position does not apply (musicindex ADR 0165 R-SELECT-3 item 2). */
    @Test fun aFormatAfterAVersionStartsAtThePositionOfTheMainRecording() {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        fun candidate(name: String, rel: String?) = MediaCandidate(
            kind = if (name == "main") MediaCandidateKind.ENCLOSURE else MediaCandidateKind.ALTERNATE,
            mimeType = "audio/mpeg", sources = listOf("https://example.com/$name.mp3"),
            title = name, bitrate = null, height = null, lang = null, codecs = null, rel = rel)
        val main = candidate("main", null)
        val versions = listOf(candidate("instrumental", "instrumental"), candidate("commentary", "commentary"))
        val item = playableItem().copy(audioUrl = main.sources.first(), candidates = listOf(main, candidate("small", null)),
            versions = versions)
        PlaybackCenter.queue(QueueEvent.StartContext(listOf(item), 0u, "Playlist"))

        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            val engine = ReflectionHelpers.getField<ExoPlayer>(service.get(), "engine")
            fun select(name: String) {
                val playing = requireNotNull(PlaybackCenter.playingSources.value)
                val url = "https://example.com/$name.mp3"
                PlaybackCenter.selectSource(playing.play,
                    playing.selection("en").entries.first { url in it.candidate.sources })
                shadowOf(Looper.getMainLooper()).idle()
                assertEquals(url, engine.currentMediaItem?.localConfiguration?.uri.toString())
            }
            ReflectionHelpers.getField<MediaSession>(service.get(), "session").player.play()
            engine.seekTo(42_000)
            for (name in listOf("instrumental", "commentary")) {
                select(name)
                assertEquals(0L, engine.currentPosition)
                engine.seekTo(7_000)
            }
            assertEquals(42.0, PlaybackCenter.queue.value.resumeSeconds, 0.0)
            select("small")
            assertEquals(42_000L, engine.currentPosition)

            select("instrumental")
            engine.seekTo(7_000)
            val error = PlaybackException("Format", null, PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED)
            ReflectionHelpers.getField<Player.Listener>(service.get(), "listener").onPlayerError(error)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(main.sources.first(), engine.currentMediaItem?.localConfiguration?.uri.toString())
            assertEquals(42_000L, engine.currentPosition)
        } finally {
            service.destroy()
        }
    }

    @Test fun anUnplayableItemStopsPlaybackAndKeepsTheFailureState() {
        PlaybackCenter.initialize(RuntimeEnvironment.getApplication())
        val first = playableItem()
        val url = "https://example.com/unplayable"
        val unplayable = first.copy(id = "unplayable", audioUrl = url, candidates = listOf(
            MediaCandidate(kind = MediaCandidateKind.ENCLOSURE, mimeType = "video/unsupported", sources = listOf(url),
                title = null, bitrate = null, height = null, lang = null, codecs = null, rel = null),
        ))
        PlaybackCenter.queue(QueueEvent.StartContext(listOf(first, unplayable), 0u, "Playlist"))

        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            val session = ReflectionHelpers.getField<MediaSession>(service.get(), "session")
            val player = session.player
            fun checkFailure() {
                assertEquals("queue:unplayable", player.currentMediaItem?.mediaId)
                assertEquals(Uri.EMPTY, player.currentMediaItem?.localConfiguration?.uri)
                assertEquals(Uri.EMPTY, player.currentMediaItem?.requestMetadata?.mediaUri)
                assertEquals(Player.STATE_IDLE, player.playbackState)
                assertFalse(player.playWhenReady)
                assertNull(player.playerError)
                val extras = session.sessionExtras
                val code = extras.getString(PlaybackService.LOAD_ERROR)
                assertEquals(PlaybackService.LOAD_ERROR_UNPLAYABLE_ITEM, code)
                assertEquals(PlaybackState.Failed(""), playbackState(player, extras))
                val message = playbackErrorText(RuntimeEnvironment.getApplication(), code, "en")
                assertEquals("Rainbrook has no audio that it can play for this item.", message)
            }

            player.play()
            player.seekToNext()
            checkFailure()

            player.setMediaItems(listOf(queueMediaItem(first)), true)
            player.prepare()
            player.play()
            player.setMediaItems(listOf(queueMediaItem(unplayable)), true)
            player.prepare()
            player.play()
            checkFailure()
        } finally {
            service.destroy()
        }
    }

    @Test fun turningExplicitContentOffLeavesThePlayingStationInPlace() {
        val app = RuntimeEnvironment.getApplication() as RainbrookApplication
        PlaybackCenter.initialize(app)
        app.savedFilter.setShowExplicit(true)
        shadowOf(Looper.getMainLooper()).idle()
        val explicit = playableItem().copy(isExplicit = true)
        val clean = playableItem().copy(id = "clean", trackGuid = "clean")
        PlaybackCenter.queue(QueueEvent.StartContext(listOf(explicit, clean), 0u, null))
        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            val engine = ReflectionHelpers.getField<ExoPlayer>(service.get(), "engine")
            val station = stationMediaItem(StationPlay("station", emptyList(), emptyList(), emptyList(), null, null),
                "Station", "en").buildUpon().setUri(explicit.audioUrl).build()
            engine.setMediaItem(station)
            engine.prepare()
            engine.play()
            awaitPlayback("station playing") { engine.isPlaying }
            val before = engine.currentMediaItem
            app.savedFilter.setShowExplicit(false)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals("clean", PlaybackCenter.queue.value.current?.trackGuid)
            assertEquals(before, engine.currentMediaItem)
            assertTrue(engine.isPlaying)
        } finally {
            service.destroy()
            PlaybackCenter.setLastSource(LastSource.Queue)
            app.savedFilter.setShowExplicit(false)
        }
    }

    private fun playableItem() = QueueItem(group = MediumGroup.MUSIC, id = "first", feedGuid = "feed", trackGuid = "first", title = "First track",
        artist = null, imageUrl = null, audioUrl = "android.resource://org.musicindex.rainbrook/${R.raw.chime}",
            candidates = emptyList(), durationSeconds = null, isExplicit = false, versions = emptyList())

    private fun selectStation() {
        StationsModel.shared.send(StationEvent.AddTyped("station", "Station", "https://example.com/live", "", ""))
        StationsModel.shared.send(StationEvent.Select("station"))
        awaitPlayback("selected station") { StationsModel.shared.selected?.id == "station" }
    }

    private fun awaitBufferedEnd(engine: ExoPlayer) {
        awaitPlayback("current item buffered to its end") {
            engine.playbackState == Player.STATE_READY &&
                engine.duration != C.TIME_UNSET && engine.bufferedPosition >= engine.duration
        }
    }

    private fun preloadStarts() = ShadowLog.getLogsForTag("Rainbrook")
        .mapNotNull { it.msg.takeIf { message -> message.startsWith("Preload start: ") }?.removePrefix("Preload start: ") }
}
