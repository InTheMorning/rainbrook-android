package org.rainbrook.rainbrook.push

import android.Manifest
import android.app.NotificationManager
import android.os.Looper
import androidx.activity.ComponentActivity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PushPermissionTest {
    class PermissionActivity : ComponentActivity() {
        internal val permission = PushPermission(this)
    }

    @Test fun recreationKeepsThePendingChangeAndIgnoresASecondTap() {
        val controller = Robolectric.buildActivity(PermissionActivity::class.java).setup()
        try {
            val original = controller.get()
            val manager = original.getSystemService(NotificationManager::class.java)
            shadowOf(manager).setNotificationsEnabled(false)
            shadowOf(original).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
            var applied = 0
            original.permission.change(true, true) { applied++ }
            val request = requireNotNull(shadowOf(original).lastRequestedPermission)
            assertArrayEquals(arrayOf(Manifest.permission.POST_NOTIFICATIONS), request.requestedPermissions)
            assertEquals(0, applied)

            controller.recreate()
            val recreated = controller.get()
            recreated.permission.change(true, true) { error("A second change was sent.") }
            assertNull(shadowOf(recreated).lastRequestedPermission)
            shadowOf(recreated.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(true)
            assertTrue(recreated.activityResultRegistry.dispatchResult(request.requestCode, true))
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(1, applied)
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
