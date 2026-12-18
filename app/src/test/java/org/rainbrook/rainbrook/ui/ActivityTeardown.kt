package org.rainbrook.rainbrook.ui

import android.os.Looper
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController

/**
 * Pauses, stops and destroys the activity of a Robolectric Compose test, then runs the main looper.
 *
 * The destroy posts Compose work to the static `AndroidUiDispatcher.Main`. After the test, Robolectric deletes the
 * posted messages, but the dispatcher keeps its flags. Then no Compose coroutine runs in a subsequent test of the same
 * sandbox, and that test fails or examines nothing. Each Robolectric test that makes a Compose activity ends with this
 * function (docs/tasks/library-select-task-001.md).
 */
internal fun ActivityController<*>.closeComposeActivity() {
    pause().stop().destroy()
    shadowOf(Looper.getMainLooper()).idle()
}
