package org.rainbrook.rainbrook.ui

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.BroadcastFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.mutableStateOf
import kotlinx.coroutines.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.AnnotatedString
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.boost.BoostSettingsModel
import org.rainbrook.rainbrook.boost.FakeLimit
import org.rainbrook.rainbrook.boost.FakeOverrides
import org.rainbrook.rainbrook.boost.FakeSettings
import org.rainbrook.rainbrook.boost.BoostText
import org.rainbrook.rainbrook.boost.ManualBoostOutcome
import org.rainbrook.rainbrook.boost.retryableHistoryEntry
import org.rainbrook.rainbrook.boost.retryableHistoryPart
import org.rainbrook.rainbrook.wallet.QrScannerContent
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import uniffi.musicindex_ffi.*

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ManualBoostSemanticsTest {
    // With no wallet, the buttons are active and open the wallet screen. With a wallet and no manual target, they are
    // not active (operator request of 2026-12-20, task boost-wallet-001).
    @Test fun buttonsAreActiveWithNoWalletOrWithAManualTarget() {
        for (wallet in listOf(false, true)) for (target in listOf(false, true)) {
            withContent({
                Column {
                    AutoBoostHeartView(AutoBoostHeart(0.0, null, "Auto-boost"), wallet, hasManualTarget = target)
                    MiniBoostButton(wallet, target) {}
                }
            }) { nodes ->
                val buttons = nodes().filter { it.config.getOrNull(SemanticsProperties.ContentDescription) == listOf("Boost") }
                assertEquals(2, buttons.size)
                buttons.forEach {
                    assertEquals(wallet && !target, it.config.contains(SemanticsProperties.Disabled))
                    assertEquals(!wallet, it.config.getOrNull(SemanticsProperties.StateDescription).orEmpty()
                        .endsWith("Set up a wallet to boost"))
                    assertTrue(it.config.contains(SemanticsActions.OnClick))
                    // The emulator walk heard "Boost. Boost." The button reads its name one time.
                    assertTrue(it.config.getOrNull(SemanticsProperties.Text).isNullOrEmpty())
                }
            }
        }
    }

    // The mini player showed the word "Boost" (operator defect of 2026-12-25). A button with a word is wider than 48 dp.
    @Test fun miniBoostButtonIsAnIcon() = withContent({ MiniBoostButton(true, true) {} }) { nodes ->
        val density = RuntimeEnvironment.getApplication().resources.displayMetrics.density
        val button = nodes().single { it.config.getOrNull(SemanticsProperties.ContentDescription) == listOf("Boost") }
        assertEquals("ADR 0012 R-LOOK-6 item 2: the mini player shows the boost heart and no word. " +
            "Draw BoostHeartSymbol in a 48 dp button.", 48 * density, button.boundsInRoot.width, 0.5f)
    }

    // The player heart stayed blue with a wallet and no manual target (defect of 2026-12-25).
    @Test fun heartIsGrayWhenItIsNotActive() {
        for (colors in listOf(lightColorScheme(), darkColorScheme())) {
            assertEquals("docs/tasks/boost-wallet-task-001.md, Design item 2: a heart that is not active is gray.",
                colors.onSurface.copy(alpha = 0.38f), boostHeartColor(colors, walletConnected = true, hasManualTarget = false))
            for (target in listOf(false, true)) {
                assertEquals(colors.onSurfaceVariant, boostHeartColor(colors, walletConnected = false, hasManualTarget = target))
            }
            assertEquals(colors.primary, boostHeartColor(colors, walletConnected = true, hasManualTarget = true))
        }
    }

    @Test fun routesKeepBindingOrderAndExpandAddress() {
        val payload = requireNotNull(decodeLiveValue("""{"title":"Song","eventGuid":"event","blockGuid":"block","value":{"destinations":[{"name":"Artist","type":"node","address":"${"02" + "11".repeat(32)}","split":80},{"name":"Producer","type":"lnaddress","address":"producer@merchant.io","split":20},{"name":"Service","type":"lnaddress","address":"service@merchant.io","split":5,"fee":true}]}}""".toByteArray()))
        val preview = boostManualPreview(1000, payload.destinations)
        val routes = boostRoutes(preview.shares, "en")
        assertTrue(routes.groups.flatMap { it.rows }.any { it.fee })
        val target = ManualBoostTarget.OnDemand("Song", "Artist", payload)
        withContent({ BoostRoutes(preview, target, 1000) }) { nodes ->
            fun texts() = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { text -> text.text } }
            assertTrue(texts().contains(routes.namesLine))
            val expected = routes.groups.flatMap { group -> listOf(group.title) + group.rows.map { it.name } }
            val shown = texts().filter { it in expected }
            assertEquals(expected, shown)
            assertTrue(nodes().any { it.config.getOrNull(SemanticsProperties.ContentDescription) == listOf(routes.accessibilityName) })
            val row = routes.groups.first().rows.first()
            val node = nodes().first { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == row.name } }
            assertTrue(node.config[SemanticsActions.OnClick].action!!.invoke())
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(64))
            assertTrue(texts().toString(), texts().contains(row.fullAddress))
            val copy = requireNotNull(nodes().firstOrNull { it.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "Copy" } }) { texts().toString() }
            // Rainbrook audit A5 of d268159: the Android minimum touch target is 48 dp.
            val density = org.robolectric.RuntimeEnvironment.getApplication().resources.displayMetrics.density
            assertTrue(copy.touchBoundsInRoot.toString(), copy.touchBoundsInRoot.height >= 48 * density - 0.5f)
            assertTrue(copy.touchBoundsInRoot.toString(), copy.touchBoundsInRoot.width >= 48 * density - 0.5f)
            assertTrue(copy.config[SemanticsActions.OnClick].action!!.invoke())
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(64))
            val clipboard = org.robolectric.RuntimeEnvironment.getApplication()
                .getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
            assertEquals(row.fullAddress, clipboard.primaryClip!!.getItemAt(0).text.toString())
        }
    }

    // Rainbrook audit A1 and A2 of d268159, Rainbrook ADR 0048 item 26: the Boost message field has its label as
    // the accessibility name, and it takes no input with no wallet. TalkBack reads the Disabled property.
    @Test fun boostMessageFieldHasLabelAndNeedsWallet() {
        for (wallet in listOf(false, true)) {
            val model = org.rainbrook.rainbrook.boost.BoostSettingsModel(org.rainbrook.rainbrook.boost.FakeSettings(),
                org.rainbrook.rainbrook.boost.FakeLimit(), org.rainbrook.rainbrook.boost.FakeOverrides())
            withContent({ BoostsScreen(model, wallet, {}, {}, {}, {}) }) { nodes ->
                val field = nodes().single { node -> node.config.contains(SemanticsProperties.EditableText) &&
                    node.config.getOrNull(SemanticsProperties.ContentDescription) == listOf("Boost message") }
                assertEquals(!wallet, field.config.contains(SemanticsProperties.Disabled))
                assertEquals(wallet, field.config.contains(SemanticsActions.SetText))
                val history = requireNotNull(nodes().withText("Boost history"))
                assertEquals(!wallet, history.config.contains(SemanticsProperties.Disabled))
            }
        }
    }

    // musicindex ADR 0145 R-ABOUT-5 items 6 to 8.
    @Test fun boostsScreenShowsTheNameSectionFirst() {
        val context = RuntimeEnvironment.getApplication()
        val order = listOf(R.string.boost_wallet_notice, R.string.boost_your_name, R.string.boost_name_notice,
            R.string.auto_boost, R.string.each_boost, R.string.boost_amount, R.string.boost_message,
            R.string.boost_text_notice).map(context::getString)
        for (wallet in listOf(true, false)) {
            val model = BoostSettingsModel(FakeSettings(), FakeLimit(), FakeOverrides())
            withContent({ BoostsScreen(model, wallet, {}, {}, {}, {}) }) { nodes ->
                val shown = nodes().flatMap { node -> node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                    node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }.filter { it in order }
                assertEquals(if (wallet) order.drop(1) else order, shown)
                val field = nodes().single { node -> node.config.contains(SemanticsProperties.EditableText) &&
                    node.config.getOrNull(SemanticsProperties.ContentDescription) == listOf(order[1]) }
                assertEquals(!wallet, field.config.contains(SemanticsProperties.Disabled))
            }
        }
    }

    // musicindex ADR 0145 R-ABOUT-5 items 3 and 8 to 11.
    @Test fun sheetNameRowStartsWithTheStoredNameAndKeepsAChange() {
        val stored = FakeSettings().apply { senderName = "Stored name" }
        val settings = BoostSettingsModel(stored, FakeLimit(), FakeOverrides())
        val state = BoostSheetState(nameTarget, "100", settings.state.value.senderName.text)
        withNameRow(state, settings) { row ->
            assertEquals("Stored name", row().config[SemanticsProperties.EditableText].text)
            assertFalse(row().texts().contains(namePrompt))
            val long = "n".repeat(100)
            assertTrue(row().config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(long)))
            assertEquals(boostCutName(long), row().config[SemanticsProperties.EditableText].text)
            assertEquals(boostCutName(long), state.senderName)
            assertEquals("Stored name", stored.senderName)
            assertEquals("Stored name", settings.state.value.senderName.text)
        }
    }

    // musicindex ADR 0145 R-ABOUT-5 items 8 and 10.
    @Test fun emptySheetNameRowShowsItsLabelAndPrompt() {
        val settings = BoostSettingsModel(FakeSettings(), FakeLimit(), FakeOverrides())
        withNameRow(BoostSheetState(nameTarget, "100", ""), settings) { row ->
            assertTrue(row().texts().contains(namePrompt))
            assertFalse(row().config[SemanticsProperties.Focused])
        }
    }

    private val nameTarget get() = ManualBoostTarget.Station(RelayTrackDisplay("Artist", "Song",
        null, null, null, null, null, emptyList(), null))
    private val namePrompt get() = RuntimeEnvironment.getApplication().getString(R.string.boost_name_prompt)

    private fun SemanticsNode.texts() = config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }

    /** Gives the name row of the sheet, which the function finds by its label. */
    private fun withNameRow(state: BoostSheetState, settings: BoostSettingsModel, check: (() -> SemanticsNode) -> Unit) {
        val label = RuntimeEnvironment.getApplication().getString(R.string.boost_your_name)
        val preview = boostManualPreview(100, emptyList())
        withContent({ BoostSheetContent(state, settings, {}, {}, {}, preview, null) }) { nodes ->
            check { nodes().single { it.config.contains(SemanticsProperties.EditableText) && label in it.texts() } }
        }
    }

    // The sheet of a show with no artist had an empty line (defect of 2026-12-25).
    @Test fun boostSheetHasNoLineForAnEmptyArtist() {
        val payload = requireNotNull(decodeLiveValue("""{"title":"Show","eventGuid":"event","blockGuid":"block","value":{"destinations":[{"name":"Host","type":"lnaddress","address":"host@merchant.io","split":100}]}}""".toByteArray()))
        val settings = BoostSettingsModel(FakeSettings(), FakeLimit(), FakeOverrides())
        val preview = boostManualPreview(100, payload.destinations)
        for (artist in listOf("", "Artist")) {
            val state = BoostSheetState(ManualBoostTarget.OnDemand("Show", artist, payload), "100", "")
            withContent({ BoostSheetContent(state, settings, {}, {}, {}, preview, null) }) { nodes ->
                val texts = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { text -> text.text } }
                assertTrue(texts.contains("Show"))
                assertFalse("The boost sheet hides an empty artist, as BoostSheet.swift does.", texts.contains(""))
                assertEquals(artist.isNotEmpty(), texts.contains("Artist"))
            }
        }
    }

    @Test fun boostSheetAnnouncesItsErrorAndResultAndLabelsItsProgress() = runBlocking {
        val target = ManualBoostTarget.Station(RelayTrackDisplay("Artist", "Song",
            null, null, null, null, null, emptyList(), null))
        val state = BoostSheetState(target, "0", "")
        val settings = BoostSettingsModel(FakeSettings(), FakeLimit(), FakeOverrides())
        val preview = boostManualPreview(0, emptyList())
        val result = CompletableDeferred<ManualBoostOutcome>()
        withContent({ BoostSheetContent(state, settings, {}, {}, {}, preview, "Auto-boost on") },
            useUnmergedTree = true) { nodes ->
            assertEquals(LiveRegionMode.Polite,
                nodes().withText(boostAmountRangeText("en"))?.config?.getOrNull(SemanticsProperties.LiveRegion))
            assertEquals(LiveRegionMode.Polite,
                nodes().withText("Auto-boost on")?.config?.getOrNull(SemanticsProperties.LiveRegion))
            state.amountText = "100"
            val sending = launch(start = CoroutineStart.UNDISPATCHED) { state.send { _, _, _, _ -> result.await() } }
            assertTrue(nodes().any {
                it.config.contains(SemanticsProperties.ProgressBarRangeInfo) &&
                    it.config.getOrNull(SemanticsProperties.ContentDescription) == listOf("Loading")
            })
            val paid = BoostResult(100_000, 0, 1, 0, 1)
            result.complete(ManualBoostOutcome(BoostText.Status(paid), null))
            runBlocking { sending.join() }
            assertEquals(LiveRegionMode.Polite,
                nodes().withText(boostStatusText(paid, "en"))?.config?.getOrNull(SemanticsProperties.LiveRegion))
        }
    }

    @Test fun boostSheetShowsTheNoTrackResourceForAnOutcomeWithoutText() {
        val target = ManualBoostTarget.Station(RelayTrackDisplay("Artist", "Song",
            null, null, null, null, null, emptyList(), null))
        val state = BoostSheetState(target, "100", "")
        val settings = BoostSettingsModel(FakeSettings(), FakeLimit(), FakeOverrides())
        val preview = boostManualPreview(100, emptyList())
        val text = RuntimeEnvironment.getApplication().getString(R.string.boost_no_track)
        assertEquals("No boost. No V4V track plays.", text)
        withContent({ BoostSheetContent(state, settings, {}, {}, {}, preview, null) }) { nodes ->
            assertNull(nodes().withText(text))
            runBlocking { state.send { _, _, _, _ -> ManualBoostOutcome(null, null) } }
            assertEquals(LiveRegionMode.Polite,
                nodes().withText(text)?.config?.getOrNull(SemanticsProperties.LiveRegion))
            assertNotNull(nodes().withText("Close"))
            assertFalse(state.canSend)
        }
    }

    @Test fun scannerAnnouncesItsErrorAndLabelsItsProgress() {
        withContent({ QrScannerContent("The code is not valid.", true, {}) }, useUnmergedTree = true) { nodes ->
            assertEquals(LiveRegionMode.Polite,
                nodes().withText("The code is not valid.")?.config?.getOrNull(SemanticsProperties.LiveRegion))
            assertTrue(nodes().any {
                it.config.contains(SemanticsProperties.ProgressBarRangeInfo) &&
                    it.config.getOrNull(SemanticsProperties.ContentDescription) == listOf("Loading")
            })
        }
    }

    @Test fun historyWithNoEntriesShowsEmptyText() {
        withContent({ BoostHistoryList(emptyList(), emptySet(), {}) }) { nodes ->
            assertNotNull(nodes().withText("No boosts yet."))
        }
    }

    @Config(qualifiers = "fr-rCA")
    @Test fun historyShowsBindingPaymentTypesInTheAppLanguage() {
        val keysend = retryableHistoryPart()
        val address = keysend.copy(name = "Address recipient", kind = BoostPartKind.LIGHTNING_ADDRESS,
            result = BoostPaymentResult.CONFIRMED, failure = null, retry = null, path = BoostPaymentPath.INVOICE)
        val entry = retryableHistoryEntry().copy(parts = listOf(keysend, address))
        withContent({ BoostHistoryList(listOf(entry), emptySet(), {}, openedEntryId = entry.id) }) { nodes ->
            assertNotNull(nodes().withText(boostHistoryPathText(keysend, "fr-CA")))
            assertNotNull(nodes().withText(boostHistoryPathText(address, "fr-CA")))
        }
    }

    @Test fun historyRowMergesItsResultAndOpensThePaymentParts() {
        val entry = retryableHistoryEntry()
        var retried: String? = null
        withContent({ BoostHistoryList(listOf(entry), emptySet(), { retried = it }) }) { nodes ->
            val row = requireNotNull(nodes().withText(entry.title))
            assertTrue(row.config[SemanticsProperties.Text].any { it.text == boostHistoryResultWords(entry, "en") })
            assertEquals("Closed", row.config[SemanticsProperties.StateDescription])
            assertNull(nodes().withText("Retry"))
            assertTrue(row.config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals("Open", nodes().withText(entry.title)!!.config[SemanticsProperties.StateDescription])
            assertNotNull(nodes().withText(entry.parts.single().name!!))
            val retry = requireNotNull(nodes().withText("Retry"))
            assertEquals(Role.Button, retry.config[SemanticsProperties.Role])
            assertFalse(retry.config.contains(SemanticsProperties.Disabled))
            val density = org.robolectric.RuntimeEnvironment.getApplication().resources.displayMetrics.density
            assertTrue(retry.touchBoundsInRoot.height >= 48 * density - 0.5f)
            assertTrue(retry.touchBoundsInRoot.width >= 48 * density - 0.5f)
            assertTrue(retry.config[SemanticsActions.OnClick].action!!.invoke())
            assertEquals(entry.id, retried)
        }
    }

    @Test fun closedHistoryOpensTheNewEntryAndDisablesRetryDuringPayment() {
        val entry = retryableHistoryEntry()
        val opened = mutableStateOf<String?>(null)
        withContent({
            BoostHistoryList(listOf(entry), setOf(entry.id), { error("Retry already in progress") },
                openedEntryId = opened.value, closedRow = true)
        }) { nodes ->
            assertNotNull(nodes().withText("Boost history"))
            assertNull(nodes().withText(entry.title))
            opened.value = entry.id
            assertNotNull(nodes().withText("Boost history"))
            assertEquals("Open", nodes().withText(entry.title)!!.config[SemanticsProperties.StateDescription])
            assertNotNull(nodes().withText(entry.parts.single().name!!))
            val retry = requireNotNull(nodes().withText("Retry"))
            assertTrue(retry.config.contains(SemanticsProperties.Disabled))
        }
    }

    private fun List<SemanticsNode>.withText(text: String): SemanticsNode? =
        singleOrNull { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text } }
}
