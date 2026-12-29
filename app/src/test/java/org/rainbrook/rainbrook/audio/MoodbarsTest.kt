@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.audio

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.PlaybackService
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.RainbrookApplication
import org.rainbrook.rainbrook.awaitPlayback
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.player.SeekBarStyle
import org.rainbrook.rainbrook.player.prepareTrialSource
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import uniffi.musicindex_ffi.LastSource
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.QueueEvent
import uniffi.musicindex_ffi.QueueItem
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit.SECONDS

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MoodbarsTest {
    @get:Rule val temporary = TemporaryFolder(File(System.getenv("TMPDIR") ?: System.getProperty("java.io.tmpdir")))

    @Test fun showsColorsBeforeTheFullFileArrivesAndReadsEachByteOnce() {
        val audio = fixture("tones-cbr.mp3").readBytes()
        val resume = CountDownLatch(1)
        AudioServer(audio, chunkSize = 4 * KIB).use { server ->
            server.beforeChunk = { position ->
                if (position == 24 * KIB) check(resume.await(15, SECONDS))
            }
            val session = Session()
            val item = item(server.url)
            try {
                session.start(item)
                awaitPlayback("partial colors") { session.moodbars.colors.value?.parts.orEmpty().isNotEmpty() }
                assertFalse(session.cache.isComplete(server.url))
                resume.countDown()
                session.complete(item)
                var position = 0L
                for (range in server.sent) {
                    assertEquals(position, range.start)
                    position = range.end
                }
                assertEquals(audio.size.toLong(), position)
            } finally {
                resume.countDown()
                session.moodbars.setItem(null)
            }
        }
    }

    @Test fun restoresCompleteColorsWithoutAudioOrAServer() {
        val records = temporary.newFolder()
        lateinit var item: MediaItem
        var first = emptyList<Pair<UInt, List<Byte>>>()
        AudioServer(fixture("tones-vbr.mp3").readBytes()).use { server ->
            item = item(server.url)
            val session = Session(records)
            session.start(item)
            session.complete(item)
            first = session.colors()
            session.moodbars.setItem(null)
        }
        val offline = Session(records)
        try {
            offline.moodbars.setItem(item)
            awaitPlayback("stored colors") { offline.colors() == first && offline.moodbars.colors.value?.plain == false }
        } finally {
            offline.moodbars.setItem(null)
        }
    }

    @Test fun plainCalculatesNothingAndColorsUsesTheCache() {
        AudioServer(fixture("tones-cbr.mp3").readBytes()).use { server ->
            val session = Session()
            val item = item(server.url)
            val record = AudioCache.name(server.url)
            try {
                session.moodbars.setEnabled(false)
                session.start(item)
                awaitPlayback("the full cache with Plain") { session.cache.isComplete(server.url) }
                Thread.sleep(300)
                assertNull(session.moodbars.colors.value)
                assertNull(session.store.read(record, System.currentTimeMillis()))
                val requests = server.sent.size
                session.moodbars.setEnabled(true)
                session.complete(item)
                assertTrue(session.colors().isNotEmpty())
                assertEquals(requests, server.sent.size)
                session.moodbars.setEnabled(false)
                assertNull(session.moodbars.colors.value)
                assertNotNull(session.store.read(record, System.currentTimeMillis()))
            } finally {
                session.moodbars.setItem(null)
            }
        }
    }

    @Test fun removesTheRecordWhenTheServerChangesItsFileAndTag() {
        val records = temporary.newFolder()
        val newFixture = fixture("tones-vbr.mp3")
        AudioServer(fixture("tones-cbr.mp3").readBytes()).use { server ->
            val item = item(server.url)
            val original = Session(records)
            original.start(item)
            val originalRecord = original.complete(item)
            val old = original.colors()
            original.moodbars.setItem(null)
            server.data = newFixture.readBytes()
            server.tag = "\"new\""
            val changed = Session(records)
            val local = Session()
            try {
                changed.moodbars.setItem(item)
                awaitPlayback("first file from the record") { changed.colors() == old }
                changed.cache.setItems(server.url, null, true)
                val localItem = item(newFixture.toURI().toString())
                local.start(localItem)
                val localRecord = local.complete(localItem)
                val changedRecord = changed.recordWithTag(item, server.tag)
                assertFalse(originalRecord.bytes.contentEquals(changedRecord.bytes))
                assertArrayEquals(localRecord.bytes, changedRecord.bytes)
                assertEquals(local.colors(), changed.colors())
            } finally {
                changed.moodbars.setItem(null)
                local.moodbars.setItem(null)
            }
        }
    }

    @Test fun playsAnUnsupportedFileWithAPlainBar() {
        val app = RuntimeEnvironment.getApplication()
        val audio = app.resources.openRawResource(R.raw.chime).use { it.readBytes() }
        AudioServer(audio).use { server ->
            val session = Session()
            val item = item(server.url)
            val player = ExoPlayer.Builder(app).setMediaSourceFactory(AudioSourceFactory(app, session.cache)).build()
            try {
                session.start(item)
                player.setMediaItem(item)
                player.prepare()
                player.play()
                awaitPlayback("plain bar and normal playback end") {
                    session.moodbars.colors.value?.plain == true && player.playbackState == Player.STATE_ENDED
                }
                assertNull(player.playerError)
                assertTrue(session.colors().isEmpty())
            } finally {
                player.release()
                session.moodbars.setItem(null)
            }
        }
    }

    @Test fun givesTheSameColorsFromAnMp4FileAndFromTheCache() {
        val fixture = fixture("tones-moov-last.m4a")
        AudioServer(fixture.readBytes()).use { server ->
            val localItem = item(fixture.toURI().toString())
            val cachedItem = item(server.url)
            val local = Session()
            val cached = Session()
            try {
                local.start(localItem)
                cached.start(cachedItem)
                local.complete(localItem)
                cached.complete(cachedItem)
                assertEquals(local.colors(), cached.colors())
            } finally {
                local.moodbars.setItem(null)
                cached.moodbars.setItem(null)
            }
        }
    }

    @Test fun aFastItemChangeCannotPublishColorsOfThePreviousItem() {
        val audio = fixture("tones-cbr.mp3")
        val requested = CountDownLatch(1)
        val resume = CountDownLatch(1)
        AudioServer(audio.readBytes()).use { server ->
            server.beforeResponse = {
                requested.countDown()
                check(resume.await(15, SECONDS))
            }
            val session = Session()
            val received = CopyOnWriteArrayList<String>()
            val collect = CoroutineScope(Dispatchers.Unconfined).launch(start = CoroutineStart.UNDISPATCHED) {
                session.moodbars.colors.collect { value ->
                    if (value != null && value.parts.isNotEmpty()) received += value.mediaId
                }
            }
            try {
                session.start(item(server.url, "queue:first"))
                assertTrue(requested.await(10, SECONDS))
                val second = item(audio.toURI().toString(), "queue:second")
                session.start(second)
                resume.countDown()
                session.complete(second)
                assertTrue(received.isNotEmpty())
                assertTrue(received.all { it == second.mediaId })
            } finally {
                resume.countDown()
                collect.cancel()
                session.moodbars.setItem(null)
            }
        }
    }

    @Test fun trimsTheOldestPlayAndKeepsTheCurrentRecord() {
        val store = MoodbarStore(temporary.newFolder(), limit = 160)
        val names = (1..3).map { AudioCache.name("https://example.test/$it") }
        val record = MoodbarStore.Record(AudioIdentity(80, null, null, null), ByteArray(40))
        for ((index, name) in names.withIndex()) {
            assertTrue(store.write(name, record, (index + 1) * 1000L, names[0]))
        }
        assertNotNull(store.read(names[0], 4000))
        assertNull(store.read(names[1], 4000))
        assertNotNull(store.read(names[2], 4000))
    }

    @Test fun theServiceGivesTheRestoredItemAndRestartsOnASourceChange() {
        val app = RuntimeEnvironment.getApplication() as RainbrookApplication
        AudioServer(fixture("tones-cbr.mp3").readBytes()).use { server ->
            app.audioCache.setItems(null, server.url, false)
            awaitPlayback("cached restored item") { app.audioCache.isComplete(server.url) }
            PlaybackCenter.initialize(app)
            PlaybackCenter.setSeekBarStyle(SeekBarStyle.COLORS)
            PlaybackCenter.setLastSource(LastSource.Queue)
            val track = QueueItem(id = "restored", feedGuid = "feed", trackGuid = "track",
                group = MediumGroup.MUSIC, title = "Track", artist = null, imageUrl = null, audioUrl = server.url,
                durationSeconds = null, isExplicit = false, candidates = emptyList(), versions = emptyList())
            PlaybackCenter.queue(QueueEvent.StartContext(listOf(track), 0u, "Playlist"))
            val service = Robolectric.buildService(PlaybackService::class.java).create()
            val colors = app.moodbars.colors
            try {
                awaitPlayback("colors of the restored item") {
                    colors.value?.mediaId == "queue:restored" && colors.value?.parts.orEmpty().isNotEmpty()
                }
                val engine = ReflectionHelpers.getField<ExoPlayer>(service.get(), "engine")
                val newSource = checkNotNull(engine.currentMediaItem).buildUpon()
                    .setUri(fixture("tones-vbr.mp3").toURI().toString()).setMimeType("audio/mpeg").build()
                prepareTrialSource(engine, newSource)
                val name = AudioCache.name(checkNotNull(newSource.localConfiguration).uri.toString())
                val record = app.cacheDir.resolve("moodbar").resolve(name)
                awaitPlayback("moodbar for the new source of the same media ID") {
                    record.isFile && colors.value?.mediaId == newSource.mediaId &&
                        colors.value?.parts.orEmpty().isNotEmpty()
                }
                PlaybackCenter.setSeekBarStyle(SeekBarStyle.PLAIN)
                assertNull(colors.value)
                assertTrue(record.isFile)
                PlaybackCenter.setSeekBarStyle(SeekBarStyle.COLORS)
                awaitPlayback("colors after a change of the setting") { colors.value?.parts.orEmpty().isNotEmpty() }
            } finally {
                PlaybackCenter.setSeekBarStyle(SeekBarStyle.PLAIN)
                service.destroy()
            }
            assertNull(colors.value)
        }
    }

    private inner class Session(records: File = temporary.newFolder()) {
        val cache = AudioCache(temporary.newFolder())
        val store = MoodbarStore(records)
        val moodbars = Moodbars(cache, store, enabled = true)

        fun start(item: MediaItem) {
            val uri = checkNotNull(item.localConfiguration).uri
            cache.setItems(uri.toString().takeIf { uri.scheme == "http" }, null, true)
            moodbars.setItem(item)
        }

        fun colors() = moodbars.colors.value?.parts.orEmpty().map { it.firstStep to it.rgb.toList() }

        fun complete(item: MediaItem) = recordWithTag(item)

        fun recordWithTag(item: MediaItem, tag: String? = null): MoodbarStore.Record {
            val name = AudioCache.name(checkNotNull(item.localConfiguration).uri.toString())
            var result: MoodbarStore.Record? = null
            awaitPlayback("complete moodbar saved") {
                result = store.read(name, System.currentTimeMillis())
                result?.let { tag == null || it.identity.tag == tag } == true
            }
            return checkNotNull(result)
        }
    }

    private fun fixture(name: String) = File("../vendor/musicindex-ffi/cases", name).absoluteFile

    private fun item(url: String, mediaId: String = "queue:test") =
        MediaItem.Builder().setMediaId(mediaId).setUri(url).build()
}
