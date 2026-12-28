package org.rainbrook.rainbrook.ui

import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.push.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.LiveTabRow
import uniffi.musicindex_ffi.LiveTabSection
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.pushBellLabel

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LivePodcastRowTest {
    private val live = LiveTabRow(
        isExplicit = false, group = MediumGroup.PODCAST, status = "live", added = false,
        id = "live-item", section = LiveTabSection.LIVE_NOW, feedGuid = "feed", title = "Live item title",
        feedTitle = "Feed title", imageUrl = null, scheduledStart = null, scheduledEnd = null,
        streamUrl = "https://stream.example/live", candidates = emptyList(), liveValues = emptyList(),
        showsLiveDot = true, canPlay = true, versions = emptyList(),
    )

    private val playName = "Play, Live item title"
    private val bellName = pushBellLabel("Feed title", "en")
    private val addName = "Add, Feed title"
    private val addedName = "Added, Feed title"

    @Test fun liveControlsShareALineAtTheEndOfTheRow() = withPush { center ->
        withContent({ RowFrame { LivePodcastRow(live, false, {}, {}, {}, center, {}) { _, _ -> } } }) { nodes ->
            val all = nodes()
            val title = all.text("Live item title")
            val show = all.text("Feed title")
            val controls = listOf(playName, bellName, addName).map { all.named(it) }
            assertEquals(Role.Button, show.config[SemanticsProperties.Role])
            assertTrue(show.boundsInRoot.bottom > title.boundsInRoot.bottom)
            assertTrue(show.boundsInRoot.bottom <= controls.first().boundsInRoot.top)
            assertTrue(show.boundsInRoot.width < 328 - show.boundsInRoot.left)
            controls.zipWithNext().forEach { (left, right) ->
                assertTrue(left.boundsInRoot.right <= right.boundsInRoot.left)
                assertEquals(left.boundsInRoot.center.y, right.boundsInRoot.center.y, 0f)
            }
            assertEquals(328f, controls.last().boundsInRoot.right, 0f)
            (controls + show).forEach { it.assertTargetSize() }
        }
    }

    @Test fun upcomingRowHasOnlyTheShowLinkAndAddAction() {
        var plays = 0
        var opens = 0
        lateinit var view: View
        val upcoming = live.copy(section = LiveTabSection.STARTING_SOON, scheduledStart = 1_800_000_000L,
            showsLiveDot = false, feedTitle = null)
        withContent({
            view = LocalView.current
            RowFrame { LivePodcastRow(upcoming, false, { plays++ }, { opens++ }, {}, null, {}) { _, _ -> } }
        }) { nodes ->
            val all = nodes()
            val (show, title) = all.filter { it.hasText("Live item title") }
                .partition { SemanticsActions.OnClick in it.config }
            assertEquals(2, all.count { SemanticsActions.OnClick in it.config })
            assertFalse(all.any { it.hasDescription(playName) || it.hasDescription(bellName) })
            view.tap(title.single().boundsInRoot.center)
            view.tap(show.single().boundsInRoot.center)
            assertEquals(0, plays)
            assertEquals(1, opens)
        }
    }

    @Test fun playbackWorksFromTheButtonAndTitleAndSkipsTheShowLinkAndAdded() {
        var plays = 0
        var opens = 0
        lateinit var view: View
        withContent({
            view = LocalView.current
            RowFrame { LivePodcastRow(live.copy(added = true), false, { plays++ }, { opens++ },
                {}, null, {}) { _, _ -> } }
        }) { nodes ->
            val all = nodes()
            val play = all.named(playName)
            val added = all.named(addedName)
            val show = all.text("Feed title")
            assertEquals(setOf(play.id, show.id), all.filter { SemanticsActions.OnClick in it.config }.map { it.id }.toSet())
            assertFalse(SemanticsProperties.Role in added.config)
            assertFalse(all.any { it.hasDescription(addName) })
            assertTrue(play.config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(1, plays)
            view.tap(all.text("Live item title").boundsInRoot.center)
            assertEquals(2, plays)
            view.tap(added.boundsInRoot.center)
            view.tap(show.boundsInRoot.center)
            assertEquals(2, plays)
            assertEquals(1, opens)
        }
    }

    @Test fun addAcceptsTapsOnlyWhenActive() {
        for (adding in listOf(false, true)) {
            var plays = 0
            var adds = 0
            lateinit var view: View
            withContent({
                view = LocalView.current
                RowFrame { LivePodcastRow(live, adding, { plays++ }, {}, { adds++ }, null, {}) { _, _ -> } }
            }) { nodes ->
                val add = nodes().named(addName)
                assertEquals(adding, SemanticsProperties.Disabled in add.config)
                view.tap(add.boundsInRoot.center)
                assertEquals(if (adding) 0 else 1, adds)
                assertEquals(0, plays)
            }
        }
    }

    @Test fun controlsStackWithLargeTextOrANarrowRow() = withPush { center ->
        for ((width, scale) in listOf(328 to 2f, 309 to 1f)) {
            withContent({
                RowFrame(width, scale) { LivePodcastRow(live, false, {}, {}, {}, center, {}) { _, _ -> } }
            }) { nodes ->
                val all = nodes()
                val status = all.text("Live now").boundsInRoot
                for (name in listOf(playName, bellName, addName)) {
                    val control = all.named(name)
                    control.assertTargetSize()
                    assertTrue(control.boundsInRoot.top >= status.bottom)
                    assertTrue(control.boundsInRoot.left >= 0 && control.boundsInRoot.right <= width)
                }
            }
        }
    }

    @Test fun anUnknownBellStateOmitsTheBell() = withPush(open = false) { center ->
        withContent({ RowFrame { LivePodcastRow(live, false, {}, {}, {}, center, {}) { _, _ -> } } }) { nodes ->
            assertFalse(nodes().any { it.hasDescription(bellName) })
        }
    }

    @Composable
    private fun RowFrame(width: Int = 328, scale: Float = 1f, content: @Composable () -> Unit) {
        CompositionLocalProvider(LocalDensity provides Density(1f, scale)) {
            Box(Modifier.width(width.dp)) { content() }
        }
    }

    private fun SemanticsNode.hasText(value: String) =
        config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == value }

    private fun SemanticsNode.hasDescription(value: String) =
        value in config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()

    private fun List<SemanticsNode>.text(value: String) = single { it.hasText(value) }

    private fun List<SemanticsNode>.named(value: String) = single { it.hasDescription(value) }

    private fun SemanticsNode.assertTargetSize() {
        assertTrue("$boundsInRoot", boundsInRoot.width >= 48f && boundsInRoot.height >= 48f)
    }

    private fun View.tap(position: Offset) {
        val time = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(time, time, action, position.x, position.y, 0)
            try {
                dispatchTouchEvent(event)
            } finally {
                event.recycle()
            }
        }
    }

    private fun withPush(open: Boolean = true, check: (PushCenter) -> Unit) {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val store = object : PushTextStore {
            override fun read(): String? = null
            override fun write(text: String?) = Unit
        }
        val center = PushCenter(scope, object : PushTime {
            override fun elapsedMs() = 0uL
            override fun unixSeconds() = 1_800_000_000L
        }, PushRequests { null }, store, store, object : PushServices {
            override fun available() = true
            override fun savedDistributor() = "distributor"
            override fun register(vapidKey: String) = true
        }, { true }, {
            object : PushSources {
                override suspend fun awaitLoaded() = Unit
                override fun read() = PushCatalog("https://node.example/push", true, false, emptyList(), emptyList(), true)
                override val changes = emptyFlow<Unit>()
                override suspend fun pushArtists(on: Boolean) = Unit
            }
        }, Dispatchers.Unconfined, Dispatchers.Unconfined)
        try {
            if (open) center.opened()
            check(center)
        } finally {
            scope.cancel()
        }
    }
}
