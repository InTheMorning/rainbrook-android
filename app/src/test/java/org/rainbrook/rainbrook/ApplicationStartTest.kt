package org.rainbrook.rainbrook

import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.rainbrook.rainbrook.download.DownloadCenter
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The start of the app runs in each Robolectric test. A failure on its IO thread stops a different test by chance. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ApplicationStartTest {
    @Test fun theDownloadsStart() = runTest {
        DownloadCenter.get(RuntimeEnvironment.getApplication()).ready.await()
    }
}
