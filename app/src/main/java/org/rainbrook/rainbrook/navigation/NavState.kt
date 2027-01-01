package org.rainbrook.rainbrook.navigation

import uniffi.musicindex_ffi.SearchListRowTarget

enum class Destination {
    Live, Library, Settings, Search;

    companion object { val start = Live }
}

sealed interface Page {
    data class StationEditor(val id: String?) : Page
    data object AddPrivateFeed : Page
    data object NewPlaylist : Page
    data class PersonalPlaylist(val id: String, val name: String) : Page
    data object Boosts : Page
    data object BoostHistory : Page
    data object AutoBoost : Page
    data object Notifications : Page
    data object Wallet : Page
    data object LibrarySettings : Page
    data object Playback : Page
    data object PlaybackLog : Page
    data object SavedFilter : Page
    data object Node : Page
    data object About : Page
    data object Licenses : Page
    data class LicenseDetail(val index: Int) : Page
    data object Diagnostics : Page
    data class Root(val destination: Destination) : Page
    data class LibraryShow(val feedGuid: String, val title: String) : Page
    data class PrivateRelease(val feedGuid: String, val title: String) : Page
    data class Release(val feedGuid: String, val title: String, val trackGuid: String? = null) : Page
    /** A show page, or an episode page with [trackGuid], in the group podcast (musicindex ADR 0149 R-PODSEARCH-1 item 5). */
    data class Podcast(val feedGuid: String, val trackGuid: String?, val title: String) : Page {
        /** The row target of the crate that gives the open event of this page. */
        val target: SearchListRowTarget get() = if (trackGuid == null) SearchListRowTarget.Show(feedGuid, title)
            else SearchListRowTarget.Episode(feedGuid, trackGuid, title)
    }
    data class Playlist(val feedGuid: String, val title: String) : Page
    data class Curator(val feedGuid: String, val name: String) : Page
    /** With [singles], the page opens at its section of singles (musicindex ADR 0169 R-SINGLES-6 item 4). */
    data class ArtistName(val key: String, val name: String, val singles: Boolean = false) : Page
    data class ArtistPublisher(val feedGuid: String, val name: String, val singles: Boolean = false) : Page
    /** A group of singles of the browse tab Releases (musicindex ADR 0169 R-SINGLES-6). */
    data class Singles(val groupId: String, val artist: String) : Page
}

/** The same page, open at its section of singles when it has that section. */
fun Page.atSingles(): Page = when (this) {
    is Page.ArtistName -> copy(singles = true)
    is Page.ArtistPublisher -> copy(singles = true)
    else -> this
}

/** The groups of the Settings root, in their sequence (ADR 0013 R-NAV-7 item 3). */
object SettingsRows {
    val groups: List<List<Page>> = listOf(
        listOf(Page.LibrarySettings, Page.Playback, Page.SavedFilter),
        listOf(Page.Notifications),
        listOf(Page.Wallet, Page.Boosts),
        listOf(Page.Node, Page.Diagnostics),
        listOf(Page.About),
    )
}

sealed interface NavEffect {
    data class ScrollToTop(val destination: Destination) : NavEffect
}

data class NavResult(
    val state: NavState,
    val handled: Boolean = true,
    val closedPages: List<Any> = emptyList(),
    val effects: List<NavEffect> = emptyList(),
)

