package org.rainbrook.rainbrook.ui

import android.util.Log
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.apps.common.testing.accessibility.framework.AccessibilityCheckResult.AccessibilityCheckResultType
import com.google.android.apps.common.testing.accessibility.framework.integrations.espresso.AccessibilityValidator
import com.google.android.apps.common.testing.accessibility.framework.integrations.espresso.AccessibilityViewCheckException
import com.google.android.apps.common.testing.accessibility.framework.uielement.ViewHierarchyElement
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.boost.BoostOverrideStore
import org.rainbrook.rainbrook.boost.BoostSettingsModel
import org.rainbrook.rainbrook.boost.BoostSettingsStore
import org.rainbrook.rainbrook.boost.SpendingLimitStore
import org.rainbrook.rainbrook.wallet.WalletState
import uniffi.musicindex_ffi.AutoBoostHeart
import uniffi.musicindex_ffi.LibraryItemState
import uniffi.musicindex_ffi.ManualBoostTarget
import uniffi.musicindex_ffi.boostManualPreview
import uniffi.musicindex_ffi.decodeLiveValue

/**
 * musicindex ADR 0148 R-UICHECK-5 item 2: the accessibility checks of the UI tests. The checks run from the root
 * view, on each screen that the Robolectric UI tests open, in each state that those tests give.
 *
 * ATF reads Compose content only on a device at API 34 or higher. Under Robolectric it gives NOT_RUN for each
 * Compose view. For this reason these tests are instrumented tests. `scripts/a11y-audit.sh` runs them.
 *
 * Each result goes to logcat with the tag [TAG], as one line with tabs: screen, result type, check class, element,
 * bounds and message. A test does not fail on a result. `scripts/a11y-audit.sh` compares the results with its
 * baseline list (R-UICHECK-4, the ratchet of the operator choice of 2026-12-18). A suppressed result needs a comment
 * with the reason and ADR 0148 (R-UICHECK-5 item 3).
 */
@RunWith(AndroidJUnit4::class)
class AccessibilityAuditTest {
    @get:Rule val compose = createComposeRule()

    private var screen = ""

    @Before fun enableChecks() {
        val validator = AccessibilityValidator().setRunChecksFromRootView(true)
        validator.addCheckListener { _, results ->
            for (result in results) {
                if (result.type == AccessibilityCheckResultType.NOT_RUN || result.type == AccessibilityCheckResultType.RESOLVED) continue
                val check = result.sourceCheckClass.simpleName
                // Suppression, musicindex ADR 0148 R-UICHECK-5 item 3: a disabled control is not a contrast finding.
                // WCAG 1.4.3 does not apply to an inactive control (operator choice of 2026-12-18, R-UICHECK-4).
                if (check in CONTRAST_CHECKS && disabled(result.element)) continue
                val element = result.element?.let { "${it.className} \"${it.text ?: it.contentDescription ?: ""}\"" }
                val message = result.message.toString().replace('\n', ' ').replace('\t', ' ')
                Log.i(TAG, "$screen\t${result.type}\t$check\t$element\t${result.element?.boundsInScreen}\t$message")
            }
        }
        compose.enableAccessibilityChecks(validator)
    }

    /** True when [element] or a parent of it is disabled. A Compose text in a disabled button is not disabled itself. */
    private fun disabled(element: ViewHierarchyElement?): Boolean =
        generateSequence(element) { it.parentView }.any { !it.isEnabled }

    /** Runs the checks on the current content. The listener reports each result before the validator throws. */
    private fun audit(name: String) {
        screen = name
        compose.waitForIdle()
        try {
            compose.onRoot().tryPerformAccessibilityChecks()
        } catch (_: AccessibilityViewCheckException) {
            // The test does not fail on a result. scripts/a11y-audit.sh compares the results with its baseline list.
        }
        Log.i(TAG, "$name\tDONE")
    }

    private fun content(body: @Composable () -> Unit) = compose.setContent { MaterialTheme { body() } }

