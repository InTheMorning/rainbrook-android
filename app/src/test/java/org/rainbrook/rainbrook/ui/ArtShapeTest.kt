package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Test

/** musicindex ADR 0021 R-ART-4 item 5: the art radius is 6 % of the edge, rounded to a full dp, with a minimum of 4 dp. */
class ArtShapeTest {
    @Test fun theRadiusFollowsTheEdge() {
        for ((edge, radius) in listOf(44 to 4, 52 to 4, 120 to 7, 200 to 12, 361 to 22, 379 to 23)) {
            assertEquals("$edge dp", RoundedCornerShape(radius.dp), artShape(edge.dp))
        }
    }
}
