package org.rainbrook.rainbrook.ui

import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.media3.session.MediaController
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverUse
import org.rainbrook.rainbrook.player.PlayerVideoState
import org.rainbrook.rainbrook.player.fit

@Composable
private fun PlayerVideo(
    controller: MediaController,
    video: PlayerVideoState,
    modifier: Modifier = Modifier,
) {
    key(controller) {
        AndroidView(
            factory = { context -> TextureView(context).also(controller::setVideoTextureView) },
            modifier = modifier.alpha(if (video.showsVideo) 1f else 0f)
                .layout { measurable, constraints ->
                    val (width, height) = video.size.fit(constraints.maxWidth, constraints.maxHeight)
                    val picture = measurable.measure(Constraints.fixed(width, height))
                    layout(width, height) { picture.place(0, 0) }
                },
            update = { it.keepScreenOn = video.showsVideo && video.isPlaying },
            onRelease = { view ->
                view.keepScreenOn = false
                controller.clearVideoTextureView(view)
            },
        )
    }
}

@Composable
internal fun PlayerArtwork(
    cover: Cover?,
    size: Dp,
    video: PlayerVideoState?,
    controller: MediaController?,
    onFullScreen: () -> Unit,
) {
    if (video?.hasPictureTrack != true) {
        TrackArtwork(cover, CoverUse.Playback, size = size, thenOriginal = true)
        return
    }
    val action = if (video.showsVideo) {
        Modifier.background(Color.Black)
            .clickable(onClickLabel = stringResource(R.string.full_screen), role = Role.Button, onClick = onFullScreen)
    } else Modifier
    Box(Modifier.size(size).clip(MaterialTheme.shapes.small).then(action)) {
        if (controller != null) PlayerVideo(controller, video, Modifier.align(Alignment.Center))
        if (!video.showsVideo) TrackArtwork(cover, CoverUse.Playback, size = size, thenOriginal = true)
    }
}

@Composable
internal fun FullScreenVideo(
    video: PlayerVideoState?,
    controller: MediaController?,
    onClose: () -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        val window = (view.parent as DialogWindowProvider).window
        DisposableEffect(window, view) {
            val insets = WindowCompat.getInsetsController(window, view)
            val bars = WindowInsetsCompat.Type.systemBars()
            insets.hide(bars)
            onDispose { insets.show(bars) }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (video?.hasPictureTrack == true && controller != null) {
                PlayerVideo(controller, video, Modifier.align(Alignment.Center))
            }
            Box(Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(12.dp)) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(48.dp).background(Color(0xFF222222), CircleShape),
                ) {
                    Icon(painterResource(R.drawable.close_default), stringResource(R.string.close), tint = Color.White)
                }
            }
        }
    }
}
