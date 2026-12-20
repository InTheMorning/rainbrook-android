package org.rainbrook.rainbrook.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import org.rainbrook.rainbrook.R

/**
 * The semantics of a text that reports a status, an error or a result (musicindex ADR 0026 R-NOTICE-1).
 * TalkBack reads the new text when it appears.
 */
internal fun Modifier.politeLiveRegion(): Modifier = semantics { liveRegion = LiveRegionMode.Polite }

/** The name of a progress indicator for TalkBack (musicindex ADR 0026 R-LOADING-1). */
@Composable
internal fun Modifier.loadingLabel(): Modifier {
    val label = stringResource(R.string.loading_state)
    return semantics { contentDescription = label }
}
