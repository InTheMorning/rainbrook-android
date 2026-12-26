package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.rainbrook.rainbrook.boost.BoostText
import org.rainbrook.rainbrook.boost.ManualBoostOutcome
import uniffi.musicindex_ffi.*

class BoostSheetStateTest {
    private fun target(title: String = "Song") = ManualBoostTarget.Station(RelayTrackDisplay("Artist", title,
        null, null, null, null, null, emptyList(), null))

    @Test fun amountMessageAndResultUseBinding() = runBlocking {
        val state = BoostSheetState(target(), "250", "")
        assertEquals(250L, state.amount)
        for (text in listOf("0", "abc", "999999999999999999999")) {
            state.amountText = text
            assertNull(boostParseAmount(text))
            assertTrue(state.amountError)
            state.send { _, _, _, _ -> error("Invalid amount sent") }
            assertFalse(state.canSend)
        }
        val long = "message ".repeat(1000)
        state.editMessage(long)
        assertEquals(boostCutMessage(long), state.message)
        state.amountText = "100"
        assertFalse(state.amountError)
        val answer = CompletableDeferred<ManualBoostOutcome>()
        var sends = 0
        val sending = launch(start = CoroutineStart.UNDISPATCHED) {
            state.send { t, amount, message, _ ->
                assertEquals(state.target, t)
                assertEquals(100L, amount)
                assertEquals(boostCutMessage(long), message)
                sends++
                answer.await()
            }
        }
        assertTrue(state.sending)
        state.send { _, _, _, _ -> error("Send already in progress") }
        assertEquals(1, sends)
        assertEquals(org.rainbrook.rainbrook.R.string.boost_override_cancel, state.closeLabel)
        val paid = BoostText.Status(BoostResult(100_000, 0, 1, 0, 1))
        answer.complete(ManualBoostOutcome(paid, "boost-id"))
        sending.join()
        assertFalse(state.sending)
        assertEquals(paid, state.outcome?.text)
        assertEquals("boost-id", state.entryId)
        assertEquals(org.rainbrook.rainbrook.R.string.close, state.closeLabel)
        state.send { _, _, _, _ -> error("Send already complete") }
        assertEquals(1, sends)
    }

    @Test fun settingsReturnsToTheSameDraft() {
        val model = ManualBoostSheetModel()
        val original = target()
        val payTarget = target("Pinned song")
        model.open(original, "321", "Stored name", emptyList(), payTarget)
        val draft = checkNotNull(model.state)
        draft.amountText = "450"
        draft.editMessage("Thank you")
        assertEquals("Stored name", draft.senderName)
        draft.name.setTextAndPlaceCursorAtEnd("Changed name")
        model.openSettings()
        assertTrue(model.settingsOpen)
        model.closeSettings()
        assertFalse(model.settingsOpen)
        val restored = checkNotNull(model.state)
        assertSame(draft, restored)
        assertEquals("450", restored.amountText)
        assertEquals("Thank you", restored.message)
        assertEquals("Changed name", restored.senderName)
        assertEquals(original, restored.target)
        assertEquals(payTarget, restored.payTarget)
    }

    @Test fun openedTargetStaysAfterCurrentTargetChanges() {
        var current = target()
        val opened = current
        val model = ManualBoostSheetModel()
        model.open(current, "321", "", emptyList(), current)
        current = target("Next")
        assertNotEquals(current, model.state!!.target)
        assertEquals(opened, model.state!!.target)
        assertEquals("321", model.state!!.amountText)
        assertEquals("", model.state!!.message)
    }
}
