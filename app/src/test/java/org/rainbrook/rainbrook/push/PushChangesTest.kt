package org.rainbrook.rainbrook.push

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PushChangesTest {
    @Test fun aServiceThatNeedsSetupBlocksBothBellChanges() = runTest {
        val changes = PushChanges(this)
        var notices = 0
        for (on in listOf(true, false)) {
            changes.change(on, true, ask = { error("Unexpected permission request.") },
                onNotReady = { notices++ }) { error("Unexpected push event.") }
        }
        runCurrent()
        assertEquals(2, notices)
    }

    @Test fun ignoresAnotherTapUntilThePermissionChangeFinishes() = runTest {
        val changes = PushChanges(this)
        var answer: ((Boolean) -> Unit)? = null
        var questions = 0
        var events = 0
        val ask: ((Boolean) -> Unit) -> Unit = { questions++; answer = it }
        repeat(2) { changes.change(true, true, ask) { events++ } }
        changes.change(false, true, ask) { events++ }
        assertEquals(1, questions)
        assertEquals(0, events)
        requireNotNull(answer)(true)
        changes.change(true, true, ask) { events++ }
        runCurrent()
        assertEquals(1, questions)
        assertEquals(1, events)
    }

    @Test fun goesToNotificationsWithoutAskingWhenThePhoneHasNoPushService() = runTest {
        val changes = PushChanges(this)
        var opened = 0
        changes.change(on = true, hasPushService = false, ask = { error("Unexpected permission request.") },
            onNoService = { opened++ }) { error("Unexpected push event.") }
        assertEquals(1, opened)
    }

    @Test fun refusalKeepsTheControlOffAndAllowsAnotherChange() = runTest {
        val changes = PushChanges(this)
        changes.change(on = true, hasPushService = true, ask = { it(false) }) { error("Unexpected push event.") }
        var events = 0
        changes.change(on = false, hasPushService = false, ask = { error("Unexpected permission request.") }) { events++ }
        runCurrent()
        assertEquals(1, events)
    }
}
