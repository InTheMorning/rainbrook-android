package org.rainbrook.rainbrook.ui

import android.Manifest
import android.app.NotificationManager
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.unifiedpush.android.connector.FailedReason
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LivePushUiTest {
    private val live = LiveTabRow(isExplicit = false, group = MediumGroup.MUSIC, status = "live", added = false,
        id = "live-item", section = LiveTabSection.LIVE_NOW, feedGuid = "feed", title = "Live item title",
        feedTitle = "Feed title", imageUrl = null, scheduledStart = null, scheduledEnd = null,
        streamUrl = "https://stream.example/live", candidates = emptyList(), liveValues = emptyList(),
        showsLiveDot = true, canPlay = true, versions = emptyList(),
        lines = liveLines("Feed title"))
    private val station = StationRow(stream = "https://stream.example/live", alternateStream = null, id = "station",
        kind = StationKind.Feed(MediumGroup.MUSIC, "station-feed"), name = "Station", imageUrl = null, state = StationState.Unread,
        candidates = emptyList(), versions = emptyList(), liveValues = emptyList(), trackInfo = null,
        canPlay = true, showsLiveDot = false)

    private fun liveLines(feed: String) =
        rowLines(RowList.LiveItems, RowItem(RowItemKind.LIVE, feedTitle = feed, live = RowLive.Now), "en")

    private fun SemanticsNode.descriptions() = config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
    private fun SemanticsNode.texts() = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
    private fun SemanticsNode.isSwitch() = config.getOrNull(SemanticsProperties.Role) == Role.Switch

    @Test fun onlyAnEligibleRowHasABellBetweenPlayAndAdd() {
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
                                LiveSegmentRow(live, false, {}, {}, {}, center, {})
                                LiveSegmentRow(live.copy(feedGuid = "private:feed", feedTitle = "Private feed",
                                    title = "Private item", lines = liveLines("Private feed")), false, {}, {}, {}, center, {})
                                FollowedLiveRow(live.copy(feedTitle = "Followed feed", title = "Followed item",
                                    lines = liveLines("Followed feed")), {}, {})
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
                    val title = initial.single { "Live item title" in it.texts() }
                    val play = initial.single { "Play, Live item title" in it.descriptions() }
                    val add = initial.single { "Add, Feed title" in it.descriptions() }
                    assertTrue(initial.any { "Add, Private feed" in it.descriptions() })
                    val followedPlay = initial.single { "Play, Followed item" in it.descriptions() }
                    assertTrue(SemanticsActions.OnClick in followedPlay.config)
                    assertTrue(initial.none { "Add, Followed feed" in it.descriptions() })
                    assertTrue(initial.none { "Followed item" in it.texts() && SemanticsActions.OnClick in it.config })
                    assertTrue(play.boundsInRoot.right <= bell.boundsInRoot.left)
                    assertTrue(bell.boundsInRoot.right <= add.boundsInRoot.left)
                    assertTrue(add.boundsInRoot.right <= 360)
                    assertTrue(title.boundsInRoot.bottom <= play.boundsInRoot.top)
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

    @Test fun followedLiveRowOpensAnUpcomingItemAndPlaysAnEligibleItem() {
        var plays = 0
        var opens = 0
        val upcoming = live.copy(section = LiveTabSection.STARTING_SOON, canPlay = false, showsLiveDot = false)
        withContent({
            Column {
                FollowedLiveRow(upcoming, { plays++ }, { opens++ })
                FollowedLiveRow(live, { plays++ }, { opens++ })
            }
        }) { nodes ->
            val labels = nodes().filter { "Live item title" in it.texts() && SemanticsActions.OnClick in it.config }
            val open = labels.single()
            val play = nodes().single { "Play, Live item title" in it.descriptions() }
            assertTrue(open.config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(0, plays)
            assertEquals(1, opens)
            assertTrue(play.config[SemanticsActions.OnClick].action!!.invoke())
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
        val setup = ready.copy(problem = PushProblem.SETUP)
        val noAnswer = ready.copy(problem = PushProblem.NO_ANSWER)
        val unselected = ready.copy(serviceName = null)
        val absent = unselected.copy(hasPushService = false)
        for ((state, rowTexts) in listOf(
            ready to listOf("Push service", "ntfy"),
            setup to listOf("ntfy", "Needs a step in ntfy", "Change"),
            noAnswer to listOf("ntfy", "Needs a step in ntfy", "Change"),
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
                    val note = when (state.problem) {
                        PushProblem.SETUP -> "ntfy cannot deliver notifications now. Open ntfy and complete its setup."
                        PushProblem.NO_ANSWER -> "ntfy cannot deliver notifications now. Open ntfy one time."
                        null -> error("Missing push problem")
                    }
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

    @Test fun aPillWithNoActionHasEqualMargins() {
        val message = "Your history is empty."
        withContent({
            Box(Modifier.testTag("pill")) { MessagePill(message, action = null) {} }
        }) { nodes ->
            val all = nodes()
            val pill = all.single { it.config.getOrNull(SemanticsProperties.TestTag) == "pill" }.boundsInRoot
            val text = all.single { message in it.texts() }.boundsInRoot
            assertTrue(text.left > pill.left)
            assertEquals(text.left - pill.left, pill.right - text.right, 1f)
        }
    }

    @Test fun removingANotificationClearsTheBell() = withPushCenter { center ->
        var permission: PushPermission? = null
        runBlocking { assertTrue(center.setBell("feed", true, MediumGroup.PODCAST, "Feed title")) }
        withContent(content = { NotificationsScreen(center, permission, {}, {}) },
            beforeCreate = { permission = PushPermission(it) }) { nodes ->
            val remove = nodes().single { "Remove notifications for Feed title" in it.descriptions() }
            assertTrue(remove.config[SemanticsActions.OnClick].action!!.invoke())
            assertTrue(center.state.value.view.bells.isEmpty())
        }
    }

    @Test fun eachBellChangeShowsNoUndo() = withPushCenter { center ->
        var permission: PushPermission? = null
        withContent(content = {
            CompositionLocalProvider(LocalPushPermission provides permission) {
                LiveFeedBell(center, "feed", MediumGroup.MUSIC, "Feed title", {})
            }
        }, beforeCreate = {
            shadowOf(it).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
            shadowOf(it.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(true)
            permission = PushPermission(it)
        }) { nodes ->
            for (expected in listOf(ToggleableState.On, ToggleableState.Off)) {
                val bell = nodes().single { it.isSwitch() }
                assertTrue(bell.config[SemanticsActions.OnClick].action!!.invoke())
                val changed = nodes()
                assertEquals(expected, changed.single { it.isSwitch() }.config[SemanticsProperties.ToggleableState])
                assertTrue(changed.none { "Undo" in it.texts() || SemanticsProperties.LiveRegion in it.config })
            }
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
                LiveFeedBell(center, "feed", MediumGroup.MUSIC, "Feed title", {})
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
