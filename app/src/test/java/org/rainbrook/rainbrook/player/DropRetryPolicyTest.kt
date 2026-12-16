@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package org.rainbrook.rainbrook.player

import androidx.media3.common.C
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class DropRetryPolicyTest {
    @Test fun onlyThePlayedPhaseExtendsTheDefaultRetryCount() {
        var played = false
        val policy = DropRetryPolicy { played }
        for (type in listOf(C.DATA_TYPE_MEDIA, C.DATA_TYPE_MANIFEST)) {
            assertEquals(DefaultLoadErrorHandlingPolicy().getMinimumLoadableRetryCount(type),
                policy.getMinimumLoadableRetryCount(type))
        }
        played = true
        assertEquals(Int.MAX_VALUE, policy.getMinimumLoadableRetryCount(C.DATA_TYPE_MEDIA))
        played = false
        assertEquals(DefaultLoadErrorHandlingPolicy().getMinimumLoadableRetryCount(C.DATA_TYPE_MEDIA),
            policy.getMinimumLoadableRetryCount(C.DATA_TYPE_MEDIA))
    }
}