data class NavState(
    val selected: Destination = Destination.start,
    val stacks: Map<Destination, List<Page>> = Destination.entries.associateWith { listOf(Page.Root(it)) },
    val playerOpen: Boolean = false,
) {
    init {
        require(stacks.keys == Destination.entries.toSet())
        require(stacks.all { (destination, pages) -> pages.firstOrNull() == Page.Root(destination) })
    }

    fun select(destination: Destination): NavResult {
        if (destination != selected) return NavResult(copy(selected = destination))
        val stack = stacks.getValue(selected)
        return if (stack.size > 1) NavResult(
            copy(stacks = stacks + (selected to stack.take(1))), closedPages = stack.drop(1).reversed(),
        ) else NavResult(this, effects = listOf(NavEffect.ScrollToTop(destination)))
    }

    fun push(page: Page) = copy(stacks = stacks + (selected to (stacks.getValue(selected) + page)))
    fun openPlayer() = copy(playerOpen = true)
    /**
     * Opens the wallet screen in Settings, at the place where the Settings root opens it. A boost tap with no
     * wallet uses it (operator request of 2026-12-20, task boost-wallet-001).
     */
    fun openWallet(): NavState = openSettings(Page.Wallet)

    fun openNotifications(): NavState = openSettings(Page.Notifications)

    private fun openSettings(page: Page): NavState {
        val stack = stacks.getValue(Destination.Settings)
        val settings = if (stack.last() == page) stack else stack + page
        return copy(selected = Destination.Settings, stacks = stacks + (Destination.Settings to settings), playerOpen = false)
    }
    /** Shows the Live root, which has **Add Station** (Rainbrook ADR 0029 Decision 3). */
    fun openLive(): NavResult {
        val stack = stacks.getValue(Destination.Live)
        return NavResult(copy(selected = Destination.Live, stacks = stacks + (Destination.Live to stack.take(1)),
            playerOpen = false), closedPages = stack.drop(1).reversed())
    }
    fun openLiveShow(page: Page): NavResult {
        val stack = stacks.getValue(Destination.Live)
        val index = stack.indexOfLast {
            when (page) {
                is Page.Release -> it is Page.Release && it.feedGuid == page.feedGuid && it.trackGuid == page.trackGuid
                is Page.Podcast -> it is Page.Podcast && it.feedGuid == page.feedGuid && it.trackGuid == page.trackGuid
                else -> it == page
            }
        }
        val live = if (index >= 0) stack.take(index + 1) else stack + page
        val closed = if (index >= 0) stack.drop(index + 1).reversed() else emptyList()
        return NavResult(copy(selected = Destination.Live, stacks = stacks + (Destination.Live to live),
            playerOpen = false), closedPages = closed)
    }

    fun closePersonalPlaylist(destination: Destination, id: String): NavResult {
        val stack = stacks.getValue(destination)
        val closed = stack.filter { it is Page.PersonalPlaylist && it.id == id }
        return NavResult(copy(stacks = stacks + (destination to (stack - closed.toSet()))),
            closedPages = closed.asReversed())
    }

    fun openRestoredPlaylist(page: Page.PersonalPlaylist): NavResult {
        val stack = stacks.getValue(Destination.Library)
        val index = stack.indexOfFirst { it is Page.PersonalPlaylist && it.id == page.id }
        val pages = if (index >= 0) stack.take(index + 1) else stack + page
        val closed = if (index >= 0) stack.drop(index + 1).asReversed() else emptyList()
        return NavResult(copy(selected = Destination.Library, stacks = stacks + (Destination.Library to pages),
            playerOpen = false), closedPages = closed)
    }

    fun closePlayer() = copy(playerOpen = false)
    fun back(): NavResult = when {
        playerOpen -> NavResult(closePlayer())
        stacks.getValue(selected).size > 1 -> {
            val stack = stacks.getValue(selected)
            NavResult(copy(stacks = stacks + (selected to stack.dropLast(1))), closedPages = listOf(stack.last()))
        }
        selected != Destination.start -> NavResult(copy(selected = Destination.start))
        else -> NavResult(this, handled = false)
    }

    fun visibleEntries(): List<Page> = stacks.getValue(Destination.start) +
        if (selected == Destination.start) emptyList() else stacks.getValue(selected)

    fun encode(): List<String> = buildList {
        add("nav3")
        add(selected.name)
        add(playerOpen.toString())
        Destination.entries.forEach { destination ->
            val pages = stacks.getValue(destination)
            add(pages.size.toString())
            pages.forEach { page ->
                when (page) {
                    Page.AddPrivateFeed -> add("addPrivateFeed")
                    Page.NewPlaylist -> add("newPlaylist")
                    is Page.PersonalPlaylist -> { add("personalPlaylist"); add(page.id); add(page.name) }
                    Page.SavedFilter -> add("savedFilter")
                    Page.Node -> add("node")
                    Page.About -> add("about")
                    Page.Licenses -> add("licenses")
                    is Page.LicenseDetail -> { add("licenseDetail"); add(page.index.toString()) }
                    Page.Diagnostics -> add("diagnostics")
                    Page.Boosts -> add("boosts")
                    Page.BoostHistory -> add("boostHistory")
                    Page.AutoBoost -> add("autoBoost")
                    Page.Notifications -> add("notifications")
                    Page.Wallet -> add("wallet")
                    Page.LibrarySettings -> add("librarySettings")
                    Page.Playback -> add("playback")
                    Page.PlaybackLog -> add("playbackLog")
                    is Page.StationEditor -> { add("stationEditor"); add(page.id.orEmpty()) }
                    is Page.Root -> { add("root"); add(page.destination.name) }
                    is Page.LibraryShow -> { add("libraryShow"); add(page.feedGuid); add(page.title) }
                    is Page.PrivateRelease -> { add("privateRelease"); add(page.feedGuid); add(page.title) }
                    is Page.Release -> {
                        add(if (page.trackGuid == null) "release" else "releaseTrack")
                        add(page.feedGuid)
                        add(page.title)
                        page.trackGuid?.let { add(it) }
                    }
                    is Page.Podcast -> { add("podcast"); add(page.feedGuid); add(page.trackGuid.orEmpty()); add(page.title) }
                    is Page.Playlist -> { add("playlist"); add(page.feedGuid); add(page.title) }
                    is Page.Curator -> { add("curator"); add(page.feedGuid); add(page.name) }
                    is Page.ArtistName -> { add(if (page.singles) "artistNameSingles" else "artistName"); add(page.key); add(page.name) }
                    is Page.ArtistPublisher -> {
                        add(if (page.singles) "artistPublisherSingles" else "artistPublisher")
                        add(page.feedGuid)
                        add(page.name)
                    }
                    is Page.Singles -> { add("singles"); add(page.groupId); add(page.artist) }
                }
            }
        }
    }

    companion object {
        fun decode(values: List<String>): NavState = runCatching {
            val iterator = values.iterator()
            require(iterator.next() == "nav3")
            val selected = Destination.valueOf(iterator.next())
            val playerOpen = iterator.next().toBooleanStrict()
            val stacks = Destination.entries.associateWith {
                val count = iterator.next().toInt()
                require(count in 1..values.size)
                List(count) {
                    when (iterator.next()) {
                        "addPrivateFeed" -> Page.AddPrivateFeed
                        "newPlaylist" -> Page.NewPlaylist
                        "personalPlaylist" -> Page.PersonalPlaylist(iterator.next(), iterator.next())
                        "savedFilter" -> Page.SavedFilter
                        "node" -> Page.Node
                        "about" -> Page.About
                        "licenses" -> Page.Licenses
                        "licenseDetail" -> Page.LicenseDetail(iterator.next().toInt())
                        "diagnostics" -> Page.Diagnostics
                        "boosts" -> Page.Boosts
                        "boostHistory" -> Page.BoostHistory
                        "autoBoost" -> Page.AutoBoost
                        "notifications" -> Page.Notifications
                        "wallet" -> Page.Wallet
                        "librarySettings" -> Page.LibrarySettings
                        "playback" -> Page.Playback
                        "playbackLog" -> Page.PlaybackLog
                        "stationEditor" -> Page.StationEditor(iterator.next().ifEmpty { null })
                        "root" -> Page.Root(Destination.valueOf(iterator.next()))
                        "libraryShow" -> Page.LibraryShow(iterator.next(), iterator.next())
                        "privateRelease" -> Page.PrivateRelease(iterator.next(), iterator.next())
                        "release" -> Page.Release(iterator.next(), iterator.next())
                        "releaseTrack" -> Page.Release(iterator.next(), iterator.next(), iterator.next())
                        "podcast" -> Page.Podcast(iterator.next(), iterator.next().ifEmpty { null }, iterator.next())
                        "playlist" -> Page.Playlist(iterator.next(), iterator.next())
                        "curator" -> Page.Curator(iterator.next(), iterator.next())
                        "artistName" -> Page.ArtistName(iterator.next(), iterator.next())
                        "artistNameSingles" -> Page.ArtistName(iterator.next(), iterator.next(), singles = true)
                        "artistPublisher" -> Page.ArtistPublisher(iterator.next(), iterator.next())
                        "artistPublisherSingles" -> Page.ArtistPublisher(iterator.next(), iterator.next(), singles = true)
                        "singles" -> Page.Singles(iterator.next(), iterator.next())
                        else -> error("Unknown page")
                    }
                }
            }
            require(!iterator.hasNext())
            NavState(selected, stacks, playerOpen)
        }.getOrElse { NavState() }
    }
}
