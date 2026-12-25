package org.rainbrook.rainbrook

import androidx.work.Configuration
import androidx.work.WorkManager
import kotlinx.coroutines.runBlocking
import org.rainbrook.rainbrook.download.DownloadCenter

/**
 * The application of the Robolectric tests (`robolectric.properties`). A phone creates the content providers of the
 * manifest before the application starts, and one of them starts WorkManager. Robolectric does not create them, so
 * this class starts WorkManager.
 */
class TestRainbrookApplication : RainbrookApplication() {
    override fun onCreate() {
        // The tests of one JVM share the static fields.
        if (!WorkManager.isInitialized()) WorkManager.initialize(this, Configuration.Builder().build())
        super.onCreate()
        // A failure of the start stops the test that has it, and not a subsequent test.
        runBlocking { DownloadCenter.get(this@TestRainbrookApplication).ready.await() }
    }
}
