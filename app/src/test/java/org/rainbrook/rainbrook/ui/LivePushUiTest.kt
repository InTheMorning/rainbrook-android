package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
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
import org.unifiedpush.android.connector.FailedReason
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LivePushUiTest {
    private val live = LiveTabRow(isExplicit = false, group = MediumGroup.MUSIC, status = "live", added = false,
        id = "live-item", section = LiveTabSection.LIVE_NOW, feedGuid = "feed", title = "Live item title",
        feedTitle = "Feed title", imageUrl = null, scheduledStart = null, scheduledEnd = null,
        streamUrl = "https://stream.example/live", candidates = emptyList(), liveValues = emptyList(),
        showsLiveDot = true, canPlay = true, versions = emptyList())
    private val station = StationRow(stream = "https://stream.example/live", alternateStream = null, id = "station",
        kind = StationKind.Feed(MediumGroup.MUSIC, "station-feed"), name = "Station", imageUrl = null, state = StationState.Unread,
        candidates = emptyList(), versions = emptyList(), liveValues = emptyList(), trackInfo = null,
        canPlay = true, showsLiveDot = false)

    private fun SemanticsNode.descriptions() = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    private fun SemanticsNode.texts() = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    private fun SemanticsNode.isSwitch() = config.getOrNull(SemanticsProperties.Role) == Role.Switch

    /** At 360 dp, the pill of a bell shows the full show name, and **Undo** stays in view (ADR 0139 R-NOTICE-2 item 9). */
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) fun theBellPillDoesNotCutTheShowName() {
        val texts = mapOf(
            "Notifications on for Homegrown Hits Radio" to 2,
            "Notifications on for The Long Saturday Night Homegrown Hits Radio Show" to 3,
        )
        texts.forEach { (text, lines) ->
            withContent({ Box(Modifier.width(328.dp)) { UndoPill(Pill(1u, text, 1u, "Undo", null)) {} } }) { nodes ->
                val layouts = mutableListOf<TextLayoutResult>()
                nodes().single { text in it.texts() }.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
                val layout = layouts.single()
                assertEquals(lines, layout.lineCount)
                assertFalse(layout.hasVisualOverflow)
                assertFalse(layout.isLineEllipsized(lines - 1))
                val undo = nodes().single { "Undo" in it.texts() && SemanticsActions.OnClick in it.config }
                val density = undo.layoutInfo.density.density
                val bounds = undo.boundsInRoot
                assertTrue("$bounds", bounds.width >= 48 * density && bounds.height >= 48 * density)
                assertTrue("$bounds", bounds.left >= 0 && bounds.right <= 328 * density)
                // The bounds are cut at the parent, so the full size proves that no part is out of view.
                assertEquals(undo.size.width.toFloat(), bounds.width, 1f)
            }
        }
    }

    @Test fun onlyAnEligibleRowHasABellBetweenTheLabelAndAdd() {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val store = object : PushTextStore {
            override fun read(): String? = null
            override fun write(text: String?) = Unit
        }
        val center = PushCenter(scope, object : PushTime {
            override fun elapsedMs() = 0uL
            override fun unixSeconds() = 1800000000L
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
            center.opened()
            for (fontScale in listOf(1f, 2f)) {
                withContent(content = {
                    CompositionLocalProvider(LocalDensity provides Density(1f, fontScale)) {
                        Box(Modifier.width(360.dp)) {
                            Column {
                                LiveTabItemRow(live, true, false, {}, {}, {}, center, {}) { _, _, _ -> }
                                LiveTabItemRow(live.copy(feedGuid = "private:feed", title = "Private item"),
                                    true, false, {}, {}, {}, center, {}) { _, _, _ -> }
                                LiveTabItemRow(live.copy(feedTitle = "Followed feed", title = "Followed item"),
                                    false, false, {}, {}, {}, center, {}) { _, _, _ -> }
                                StationListRow(station, false, {}, {}, {}, {})
                            }
                        }
                    }
                }) { nodes ->
                    val initial = nodes()
                    val bell = initial.single { it.isSwitch() }
                    assertEquals(listOf(pushBellLabel("Feed title", "en")), bell.descriptions())
                    assertEquals(if (fontScale == 1f) ToggleableState.Off else ToggleableState.On,
                        bell.config[SemanticsProperties.ToggleableState])
                    val add = initial.single { "Add, Live item title" in it.descriptions() }
                    val label = initial.first { "Live item title" in it.texts() }
                    if (fontScale == 1f) assertTrue(label.boundsInRoot.right <= bell.boundsInRoot.left)
                    // The label plays the row. The glyph gives no second TalkBack stop.
                    assertTrue(initial.none { "Play" in it.descriptions() })
                    assertTrue(bell.boundsInRoot.right <= add.boundsInRoot.left)
                    assertTrue(add.boundsInRoot.right <= 360)
                    assertTrue(initial.any { "Live item title" in it.texts() && it.boundsInRoot.width >= 100 })
                    assertTrue(initial.none { station.stream in it.texts() })
                    if (fontScale == 1f) {
                        runBlocking { assertTrue(center.setBell("feed", true, MediumGroup.MUSIC, "Feed title")) }
                        assertEquals(ToggleableState.On, nodes().single { it.isSwitch() }.config[SemanticsProperties.ToggleableState])
                    }
                }
            }
        } finally {
            scope.cancel()
        }
    }

    @Test fun liveTabItemRowOpensAnUpcomingItemAndPlaysAnEligibleItem() {
        var plays = 0
        var opens = 0
        val upcoming = live.copy(section = LiveTabSection.STARTING_SOON, canPlay = false, showsLiveDot = false)
        withContent({
            Column {
                LiveTabItemRow(upcoming, false, false, { plays++ }, { opens++ }, {}, null, {}) { _, _, _ -> }
                LiveTabItemRow(live, false, false, { plays++ }, { opens++ }, {}, null, {}) { _, _, _ -> }
            }
        }) { nodes ->
            val labels = nodes().filter { "Live item title" in it.texts() && SemanticsActions.OnClick in it.config }
            assertEquals(2, labels.size)
            assertTrue(labels[0].config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(0, plays)
            assertEquals(1, opens)
            assertTrue(labels[1].config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(1, plays)
            assertEquals(1, opens)
        }
    }

    @Test fun notificationsShowsTheCauseInactiveSwitchesAndStoredBells() {
        val bell = PushBell("feed", MediumGroup.PODCAST, "Feed title")
        val view = PushView(true, false, false, emptyList(), true, listOf(bell))
        val footer = "Rainbrook sends a notification when a show goes live."
        val noService = "This phone has no push service."
        val noNode = "This node sends no notifications."
        for ((known, node, note) in listOf(Triple(false, false, null), Triple(true, false, noNode), Triple(true, true, noService))) {
            val removed = mutableListOf<PushBell>()
            val state = PushState(view.copy(nodeHasPush = node), nodeKnown = known)
            withContent(content = { NotificationsScreen(state, {}, {}, {}, { removed.add(it) }, {}) }) { nodes ->
                val all = nodes()
                assertEquals(noNode == note, all.any { it.texts().any { text -> text.startsWith(noNode) } })
                assertEquals(noService == note, all.any { it.texts().any { text -> text.startsWith(noService) } })
                val switches = all.filter { it.isSwitch() }
                assertEquals(2, switches.size)
                assertTrue(switches.all { it.config.contains(SemanticsProperties.Disabled) })
                assertTrue(all.any { "Shows with the bell on" in it.texts() })
                assertTrue(all.any { bell.title in it.texts() })
                assertTrue(all.any { it.texts().any { text -> text.startsWith(footer) } })
                val remove = all.single { "Remove notifications for Feed title" in it.descriptions() }
                assertTrue(remove.config[SemanticsActions.OnClick].action!!.invoke())
                assertEquals(listOf(bell), removed)
            }
        }
    }

    @Test fun notificationsShowsThePushServiceAndLetsThePersonPick() {
        val ready = PushState(view = PushView(true, true, false, emptyList(), true, emptyList()),
            nodeKnown = true, hasPushService = true, serviceName = "ntfy")
        val setup = ready.copy(needsSetup = true)
        val unselected = ready.copy(serviceName = null)
        val absent = unselected.copy(hasPushService = false)
        for ((state, rowTexts) in listOf(
            ready to listOf("Push service", "ntfy"),
            setup to listOf("ntfy", "Needs a step in ntfy", "Change"),
            unselected to listOf("Push service"),
            absent to emptyList(),
        )) {
            var picks = 0
            withContent(content = { NotificationsScreen(state, {}, {}, {}, {}, { picks++ }) }) { nodes ->
                val all = nodes()
                val rows = all.filter {
                    SemanticsActions.OnClick in it.config && it.texts().any { word -> word in listOf("Push service", "ntfy") }
                }
                if (rowTexts.isEmpty()) {
                    assertTrue(rows.isEmpty())
                    assertTrue(all.none { "Push service" in it.texts() })
                } else {
                    val row = rows.single()
                    assertEquals(rowTexts, row.texts())
                    assertTrue(row.config[SemanticsActions.OnClick].action!!.invoke())
                    assertEquals(1, picks)
                }
                if (state.needsSetup) {
                    val note = "ntfy cannot deliver notifications now. Open ntfy and complete its setup."
                    assertTrue(all.any { note in it.texts() && SemanticsProperties.LiveRegion in it.config })
                    assertTrue(all.any { it.texts() == listOf("Push service") })
                    val switches = all.filter { it.isSwitch() }
                    assertEquals(2, switches.size)
                    assertTrue(switches.none { SemanticsProperties.Disabled in it.config })
                }
            }
        }
    }

    @Test fun messagePillShowsTheMessageAndRunsTheAction() {
        var opened = 0
        val message = "Notifications are not ready"
        withContent({ MessagePill(message, "Settings") { opened++ } }) { nodes ->
            val all = nodes()
            assertTrue(all.any { message in it.texts() && SemanticsProperties.LiveRegion in it.config })
            val action = all.single { "Settings" in it.texts() && SemanticsActions.OnClick in it.config }
            assertTrue(action.config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(1, opened)
        }
    }

    @Test fun removingANotificationSendsItsFeedGuidToBellOff() = withPushCenter { center ->
        var permission: PushPermission? = null
        val bellOff = mutableListOf<String>()
        runBlocking { assertTrue(center.setBell("feed", true, MediumGroup.PODCAST, "Feed title")) }
        withContent(content = { NotificationsScreen(center, permission, {}, bellOff::add, {}) },
            beforeCreate = { permission = PushPermission(it) }) { nodes ->
            val remove = nodes().single { "Remove notifications for Feed title" in it.descriptions() }
            assertTrue(remove.config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(listOf("feed"), bellOff)
        }
    }

    @Test fun aBellKeepsItsValueAndCallsTheSetupNotice() = withPushCenter { center ->
        runBlocking { assertTrue(center.setBell("feed", true, MediumGroup.MUSIC, "Feed title")) }
        center.registrationFailed(FailedReason.ACTION_REQUIRED)
        assertTrue(center.state.value.needsSetup)
        var permission: PushPermission? = null
        var notices = 0
        withContent(content = {
            CompositionLocalProvider(LocalPushPermission provides permission, LocalPushNotReady provides { notices++ }) {
                LiveFeedBell(center, "feed", MediumGroup.MUSIC, "Feed title", {}, { _, _, _ ->
                    error("Unexpected bell change.")
                })
            }
        }, beforeCreate = { permission = PushPermission(it) }) { nodes ->
            fun bell() = nodes().single { it.isSwitch() }
            assertEquals(ToggleableState.On, bell().config[SemanticsProperties.ToggleableState])
            assertTrue(bell().config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(1, notices)
            assertEquals(ToggleableState.On, bell().config[SemanticsProperties.ToggleableState])
        }
    }

    private fun withPushCenter(check: (PushCenter) -> Unit) {
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val store = object : PushTextStore {
            override fun read(): String? = null
            override fun write(text: String?) = Unit
        }
        val center = PushCenter(scope, object : PushTime {
            override fun elapsedMs() = 0uL
            override fun unixSeconds() = 1800000000L
        }, PushRequests {
            if (it.method == PushMethod.GET) {
                PushReply(200u, null, """{"vapid_key":"test-key","max_feeds":1}""".toByteArray())
            } else null
        }, store, store, object : PushServices {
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
            center.opened()
            check(center)
        } finally {
            scope.cancel()
        }
    }
}
