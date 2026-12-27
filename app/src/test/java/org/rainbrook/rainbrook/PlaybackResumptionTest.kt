@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook

import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.view.KeyEvent
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaBrowser
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import com.google.common.util.concurrent.ListenableFuture
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.live.LiveModel
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.player.hasLaunchItem
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import uniffi.musicindex_ffi.LastSource
import uniffi.musicindex_ffi.LaunchShown
import uniffi.musicindex_ffi.LiveTabRow
import uniffi.musicindex_ffi.LiveTabSection
import uniffi.musicindex_ffi.LiveTabView
import uniffi.musicindex_ffi.MediaCandidate
import uniffi.musicindex_ffi.MediaCandidateKind
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.QueueEvent
import uniffi.musicindex_ffi.QueueItem

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaybackResumptionTest {
    private val app get() = RuntimeEnvironment.getApplication()

    private fun storeTrack(candidates: List<MediaCandidate> = emptyList()) {
        PlaybackCenter.initialize(app)
        val track = QueueItem(
            group = MediumGroup.MUSIC, id = "track", feedGuid = "feed", trackGuid = "track",
            title = "Track", artist = "Artist", imageUrl = "https://example.com/cover.webp",
            audioUrl = "android.resource://org.musicindex.rainbrook/${R.raw.chime}", candidates = candidates,
            durationSeconds = 60.0, isExplicit = false, versions = emptyList(),
        )
        PlaybackCenter.queue(QueueEvent.StartContext(listOf(track), 0u, "Playlist"))
        PlaybackCenter.queue(QueueEvent.SetResumeSeconds(12.0))
    }

    @Test fun launchItemDependsOnTheShownSourceAndQueue() {
        for (queueCanPlay in listOf(false, true)) {
            assertFalse(hasLaunchItem(LaunchShown.Nothing, queueCanPlay))
            assertEquals(queueCanPlay, hasLaunchItem(LaunchShown.WaitForLive, queueCanPlay))
            assertEquals(queueCanPlay, hasLaunchItem(LaunchShown.QueueItem, queueCanPlay))
            assertTrue(hasLaunchItem(LaunchShown.Station("station"), queueCanPlay))
            assertTrue(hasLaunchItem(LaunchShown.LiveItem("live"), queueCanPlay))
        }
    }

    @Test fun receiverStartsTheServiceOnlyAfterThereIsAnItem() {
        PlaybackCenter.initialize(app)
        PlaybackCenter.queue(QueueEvent.StartContext(emptyList(), 0u, null))
        PlaybackCenter.queue(QueueEvent.ClearUpNext)
        PlaybackCenter.setLastSource(LastSource.Queue)
        val receiver = ResumeReceiver()
        val play = Intent(Intent.ACTION_MEDIA_BUTTON)
            .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))
        receiver.onReceive(app, play)
        assertNull(shadowOf(app).nextStartedService)

        storeTrack(listOf(MediaCandidate(
            kind = MediaCandidateKind.ENCLOSURE, mimeType = "video/unsupported",
            sources = listOf("https://example.com/unplayable"),
            title = null, bitrate = null, height = null, lang = null, codecs = null, rel = null,
        )))
        receiver.onReceive(app, play)
        assertNull(shadowOf(app).nextStartedService)

        storeTrack()
        receiver.onReceive(app, play)
        assertEquals(ComponentName(app, PlaybackService::class.java), shadowOf(app).nextStartedService?.component)
    }

    @Test fun callbackReturnsTheItemAndPositionAndFailsWhenThePlayerIsEmpty() {
        storeTrack()
        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            val browser = MediaSession.ControllerInfo.createTestOnlyControllerInfo(
                app.packageName, 0, app.applicationInfo.uid, 0, 0, false, Bundle.EMPTY, true,
            )
            val session = requireNotNull(service.get().onGetSession(browser))
            val callback = ReflectionHelpers.getField<MediaLibrarySession.Callback>(service.get(), "callback")
            val item = requireNotNull(session.player.currentMediaItem)
            assertEquals("queue:track", item.mediaId)
            assertFalse(session.player.playWhenReady)
            for (isForPlayback in listOf(false, true)) {
                val result = callback.onPlaybackResumption(session, browser, isForPlayback).get()
                val recent = result.mediaItems.single()
                assertEquals(item, recent.buildUpon().setMediaMetadata(item.mediaMetadata).build())
                assertEquals(false, recent.mediaMetadata.isBrowsable)
                assertEquals(true, recent.mediaMetadata.isPlayable)
                assertEquals(listOf(recent), LibraryResult.ofItemList(result.mediaItems, null).value)
                assertEquals(item, session.player.currentMediaItem)
                assertEquals(0, result.startIndex)
                assertEquals(12_000L, result.startPositionMs)
            }

            session.player.clearMediaItems()
            val error = assertThrows(ExecutionException::class.java) {
                callback.onPlaybackResumption(session, browser, true).get()
            }
            assertTrue(error.cause is UnsupportedOperationException)
        } finally {
            service.destroy()
        }
    }

    @Test fun theSystemControlsKeepTheLibraryCommands() {
        storeTrack()
        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            // Media3 gives System UI to onConnect with the hint of the notification controller.
            val systemControls = MediaSession.ControllerInfo.createTestOnlyControllerInfo(
                app.packageName, 0, app.applicationInfo.uid, 1, 1, true,
                Bundle().apply { putBoolean("androidx.media3.session.MediaNotificationManager", true) }, true,
            )
            val session = requireNotNull(service.get().onGetSession(systemControls))
            val callback = ReflectionHelpers.getField<MediaLibrarySession.Callback>(service.get(), "callback")
            assertTrue(callback.onConnect(session, systemControls).availableSessionCommands
                .contains(SessionCommand.COMMAND_CODE_LIBRARY_GET_LIBRARY_ROOT))
        } finally {
            service.destroy()
        }
    }

    @Test fun anOrdinaryBrowserGetsNoLibraryRoot() {
        storeTrack()
        val service = Robolectric.buildService(PlaybackService::class.java).create()
        try {
            val session = ReflectionHelpers.getField<MediaLibrarySession>(service.get(), "session")
            val browser = await(MediaBrowser.Builder(app, session.token).buildAsync())
            try {
                for (recent in listOf(false, true)) {
                    val result = await(browser.getLibraryRoot(LibraryParams.Builder().setRecent(recent).build()))
                    assertEquals(LibraryResult.RESULT_ERROR_PERMISSION_DENIED, result.resultCode)
                    assertNull(result.value)
                }
                val children = await(browser.getChildren("androidx.media3.session.recent.root", 0, 1, null))
                assertEquals(LibraryResult.RESULT_ERROR_PERMISSION_DENIED, children.resultCode)
                assertNull(children.value)
            } finally {
                browser.release()
            }
        } finally {
            service.destroy()
        }
    }

    @Test fun firstPlayResolvesTheStoredLiveStreamAfterACanceledRead() {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        val master = "#EXTM3U\n#EXT-X-STREAM-INF:BANDWIDTH=64000\nlow.m3u8\n".toByteArray()
        server.createContext("/master") { exchange ->
            exchange.sendResponseHeaders(200, master.size.toLong())
            exchange.responseBody.use { it.write(master) }
        }
        server.start()
        try {
            val url = "http://127.0.0.1:${server.address.port}/master"
            val row = LiveTabRow(
                isExplicit = false, group = MediumGroup.MUSIC, status = "", added = false, id = "live",
                section = LiveTabSection.LIVE_NOW, feedGuid = "feed", title = "Live", feedTitle = "Show",
                imageUrl = null, scheduledStart = null, scheduledEnd = null, streamUrl = url,
                candidates = emptyList(), versions = emptyList(), liveValues = emptyList(), showsLiveDot = true,
                canPlay = true,
            )
            LiveModel.initialize(app)
            val runner = ReflectionHelpers.getField<Any>(LiveModel.shared, "runner")
            val state = ReflectionHelpers.getField<MutableStateFlow<LiveTabView>>(runner, "state")
            val view = state.value
            state.value = view.copy(
                music = view.music.copy(readAtMs = 1uL, liveNow = listOf(row)),
            )
            PlaybackCenter.initialize(app)
            PlaybackCenter.setLastSource(LastSource.LiveItem(row.id))

            val service = Robolectric.buildService(PlaybackService::class.java).create()
            try {
                val player = ReflectionHelpers.getField<MediaLibrarySession>(service.get(), "session").player
                val resolver = ReflectionHelpers.getField<ExecutorService>(service.get(), "resolver")
                assertEquals("live:live", player.currentMediaItem?.mediaId)
                assertFalse(player.playWhenReady)

                player.prepare()
                assertEquals(Player.STATE_IDLE, player.playbackState)
                player.play()
                player.pause()
                resolver.submit {}.get(10, TimeUnit.SECONDS)
                shadowOf(Looper.getMainLooper()).idle()
                assertFalse(player.playWhenReady)
                assertNull(player.currentMediaItem?.localConfiguration?.mimeType)

                player.play()
                resolver.submit {}.get(10, TimeUnit.SECONDS)
                shadowOf(Looper.getMainLooper()).idle()
                assertTrue(player.playWhenReady)
                val item = requireNotNull(player.currentMediaItem)
                assertEquals(MimeTypes.APPLICATION_M3U8, item.localConfiguration?.mimeType)
                assertEquals(30_000L, item.liveConfiguration.targetOffsetMs)
                assertEquals("http://127.0.0.1:${server.address.port}/low.m3u8", item.localConfiguration?.uri.toString())
            } finally {
                service.destroy()
            }
        } finally {
            server.stop(0)
        }
    }

    private fun <T> await(future: ListenableFuture<T>): T {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!future.isDone && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.yield()
        }
        return future.get(0, TimeUnit.SECONDS)
    }
}
