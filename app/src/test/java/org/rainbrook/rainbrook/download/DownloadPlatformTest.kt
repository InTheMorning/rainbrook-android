package org.rainbrook.rainbrook.download

import android.content.Context
import androidx.work.NetworkType
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.rainbrook.rainbrook.library.performLibraryItemTap
import org.rainbrook.rainbrook.player.DownloadSettingsStore
import org.rainbrook.rainbrook.player.queueMediaItem
import org.rainbrook.rainbrook.player.isUnplayableQueueItem
import org.rainbrook.rainbrook.player.queuePlayBlock
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class DownloadPlatformTest {
    @get:Rule val temporary = TemporaryFolder()
    // ADR 0010 R-DOWNLOAD-6: the merged manifest permits cleartext, so an http: audio URL downloads and streams.
    // DownloadHttpTest proves the http: download itself on the JVM, where no Android policy applies.
    @Test fun manifestPermitsCleartextTraffic() {
        val flags = RuntimeEnvironment.getApplication().applicationInfo.flags
        assertTrue("ADR 0010 R-DOWNLOAD-6: set android:usesCleartextTraffic=\"true\" on <application>.",
            (flags and android.content.pm.ApplicationInfo.FLAG_USES_CLEARTEXT_TRAFFIC) != 0)
    }
    @Test fun fileSourceAndStreamSourceReachTheMediaItem() {
        val files = DownloadFiles(temporary.root)
        val item = QueueItem(group = MediumGroup.MUSIC, id = "id", feedGuid = "feed", trackGuid = "track", title = "Track",
            artist = null, imageUrl = null, audioUrl = "https://example.com/audio.mp3", candidates = emptyList(),
            durationSeconds = null, isExplicit = false, versions = emptyList())
        files.store(files.temporary().apply { writeText("audio") }, downloadJobFrom(item))
        val fileSource = downloadPlaybackSource(item, files.guids(), files, showExplicit = false)
        assertTrue(fileSource.candidates.isEmpty())
        val local = queueMediaItem(item, fileSource)
        assertEquals("file", local.localConfiguration!!.uri.scheme)
        assertEquals(files.file("track")!!.readText(), java.io.File(local.localConfiguration!!.uri.path!!).readText())
        files.delete(listOf("track"))
        val stream = queueMediaItem(item, downloadPlaybackSource(item, files.guids(), files, showExplicit = false))
        assertEquals(item.audioUrl, stream.localConfiguration!!.uri.toString())
    }
    @Test fun anExplicitTrackWithTheSettingOffHasNoPlaybackAddress() {
        val files = DownloadFiles(temporary.root)
        val item = QueueItem(group = MediumGroup.MUSIC, id = "id", feedGuid = "feed", trackGuid = "track", title = "Track",
            artist = null, imageUrl = null, audioUrl = "https://example.com/audio.mp3", candidates = emptyList(),
            durationSeconds = null, isExplicit = true, versions = emptyList())
        files.store(files.temporary().apply { writeText("audio") }, downloadJobFrom(item))
        for (downloaded in listOf(files.guids(), emptyList())) {
            val source = downloadPlaybackSource(item, downloaded, files, showExplicit = false)
            assertEquals("", source.uri)
            assertTrue(source.candidates.isEmpty())
            val mediaItem = queueMediaItem(item, source)
            assertTrue(mediaItem.isUnplayableQueueItem())
            assertEquals(PlayBlock.EXPLICIT_SETTING, mediaItem.queuePlayBlock())
        }
        assertNotNull(files.file(item.trackGuid))
    }

    private fun downloadJobFrom(item: QueueItem) = DownloadJob(item.isExplicit, item.feedGuid, item.trackGuid, item.audioUrl, emptyList(), 0u, group = null)

    @Test fun requestUsesUnmeteredForWifiOnlyOrDataSaver() {
        assertEquals(NetworkType.CONNECTED, downloadNetworkType(false, false))
        assertEquals(NetworkType.UNMETERED, downloadNetworkType(false, true))
        assertEquals(NetworkType.UNMETERED, downloadNetworkType(true, false))
        assertEquals(NetworkType.UNMETERED, downloadNetworkType(true, true))
    }

    @Test fun automaticDownloadUsesTheOldKeyForMusicAndBindingDefaults() {
        val context = RuntimeEnvironment.getApplication()
        val preferences = context.getSharedPreferences("rainbrook", Context.MODE_PRIVATE)
        preferences.edit().clear().commit()
        val defaults = DownloadSettings(DownloadTypeSettings(false, true), DownloadTypeSettings(false, true))
        assertEquals(defaults, DownloadSettingsStore(context).settings.value)

        preferences.edit().putBoolean(downloadWhatYouAddKey(), true).commit()
        val store = DownloadSettingsStore(context)
        assertEquals(defaults.copy(music = DownloadTypeSettings(true, true)), store.settings.value)

        store.set(podcasts = false, wifiOnly = false)
        store.set(podcasts = true, autoDownload = true, wifiOnly = false)
        assertEquals(DownloadSettings(DownloadTypeSettings(true, false), DownloadTypeSettings(true, false)),
            DownloadSettingsStore(context).settings.value)
        assertTrue(preferences.getBoolean(downloadWhatYouAddKey(), false))
    }

    @Test fun onlyNetworkStopsAndConnectionErrorsWithAnUnmetConditionWait() {
        val failed = DownloadOutcome.Failed(null, null)
        assertTrue(waitsForWorkNetwork(true, false, true, DownloadNetwork.METERED, failed))
        assertTrue(waitsForWorkNetwork(false, true, true, DownloadNetwork.METERED, failed))
        assertTrue(waitsForWorkNetwork(false, true, true, DownloadNetwork.NONE, failed))
        assertFalse(waitsForWorkNetwork(false, true, true, DownloadNetwork.NOT_METERED, failed))
        assertFalse(waitsForWorkNetwork(false, true, false, DownloadNetwork.METERED, failed))
        assertFalse(waitsForWorkNetwork(false, false, true, DownloadNetwork.METERED, DownloadOutcome.Failed(503u, null)))
        assertFalse(waitsForWorkNetwork(true, false, true, DownloadNetwork.METERED, DownloadOutcome.Stored))
    }

    @Test fun eachStateDispatchesTheBindingTap() {
        val states = listOf(LibraryItemState.NotInLibrary, LibraryItemState.InLibrary, LibraryItemState.Queued,
            LibraryItemState.Downloading(0.4), LibraryItemState.Partly(1u, 2u), LibraryItemState.Downloaded, LibraryItemState.Failed)
        states.forEach { state ->
            val calls = mutableListOf<DownloadTap>()
            performLibraryItemTap(libraryItemTap(state), { calls += DownloadTap.ADD_TO_LIBRARY }, { calls += DownloadTap.MORE },
                { calls += DownloadTap.STOP_DOWNLOAD }, { calls += DownloadTap.RETRY_DOWNLOAD })
            assertEquals(listOf(libraryItemTap(state)), calls)
        }
    }
}
