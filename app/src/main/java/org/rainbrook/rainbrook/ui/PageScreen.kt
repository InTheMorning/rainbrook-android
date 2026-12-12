package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import uniffi.musicindex_ffi.Follow
import uniffi.musicindex_ffi.FollowKind
import org.rainbrook.rainbrook.library.LibraryContent
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.navigation.Page

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageScreen(page: Page, onBack: () -> Unit, library: LibraryContent) {
    if (page == Page.NewPlaylist) { NewPlaylistScreen(library, onBack); return }
    val title = when (page) {
        Page.AddPrivateFeed -> stringResource(R.string.add_private_feed)
        Page.NewPlaylist -> stringResource(R.string.new_playlist)
        is Page.PersonalPlaylist -> page.name
        is Page.Release -> page.title
        is Page.Playlist -> page.title
        is Page.Curator -> page.name
        is Page.ArtistPublisher -> page.name
        is Page.StationEditor, is Page.ArtistName, is Page.Root, Page.SavedFilter, Page.Diagnostics, Page.Playback, Page.PlaybackLog -> error("This page has its own screen")
    }
    val follow = when (page) {
        is Page.Curator -> Follow(FollowKind.CURATOR, page.feedGuid, page.name)
        is Page.ArtistPublisher -> Follow(FollowKind.ARTIST_PUBLISHER, page.feedGuid, page.name)
        else -> null
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text(title) }, navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.arrow_back_default), stringResource(R.string.back))
            }
        })
        if (follow != null) {
            FollowButton(follow, library)
        }

    }
}

@Composable
fun FollowButton(follow: Follow, library: LibraryContent) {
    val selected by remember(library, follow) { library.isFollowed(follow) }.collectAsState(false)
    val label = stringResource(if (selected) R.string.following else R.string.follow)
    Button(onClick = { if (selected) library.unfollow(follow) else library.follow(follow) },
        modifier = Modifier.padding(16.dp).semantics { contentDescription = label; stateDescription = follow.name }) {
        Icon(painterResource(if (selected) R.drawable.check_default else R.drawable.add_default), null)
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}
