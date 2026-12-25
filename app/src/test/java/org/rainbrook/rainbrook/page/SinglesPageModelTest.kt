package org.rainbrook.rainbrook.page

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uniffi.musicindex_ffi.*

/** The kept value of the page of a group (musicindex ADR 0169 R-SINGLES-6 item 6). */
@OptIn(ExperimentalCoroutinesApi::class)
class SinglesPageModelTest {
    private val list = RecentFeedsList("https://node.example")

    private fun load(vararg guids: String) {
        list.update(RecentFeedsEvent.Open(RecentFeedsQuery(null, null, null, releases = ReleaseFilter.ALL)))
            .filterIsInstance<ListEffect.Send>().forEach { send ->
                val rows = guids.joinToString(",") { """{"feed_guid":"$it","title":"$it","feed_url":"https://feed.example/$it",
                    "copy_count":0,"created_at":0,"updated_at":0,"explicit":false,"episode_count":1,"newest_item_at":100,
                    "release_artist":"Ada"}""" }
                list.update(RecentFeedsEvent.Response(send.request, 200u, null, """{"data":[$rows],
                    "pagination":{"has_more":false,"cursor":null},"meta":{"api_version":"1","node_pubkey":"node"}}""".toByteArray(), 0u))
            }
    }

    @Test fun theOpenPageKeepsItsRowsAndTakesTheTextsOfANewLanguage() = runTest {
        load("a", "b", "c")
        val language = MutableStateFlow("en")
        val model = SinglesPageModel("singles:a", { id, tag -> list.singlesPage(id, null, tag) }, backgroundScope, language)
        runCurrent()
        assertEquals("Play 3 Singles", model.views.value!!.playLabel)
        language.value = "fr"
        runCurrent()
        assertEquals("Lire 3 singles", model.views.value!!.playLabel)
        list.update(RecentFeedsEvent.Open(RecentFeedsQuery(null, null, null, releases = ReleaseFilter.SINGLES)))
        load("a", "b", "c", "d")
        language.value = "en"
        runCurrent()
        assertEquals(listOf("a", "b", "c"), model.views.value!!.rows.map { it.feedGuid })
        assertFalse(model.missing.value)
    }

    @Test fun aGroupThatIsNotInTheListIsMissing() = runTest {
        val model = SinglesPageModel("singles:a", { _, _ -> null }, backgroundScope, MutableStateFlow("en"))
        runCurrent()
        assertTrue(model.missing.value)
    }
}
