package org.rainbrook.rainbrook.push

import android.app.Application
import android.app.Activity
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import java.io.File
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.MainActivity
import org.rainbrook.rainbrook.RainbrookApplication
import org.rainbrook.rainbrook.navigation.Destination
import org.rainbrook.rainbrook.navigation.NavState
import org.rainbrook.rainbrook.navigation.Page
import org.robolectric.RobolectricTestRunner
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers
import org.w3c.dom.Element
import uniffi.musicindex_ffi.MediumGroup
import uniffi.musicindex_ffi.PushMessage

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class PushNotifierTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val manager get() = app.getSystemService(NotificationManager::class.java)

    @Test fun postsTheLocalizedTextsAndReplacesTheSameFeed() {
        for ((language, channel, feedTitle, itemTitle, plain) in listOf(
            listOf("en", "Live shows", "Radio is live", "Concert is live", "Live now"),
            listOf("fr", "Émissions en direct", "Radio est en direct", "Concert est en direct", "En direct"),
        )) {
            val context = app.createConfigurationContext(Configuration(app.resources.configuration).apply {
                setLocale(Locale.forLanguageTag(language))
            })
            val notifier = PushNotifier(context)
            fun checkNotification(feed: String, item: String, title: String?, text: String) {
                notifier.show(PushMessage.Live("show", null, feed, item))
                val active = manager.activeNotifications.single()
                assertEquals("show", active.tag)
                assertEquals(title, active.notification.extras.getString(Notification.EXTRA_TITLE))
                assertEquals(text, active.notification.extras.getString(Notification.EXTRA_TEXT))
            }
            checkNotification("Radio", "Concert", feedTitle, "Concert")
            checkNotification("Radio", "", feedTitle, plain)
            checkNotification("", "Concert", itemTitle, plain)
            checkNotification("", "", null, plain)
            assertEquals(channel, manager.getNotificationChannel("live").name.toString())
            manager.cancelAll()
        }
    }

    @Test fun tapOpensTheShowAndUsesOnePendingIntentPerFeed() {
        val notifier = PushNotifier(app)
        notifier.show(PushMessage.Live("a", null, "", "Concert"))
        notifier.show(PushMessage.Live("b", null, "Radio", "Live set"))

        val a = manager.activeNotifications.single { it.tag == "a" }.notification
        val b = manager.activeNotifications.single { it.tag == "b" }.notification
        assertNotEquals(a.contentIntent, b.contentIntent)
        assertTrue(a.flags and Notification.FLAG_AUTO_CANCEL != 0)
        val tap = shadowOf(a.contentIntent).savedIntent
        assertEquals(LivePushActivity::class.java.name, tap.component?.className)
        assertTrue(a.contentIntent.isImmutable)
        val rainbrook = RainbrookApplication()
        val activity = Robolectric.buildActivity(LivePushActivity::class.java, tap).get()
        ReflectionHelpers.setField(Activity::class.java, activity, "mApplication", rainbrook)
        ReflectionHelpers.callInstanceMethod<Unit>(Activity::class.java, activity, "onCreate",
            ReflectionHelpers.ClassParameter.from(Bundle::class.java, null))
        val page = requireNotNull(rainbrook.livePushTap.value)
        assertEquals(Page.Podcast("a", null, "Concert"), page.page(MediumGroup.PODCAST))
        assertEquals(Page.Release("a", "Concert"), page.page(null))
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(MainActivity::class.java.name, started.component?.className)
        assertEquals(Intent.ACTION_MAIN, started.action)
        assertNull(started.extras)
        assertNull(started.data)
        assertTrue(activity.isFinishing)
    }

    @Test fun connectorExceptionsReturnUnavailableResults() {
        val services = UnifiedPushServices(app,
            hasDistributors = { throw IllegalStateException() },
            readDistributor = { throw SecurityException() },
            registerEndpoint = { throw IllegalArgumentException() },
        )
        assertFalse(services.available())
        assertNull(services.savedDistributor())
        assertFalse(services.register("test-key"))
    }

    @Test fun doesNothingWhenNotificationsAreOff() {
        shadowOf(manager).setNotificationsEnabled(false)
        PushNotifier(app).show(PushMessage.Live("a", null, "Radio", "Live set"))
        assertTrue(manager.activeNotifications.isEmpty())
        assertNull(manager.getNotificationChannel("live"))
    }

    @Test fun mergedManifestKeepsThePushServicePrivate() {
        val services = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_SERVICES).services!!
        assertFalse(services.single { it.name == RainbrookPushService::class.java.name }.exported)
    }

    @Test fun mergedManifestKeepsTheTapActivityPrivate() {
        val activities = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_ACTIVITIES).activities!!
        assertFalse(activities.single { it.name == LivePushActivity::class.java.name }.exported)
    }

    @Test fun bothBackupTypesExcludeTheConnectorFiles() {
        val expected = setOf(
            "database" to "unifiedpush-connector",
            "database" to "unifiedpush-connector-journal",
            "database" to "unifiedpush-connector-wal",
            "database" to "unifiedpush-connector-shm",
            "sharedpref" to "UP-embedded_fcm.xml",
            "sharedpref" to "unifiedpush.connector.xml",
        )
        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        val old = builder.parse(File("src/main/res/xml/backup_rules.xml")).documentElement
        val rules = builder.parse(File("src/main/res/xml/data_extraction_rules.xml"))
        val cloud = rules.getElementsByTagName("cloud-backup").item(0) as Element
        val transfer = rules.getElementsByTagName("device-transfer").item(0) as Element
        for (entry in listOf(old, cloud, transfer)) {
            val exclusions = entry.getElementsByTagName("exclude")
            val pairs = (0 until exclusions.length).map {
                val element = exclusions.item(it) as Element
                element.getAttribute("domain") to element.getAttribute("path")
            }
            assertEquals(expected, pairs.toSet())
            assertEquals(0, entry.getElementsByTagName("include").length)
        }
    }
}

class PushNavigationTest {
    @Test fun opensTheLiveStackClosesThePlayerAndReusesTheShowPage() {
        val show = Page.Release("show", "Title")
        val start = NavState().select(Destination.Library).state.push(Page.LibraryShow("other", "Other")).openPlayer()
        val result = start.openLiveShow(show).state
        assertEquals(Destination.Live, result.selected)
        assertFalse(result.playerOpen)
        assertEquals(start.stacks.getValue(Destination.Library), result.stacks.getValue(Destination.Library))
        assertEquals(listOf(Page.Root(Destination.Live), show), result.stacks.getValue(Destination.Live))
        val next = result.push(Page.Podcast("other", null, "Other"))
            .openLiveShow(show.copy(title = "New title"))
        assertEquals(result, next.state)
        assertEquals(listOf(Page.Podcast("other", null, "Other")), next.closedPages)
    }
}
