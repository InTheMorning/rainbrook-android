package org.rainbrook.rainbrook.ui

import android.os.Build
import android.view.TextureView
import android.view.accessibility.AccessibilityManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeContentPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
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
import kotlinx.coroutines.delay
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.cover.Cover
import org.rainbrook.rainbrook.cover.CoverUse
import org.rainbrook.rainbrook.player.PlayerVideoState
import org.rainbrook.rainbrook.player.VideoControls
import org.rainbrook.rainbrook.player.fit
import uniffi.musicindex_ffi.PlayerScreenView
import uniffi.musicindex_ffi.TransportSource

private const val VIDEO_CONTROLS_TIMEOUT_MS = 3000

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

/**
 * An empty cover has a neutral fill, so the square shows its full size (musicindex ADR 0165 R-VIDEO-4 item 3). It is the
 * card fill, because the raised fill of ADR 0012 R-LOOK-1 is the page color in the light theme.
 */
@Composable
private fun PlayerCover(cover: Cover?, size: Dp) {
    TrackArtwork(cover, CoverUse.Playback, size = size, thenOriginal = true) {
        Box(Modifier.size(size).background(MaterialTheme.colorScheme.surfaceContainer), Alignment.Center) {
            Icon(painterResource(R.drawable.sensors_default), null, Modifier.size(size / 2),
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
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
        PlayerCover(cover, size)
        return
    }
    val action = if (video.showsVideo) {
        Modifier.clickable(onClickLabel = stringResource(R.string.full_screen), role = Role.Button, onClick = onFullScreen)
    } else Modifier
    Box(Modifier.size(size).clip(MaterialTheme.shapes.small).then(action)) {
        // A still, blurred copy of the cover fills the square behind the picture (musicindex ADR 0165 R-VIDEO-1 item 2).
        if (video.showsVideo) TrackArtwork(cover, CoverUse.Playback, size = size, animate = false, blurred = true) {
            Box(Modifier.size(size).background(MaterialTheme.colorScheme.surfaceContainer))
        }
        if (controller != null) {
            PlayerVideo(controller, video, Modifier.align(Alignment.Center).clip(MaterialTheme.shapes.small))
        }
        if (!video.showsVideo) PlayerCover(cover, size)
    }
}

@Composable
internal fun FullScreenVideo(
    video: PlayerVideoState?,
    controller: MediaController?,
    state: PlayerScreenView,
    source: TransportSource,
    duration: Double?,
    mediaId: String?,
    onMainAction: () -> Unit,
    onSeek: (Double) -> Unit,
    marks: List<Double> = emptyList(),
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
        val accessibility = LocalContext.current.getSystemService(AccessibilityManager::class.java)
        var touchExploration by remember(accessibility) { mutableStateOf(accessibility.isTouchExplorationEnabled) }
        DisposableEffect(accessibility) {
            val listener = AccessibilityManager.TouchExplorationStateChangeListener { touchExploration = it }
            accessibility.addTouchExplorationStateChangeListener(listener)
            touchExploration = accessibility.isTouchExplorationEnabled
            onDispose { accessibility.removeTouchExplorationStateChangeListener(listener) }
        }
        var controls by remember { mutableStateOf(VideoControls()) }
        val current = controls.withPlayback(video?.isPlaying == true, touchExploration)
        SideEffect { controls = controls.withPlayback(video?.isPlaying == true, touchExploration) }
        val timeout = if (Build.VERSION.SDK_INT >= 29) {
            accessibility.getRecommendedTimeoutMillis(
                VIDEO_CONTROLS_TIMEOUT_MS,
                AccessibilityManager.FLAG_CONTENT_CONTROLS or AccessibilityManager.FLAG_CONTENT_TEXT,
            )
        } else VIDEO_CONTROLS_TIMEOUT_MS
        LaunchedEffect(current, timeout) {
            if (current.shouldTimeOut) {
                delay(timeout.toLong())
                if (controls == current) controls = current.timedOut()
            }
        }

        val pictureAction = if (current.visible) {
            Modifier.pointerInput(Unit) { detectTapGestures { controls = controls.pictureTapped() } }
        } else {
            Modifier.clickable(
                interactionSource = null,
                indication = null,
                onClickLabel = stringResource(R.string.show_controls),
                role = Role.Button,
            ) { controls = controls.pictureTapped() }
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Box(Modifier.fillMaxSize().then(pictureAction)) {
                if (video?.hasPictureTrack == true && controller != null) {
                    PlayerVideo(controller, video, Modifier.align(Alignment.Center))
                }
            }
            if (current.visible) {
                Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.65f))
                    .safeContentPadding().padding(12.dp)) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.align(Alignment.TopEnd).size(48.dp)
                            .background(Color(0xFF222222), CircleShape),
                    ) {
                        Icon(painterResource(R.drawable.close_default), stringResource(R.string.close), tint = Color.White)
                    }
                    FilledIconButton(
                        onClick = {
                            controls = controls.controlUsed()
                            onMainAction()
                        },
                        enabled = state.isControlEnabled,
                        modifier = Modifier.align(Alignment.Center).size(64.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = Color(0xFF222222),
                            contentColor = Color.White,
                        ),
                    ) {
                        Icon(painterResource(controlIcon(state.control)), controlLabel(state.control), Modifier.size(32.dp))
                    }
                    PlayerSeekRow(
                        state, source, duration, mediaId,
                        onSeek = {
                            controls = controls.controlUsed()
                            onSeek(it)
                        },
                        modifier = Modifier.align(Alignment.BottomCenter),
                        keepsSlot = false,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Color.White,
                            inactiveTrackColor = Color.White.copy(alpha = 0.6f),
                            activeTickColor = Color.Black,
                            inactiveTickColor = Color.Black,
                        ),
                        marks = marks,
                        textColor = Color.White,
                        onDraggingChange = { controls = controls.withDrag(it) },
                    )
                }
            }
        }
    }
}
