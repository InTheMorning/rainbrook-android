package org.rainbrook.rainbrook.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uniffi.musicindex_ffi.LibraryItemState

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReleaseStateControlTest {
    @get:Rule val compose = createComposeRule()

    @Test fun partlyDownloadedReleaseShowsCountBelowButton() {
        compose.setContent {
            MaterialTheme {
                Column(Modifier.background(Color.White)) {
                    Box(Modifier.testTag("header-control")) {
                        ReleaseStateControl(LibraryItemState.Partly(2u, 3u), enabled = true, onClick = {})
                    }
                    Column(Modifier.testTag("reference-column"), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.size(48.dp))
                        Text("2 of 3", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }

        compose.onNodeWithContentDescription("2 of 3 downloaded").assertIsDisplayed()
        val actual = compose.onNodeWithTag("header-control").captureToImage().asAndroidBitmap()
        val reference = compose.onNodeWithTag("reference-column").captureToImage().asAndroidBitmap()
        assertEquals(reference.width, actual.width)
        assertEquals(reference.height, actual.height)
        // The part below the button holds the count text, at the same pixels as the reference.
        val top = with(compose.density) { 48.dp.roundToPx() }
        val expectedCount = Bitmap.createBitmap(reference, 0, top, reference.width, reference.height - top)
        val actualCount = Bitmap.createBitmap(actual, 0, top, actual.width, actual.height - top)
        assertTrue("The header must show 2 of 3 below the button.", expectedCount.sameAs(actualCount))
    }
}
