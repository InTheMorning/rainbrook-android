package org.rainbrook.rainbrook.ui

import android.os.SystemClock
import android.text.Spanned
import android.text.style.ClickableSpan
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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.push.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.LiveTabRow
import uniffi.musicindex_ffi.LiveTabSection
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.RowItem
import uniffi.musicindex_ffi.RowItemKind
import uniffi.musicindex_ffi.RowList
import uniffi.musicindex_ffi.RowLive
import uniffi.musicindex_ffi.rowLines
import uniffi.musicindex_ffi.pushBellLabel

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w360dp-h800dp")
class LiveSegmentRowTest {
    private val live = LiveTabRow(
        isExplicit = false, group = MediumGroup.PODCAST, status = "live", added = false,
        id = "live-item", section = LiveTabSection.LIVE_NOW, feedGuid = "feed", title = "Live item title",
        feedTitle = "Feed title", imageUrl = null, scheduledStart = null, scheduledEnd = null,
        streamUrl = "https://stream.example/live", candidates = emptyList(), liveValues = emptyList(),
        showsLiveDot = true, canPlay = true, versions = emptyList(),
        lines = liveLines("Feed title"),
    )

    private fun liveLines(feed: String?) =
        rowLines(RowList.LiveItems, RowItem(RowItemKind.LIVE, feedTitle = feed, live = RowLive.Now), "en")

    private val playName = "Play, Live item title"
    private val bellName = pushBellLabel("Feed title", "en")
    private val addName = "Add, Feed title"
    private val addedName = "Added, Feed title"

