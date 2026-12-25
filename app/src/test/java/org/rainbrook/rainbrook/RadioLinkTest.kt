package org.rainbrook.rainbrook

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import java.io.File
import java.lang.reflect.Proxy
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import org.rainbrook.rainbrook.player.STATION_ITEM
import org.w3c.dom.Element

// Rainbrook ADR 0029 Decision 3 and ADR 0054 item 9.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class RadioLinkTest {
    private fun parse(text: String) = RadioLink.parse(Uri.parse(text))

    private fun link(text: String) = Intent(Intent.ACTION_VIEW, Uri.parse(text))

    @Test fun thePlayAndStopLinksGiveTheirActions() {
        assertEquals(RadioLink.PLAY, parse("rainbrook://play"))
        assertEquals(RadioLink.STOP, parse("RAINBROOK://Stop"))
        assertEquals(RadioLink.PLAY, parse("rainbrook://play/"))
    }

    @Test fun eachOtherLinkGivesNoAction() {
        listOf("https://play", "rainbrook:play", "rainbrook://", "rainbrook://pause", "rainbrook://play.example",
            "rainbrook://user@play", "rainbrook://user:password@play", "rainbrook://@play", "rainbrook://play:80",
            "rainbrook://play:", "rainbrook://play?station=1", "rainbrook://play?", "rainbrook://play#now",
            "rainbrook://play#", "rainbrook://play/now", "rainbrook://play//")
            .forEach { assertNull(it, parse(it)) }
    }

    @Test fun theManifestOpensTheLinkActivityForTheTwoLinks() {
        val context = RuntimeEnvironment.getApplication()
        for (text in listOf("rainbrook://play", "rainbrook://stop")) {
            val intent = link(text).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(context.packageName)
            val found = context.packageManager.queryIntentActivities(intent, 0).map { it.activityInfo.name }
            assertEquals(text, listOf(RadioLinkActivity::class.java.name), found)
        }
    }

    @Test fun theStaticShortcutsHaveTheTwoLinks() {
        val file = File("src/main/res/xml/shortcuts.xml")
        val document = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder().parse(file)
        val android = "http://schemas.android.com/apk/res/android"
        val found = document.getElementsByTagName("intent")
        val intents = (0 until found.length).map { found.item(it) as Element }
        assertEquals(listOf("rainbrook://play", "rainbrook://stop"), intents.map { it.getAttributeNS(android, "data") })
        intents.forEach {
            assertEquals("android.intent.action.VIEW", it.getAttributeNS(android, "action"))
            assertEquals("org.musicindex.rainbrook", it.getAttributeNS(android, "targetPackage"))
            assertEquals(RadioLinkActivity::class.java.name, it.getAttributeNS(android, "targetClass"))
        }
        assertTrue(File("src/main/AndroidManifest.xml").readText().contains("@xml/shortcuts"))
    }

    private class Source {
        var item: MediaItem? = null
        var state = Player.STATE_IDLE
        var playWhenReady = false
        val calls = mutableListOf<String>()
        val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, _ ->
            when (method.name) {
                "getCurrentMediaItem" -> item
                "getPlaybackState" -> state
                "getPlayWhenReady" -> playWhenReady
                "getPlayerError" -> null
                "pause" -> { calls.add("pause"); Unit }
                "stop" -> { calls.add("stop"); Unit }
                else -> error(method.name)
            }
        } as Player
    }

    private class Harness(var selected: String? = "one") {
        val source = Source()
        var connected = true
        val calls = mutableListOf<String>()
        val waiting = MutableStateFlow<RadioLink?>(null)
        val runner = RadioLinkRunner({ waiting }, { source.player.takeIf { connected } }, { null }, { selected },
            { calls.add("main") }, { calls.add("station $it") }, { calls.add("cancel") }, { calls.add("live") })
    }

    private fun station(id: String) = MediaItem.Builder().setMediaId(id).setMediaMetadata(
        MediaMetadata.Builder().setExtras(Bundle().apply { putBoolean(STATION_ITEM, true) }).build(),
    ).build()

    private fun Harness.open(action: String) {
        waiting.value = parse("rainbrook://$action")
        runner.run()
    }

    @Test fun anActionBeforeTheConnectionRunsOneTimeAfterIt() {
        val harness = Harness().apply { connected = false }
        harness.open("play")
        assertTrue(harness.calls.isEmpty())
        harness.connected = true
        harness.runner.run()
        harness.runner.run()
        assertEquals(listOf("station one"), harness.calls)
    }

    // The system starts a task again with its first intent, so that intent must have no link.
    @Test fun theLinkActivityGivesTheActionInMemoryAndStartsTheAppWithNoLink() {
        val app = RainbrookApplication()
        val activity = Robolectric.buildActivity(RadioLinkActivity::class.java, link("rainbrook://play")).get()
        ReflectionHelpers.setField(Activity::class.java, activity, "mApplication", app)
        ReflectionHelpers.callInstanceMethod<Unit>(Activity::class.java, activity, "onCreate",
            ReflectionHelpers.ClassParameter.from(Bundle::class.java, null))
        assertEquals(RadioLink.PLAY, app.radioLink.value)
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(MainActivity::class.java.name, started.component?.className)
        assertEquals(Intent.ACTION_MAIN, started.action)
        assertNull(started.data)
        assertTrue(activity.isFinishing)
    }

    @Test fun playForAStationThatPlaysOrConnectsSendsNoCommand() {
        for (state in listOf(Player.STATE_READY, Player.STATE_BUFFERING)) {
            val harness = Harness()
            harness.source.item = station("one")
            harness.source.state = state
            harness.source.playWhenReady = true
            harness.open("play")
            assertTrue(harness.calls.isEmpty())
            assertTrue(harness.source.calls.isEmpty())
        }
    }

    @Test fun playForTheLoadedStationThatDoesNotPlayUsesTheMainControl() {
        for (state in listOf(Player.STATE_IDLE, Player.STATE_READY)) {
            val harness = Harness()
            harness.source.item = station("one")
            harness.source.state = state
            harness.open("play")
            assertEquals(listOf("main"), harness.calls)
        }
    }

    @Test fun playForADifferentItemPlaysTheSelectedStation() {
        val harness = Harness()
        harness.source.item = station("two")
        harness.source.state = Player.STATE_READY
        harness.source.playWhenReady = true
        harness.open("play")
        assertEquals(listOf("station one"), harness.calls)
    }

    @Test fun playWithNoSelectedStationOpensLive() {
        val harness = Harness(selected = null)
        harness.open("play")
        assertEquals(listOf("live"), harness.calls)
        assertTrue(harness.source.calls.isEmpty())
    }

    @Test fun stopEndsTheWaitOfAPlayAndStopsThePlayer() {
        val harness = Harness()
        harness.open("stop")
        assertEquals(listOf("cancel"), harness.calls)
        assertEquals(listOf("pause", "stop"), harness.source.calls)
    }

    @Test fun stopBeforeTheConnectionReplacesAWaitingPlay() {
        val harness = Harness().apply { connected = false }
        harness.open("play")
        harness.open("stop")
        harness.connected = true
        harness.runner.run()
        assertEquals(listOf("cancel"), harness.calls)
        assertEquals(listOf("pause", "stop"), harness.source.calls)
    }
}
