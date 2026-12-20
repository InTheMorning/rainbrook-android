package org.rainbrook.rainbrook.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.test.onNodeWithText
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

    @Test fun partlyDownloadedReleaseShowsCountBeforeButton() {
        compose.setContent {
            MaterialTheme {
                Column(Modifier.background(Color.White)) {
                    Box(Modifier.testTag("header-control")) {
                        ReleaseStateControl(LibraryItemState.Partly(2u, 3u), enabled = true, onClick = {})
                    }
                    Row(Modifier.testTag("reference-row"), verticalAlignment = Alignment.CenterVertically) {
                        Text("2 of 3", style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        Spacer(Modifier.size(48.dp))
                    }
                }
            }
        }

        compose.onNodeWithContentDescription("2 of 3 downloaded").assertIsDisplayed()
        val actual = compose.onNodeWithTag("header-control").captureToImage().asAndroidBitmap()
        val reference = compose.onNodeWithTag("reference-row").captureToImage().asAndroidBitmap()
        val countWidth = compose.onNodeWithText("2 of 3").fetchSemanticsNode().size.width
        assertEquals(reference.width, actual.width)
        assertEquals(reference.height, actual.height)
        val expectedCount = Bitmap.createBitmap(reference, 0, 0, countWidth, reference.height)
        val actualCount = Bitmap.createBitmap(actual, 0, 0, countWidth, actual.height)
        assertTrue("The header must show 2 of 3 before the button.", expectedCount.sameAs(actualCount))
    }
}