    @Test fun liveControlsShareALineAtTheEndOfTheRow() = withLiveRowPush { center ->
        for (group in listOf(MediumGroup.PODCAST, MediumGroup.MUSIC)) {
            withContent({ RowFrame { LiveSegmentRow(live.copy(group = group), false, {}, {}, {}, center, {}) } }) { nodes ->
                val all = nodes()
                val title = all.text("Live item title")
                val show = all.text("Feed title")
                val controls = listOf(playName, bellName, addName).map { all.named(it) }
                assertFalse(SemanticsProperties.Role in show.config)
                assertTrue(show.boundsInRoot.bottom > title.boundsInRoot.bottom)
                val gap = controls.first().boundsInRoot.top - title.boundsInRoot.bottom
                val layouts = mutableListOf<TextLayoutResult>()
                assertTrue(show.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
                assertTrue(gap <= layouts.single().size.height + 16f)
                assertTrue(show.boundsInRoot.width < 328 - show.boundsInRoot.left)
                controls.zipWithNext().forEach { (left, right) ->
                    assertTrue(left.boundsInRoot.right <= right.boundsInRoot.left)
                    assertEquals(left.boundsInRoot.center.y, right.boundsInRoot.center.y, 0f)
                }
                assertEquals(328f, controls.last().boundsInRoot.right, 0f)
                (controls + show).forEach { it.assertTargetSize() }
            }
        }
    }

    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun theLinkAndControlsKeepTheirTouchTargets() = withLiveRowPush { center ->
        for (scale in listOf(1f, 2f)) {
            var plays = 0
            var opens = 0
            var adds = 0
            lateinit var view: View
            val feedTitle = if (scale == 1f) "The Weekend Podcast Show" else "A long show name that wraps across several lines"
            val row = live.copy(feedTitle = feedTitle, feedGuid = "feed-$scale", lines = liveLines(feedTitle))
            lateinit var permission: PushPermission
            withContent({
                view = LocalView.current
                CompositionLocalProvider(LocalPushPermission provides permission) {
                    RowFrame(scale = scale) {
                        LiveSegmentRow(row, false, { plays++ }, { opens++ }, { adds++ }, center, {})
                    }
                }
            }, beforeCreate = { permission = PushPermission(it) }) { nodes ->
                val all = nodes()
                val show = all.text(feedTitle)
                val play = all.named(playName)
                val bell = all.named(pushBellLabel(feedTitle, "en"))
                val add = all.named("Add, $feedTitle")
                listOf(show, play, bell, add).forEach { it.assertTargetSize() }
                val showTarget = show.boundsInRoot
                val layouts = mutableListOf<TextLayoutResult>()
                assertTrue(show.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(layouts))
                if (scale == 1f) {
                    assertTrue(showTarget.overlaps(play.boundsInRoot))
                } else {
                    assertTrue(layouts.single().lineCount > 1)
                }
                view.tap(Offset(showTarget.left + 1f, showTarget.top + 1f))
                view.tap(Offset(showTarget.left + 1f, showTarget.bottom - 1f))
                assertEquals(2, opens)
                for (target in listOf(play, add)) {
                    val bounds = target.boundsInRoot
                    view.tap(Offset(bounds.left + 1f, bounds.top + 1f))
                    view.tap(Offset(bounds.right - 1f, bounds.bottom - 1f))
                }
                fun bellState() = nodes().named(pushBellLabel(feedTitle, "en")).config[SemanticsProperties.ToggleableState]
                val bounds = bell.boundsInRoot
                assertEquals(ToggleableState.Off, bellState())
                view.tap(Offset(bounds.left + 1f, bounds.top + 1f))
                assertEquals(ToggleableState.On, bellState())
                assertEquals(true, runBlocking { center.bell(row.feedGuid) })
                assertTrue(center.state.value.view.bells.any { it.feedGuid == row.feedGuid })
                view.tap(Offset(bounds.right - 1f, bounds.bottom - 1f))
                assertEquals(ToggleableState.Off, bellState())
                assertEquals(false, runBlocking { center.bell(row.feedGuid) })
                assertEquals(2, plays)
                assertEquals(2, adds)
                assertEquals(2, opens)
            }
        }
    }

    @Test fun theShowNameHasOneAccessibilityLinkAcrossItsText() {
        for (title in listOf("Feed title", "The Weekend Podcast Show")) {
            lateinit var view: View
            var opens = 0
            val name = title
            withContent({
                view = LocalView.current
                RowFrame { LiveSegmentRow(live.copy(feedTitle = title, lines = liveLines(title)), false, {}, { opens++ }, {}, null, {}) }
            }) { nodes ->
                val show = nodes().single { it.hasText(name) && SemanticsActions.OnClick in it.config }
                assertFalse(SemanticsProperties.Role in show.config)
                val node = requireNotNull(view.accessibilityNodeProvider.createAccessibilityNodeInfo(show.id))
                val text = node.text as Spanned
                assertEquals(name, text.toString())
                val span = text.getSpans(0, text.length, ClickableSpan::class.java).single()
                assertEquals(0, text.getSpanStart(span))
                assertEquals(name.length, text.getSpanEnd(span))
                span.onClick(view)
                assertEquals(1, opens)
            }
        }
    }

    @Test fun upcomingRowWithoutAFeedNameHasOnlyTheAddAction() {
        var plays = 0
        var opens = 0
        lateinit var view: View
        val upcoming = live.copy(section = LiveTabSection.STARTING_SOON, scheduledStart = 1_800_000_000L,
            showsLiveDot = false, feedTitle = null, canPlay = false,
            lines = rowLines(RowList.LiveItems, RowItem(RowItemKind.LIVE, live = RowLive.Starts(1_800_000_000L)), "en"))
        withContent({
            view = LocalView.current
            RowFrame { LiveSegmentRow(upcoming, false, { plays++ }, { opens++ }, {}, null, {}) }
        }) { nodes ->
            val all = nodes()
            val title = all.single { it.hasText("Live item title") }
            assertEquals(1, all.count { SemanticsActions.OnClick in it.config })
            assertTrue(SemanticsActions.OnClick in all.named("Add, Live item title").config)
            assertFalse(all.any { it.hasDescription(playName) || it.hasDescription(bellName) })
            view.tap(title.boundsInRoot.center)
            assertEquals(0, plays)
            assertEquals(0, opens)
        }
    }

    @Test fun playbackWorksFromTheButtonAndTitleAndSkipsTheShowLinkAndAdded() {
        for (group in listOf(MediumGroup.PODCAST, MediumGroup.MUSIC)) {
            var plays = 0
            var opens = 0
            lateinit var view: View
            withContent({
                view = LocalView.current
                RowFrame { LiveSegmentRow(live.copy(group = group, added = true), false, { plays++ }, { opens++ },
                    {}, null, {}) }
            }) { nodes ->
                val all = nodes()
                val play = all.named(playName)
                val added = all.named(addedName)
                val show = all.text("Feed title")
                assertEquals(setOf(play.id, show.id), all.filter { SemanticsActions.OnClick in it.config }.map { it.id }.toSet())
                assertFalse(SemanticsProperties.Role in added.config)
                assertFalse(all.any { it.hasDescription(addName) })
                assertFalse(all.any { it.hasText("Added") })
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
    }

    @Test fun addAcceptsTapsOnlyWhenActive() {
        for (adding in listOf(false, true)) {
            var plays = 0
            var adds = 0
            lateinit var view: View
            withContent({
                view = LocalView.current
                RowFrame { LiveSegmentRow(live, adding, { plays++ }, {}, { adds++ }, null, {}) }
            }) { nodes ->
                val add = nodes().named(addName)
                assertEquals(adding, SemanticsProperties.Disabled in add.config)
                view.tap(add.boundsInRoot.center)
                assertEquals(if (adding) 0 else 1, adds)
                assertEquals(0, plays)
            }
        }
    }

    @Test fun controlsStackWithLargeTextOrANarrowRow() = withLiveRowPush { center ->
        for ((width, scale) in listOf(328 to 2f, 309 to 1f)) {
            withContent({
                RowFrame(width, scale) { LiveSegmentRow(live, false, {}, {}, {}, center, {}) }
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

    @Test fun anUnknownBellStateOmitsTheBell() = withLiveRowPush(open = false) { center ->
        withContent({ RowFrame { LiveSegmentRow(live, false, {}, {}, {}, center, {}) } }) { nodes ->
            assertFalse(nodes().any { it.hasDescription(bellName) })
        }
    }

    @Test fun aFollowedRowHasOnePlayActionWithA48DpTarget() {
        for (scale in listOf(1f, 2f)) {
            var plays = 0
            lateinit var view: View
            withContent({
                view = LocalView.current
                RowFrame(scale = scale) { FollowedLiveRow(live, { plays++ }, { error("Unexpected open") }) }
            }) { nodes ->
                val all = nodes()
                val play = all.named(playName)
                play.assertTargetSize()
                assertEquals(listOf(play.id), all.filter { SemanticsActions.OnClick in it.config }.map { it.id })
                assertTrue(play.config[SemanticsActions.OnClick].action!!.invoke())
                view.tap(all.text(live.title).boundsInRoot.center)
                assertEquals(2, plays)
            }
        }
    }

    @Test fun aFollowedRowThatCannotPlayHasNoPlayButton() {
        var opens = 0
        withContent({
            RowFrame { FollowedLiveRow(live.copy(canPlay = false), { error("Unexpected play") }, { opens++ }) }
        }) { nodes ->
            val all = nodes()
            assertFalse(all.any { it.hasDescription(playName) })
            assertTrue(all.single { SemanticsActions.OnClick in it.config }.config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(1, opens)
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
}

internal fun withLiveRowPush(open: Boolean = true, check: (PushCenter) -> Unit) {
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
