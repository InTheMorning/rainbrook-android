package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.navigation.Page

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageScreen(page: Page, onBack: () -> Unit) {
    val title = when (page) {
        Page.AddPrivateFeed -> stringResource(R.string.add_private_feed)
        Page.NewPlaylist -> stringResource(R.string.new_playlist)
        is Page.Release -> page.title
        is Page.Playlist -> page.title
        is Page.Curator -> page.name
        is Page.ArtistPublisher -> page.name
        is Page.Root, Page.SavedFilter, Page.Diagnostics -> error("This page has its own screen")
    }
    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(title) }, navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back))
            }
        })
    }
}
