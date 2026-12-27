package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import org.rainbrook.rainbrook.navigation.Destination

/** **Live** and **Search** have a large bold title. The other roots have a small centered title (ADR 0012 R-LOOK-2 item 4).
 * The large title of **Live** becomes the small one when its list is scrolled (item 8). */
internal val Destination.hasLargeTitle get() = this == Destination.Live || this == Destination.Search

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RootBar(destination: Destination, scrolled: Boolean = false, actions: @Composable RowScope.() -> Unit = {}) {
    val title = stringResource(destination.title)
    if (destination.hasLargeTitle && !scrolled) TopAppBar(title = {
        Text(title, fontSize = 34.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            overflow = TextOverflow.Ellipsis)
    }, actions = actions)
    else CenterAlignedTopAppBar(title = { SmallBarTitle(title) }, actions = actions)
}