    /** The cases of EntityRowLayoutTest: each library state, with and without a tap, in light and dark. */
    @Test fun entityRow() {
        val states = listOf(LibraryItemState.NotInLibrary, LibraryItemState.InLibrary, LibraryItemState.Queued,
            LibraryItemState.Downloading(.4), LibraryItemState.Partly(2u, 3u), LibraryItemState.Downloaded, LibraryItemState.Failed)
        var case by mutableStateOf(Triple<LibraryItemState, Boolean, Boolean>(states.first(), false, false))
        compose.setContent {
            CompositionLocalProvider(LocalDurationColumn provides "00:00") {
                MaterialTheme(colorScheme = if (case.third) darkColorScheme() else lightColorScheme()) {
                    Box(Modifier.fillMaxWidth()) {
                        EntityRowContent("Title", "Artist", false, null, null, null, 185L,
                            state = case.first, stateClick = if (case.second) ({}) else null) {}
                    }
                }
            }
        }
        for (dark in listOf(false, true)) for (state in states) for (click in listOf(false, true)) {
            case = Triple(state, click, dark)
            audit("EntityRow ${state.javaClass.simpleName} click=$click dark=$dark")
        }
    }

    /** The cases of AutoBoostHeartSemanticsTest. */
    @Test fun autoBoostHeart() {
        data class Heart(val value: String?, val station: Boolean, val status: String?)
        var heart by mutableStateOf(Heart("100 sats", true, null))
        content {
            AutoBoostHeartView(AutoBoostHeart(1.0, 100L, heart.value), walletConnected = true,
                stationSource = heart.station, status = heart.status, marked = heart.status != null)
        }
        for (case in listOf(Heart("100 sats", true, null), Heart(null, true, null), Heart("100 sats", false, null),
            Heart("100 sats", true, "Payment failed"))) {
            heart = case
            audit("AutoBoostHeart value=${case.value} station=${case.station} status=${case.status}")
        }
    }

    /** The cases of ManualBoostSemanticsTest.buttonsRequireWalletAndManualTarget. */
    @Test fun boostButtons() {
        var pair by mutableStateOf(false to false)
        content {
            Column {
                AutoBoostHeartView(AutoBoostHeart(0.0, null, "Auto-boost"), pair.first, true, hasManualTarget = pair.second)
                MiniBoostButton(pair.first && pair.second) {}
            }
        }
        for (wallet in listOf(false, true)) for (target in listOf(false, true)) {
            pair = wallet to target
            audit("BoostButtons wallet=$wallet target=$target")
        }
    }

    /** The case of ManualBoostSemanticsTest.routesKeepBindingOrderAndExpandAddress. */
    @Test fun boostRoutes() {
        val payload = requireNotNull(decodeLiveValue("""{"title":"Song","eventGuid":"event","blockGuid":"block","value":{"destinations":[{"name":"Artist","type":"node","address":"${"02" + "11".repeat(32)}","split":80},{"name":"Producer","type":"lnaddress","address":"producer@merchant.io","split":20},{"name":"Service","type":"lnaddress","address":"service@merchant.io","split":5,"fee":true}]}}""".toByteArray()))
        val preview = boostManualPreview(1000, payload.destinations)
        content { BoostRoutes(preview, ManualBoostTarget.OnDemand("Song", "Artist", payload), 1000) }
        audit("BoostRoutes")
    }

    /** The cases of LastBoostSettingsTest and ManualBoostSemanticsTest.boostMessageFieldHasLabelAndNeedsWallet. */
    @Test fun boostsScreen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val model = BoostSettingsModel(BoostSettingsStore(context), SpendingLimitStore(context), BoostOverrideStore(context))
        var case by mutableStateOf<Pair<Boolean, String?>>(false to null)
        content { BoostsScreen(model, case.first, {}, {}, {}, {}, case.second) }
        for (wallet in listOf(false, true)) for (status in listOf(null, "Payment failed")) {
            case = wallet to status
            audit("Boosts wallet=$wallet lastBoost=$status")
        }
    }

    /** The Settings root of the version line (musicindex ADR 0083 R-VERSION-4). WalletModelRecreateTest shows no screen. */
    @Test fun settingsRoot() {
        content { SettingsRoot(rememberLazyListState(), "", WalletState(), false, {}, {}, {}, {}, {}, {}) }
        audit("SettingsRoot")
    }

    private companion object {
        const val TAG = "RainbrookA11y"
        val CONTRAST_CHECKS = setOf("TextContrastCheck", "ImageContrastCheck")
    }
}
