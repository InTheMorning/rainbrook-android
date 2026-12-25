package org.rainbrook.rainbrook.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.navigation.NavState
import org.rainbrook.rainbrook.player.PlaybackCenter
import org.rainbrook.rainbrook.wallet.WalletModel
import java.text.NumberFormat

/**
 * A boost control is active with no wallet, and then opens the wallet screen. With a wallet, it is active only with a
 * manual target, and opens the boost sheet (operator request of 2026-12-20, task boost-wallet-001).
 */
internal fun boostTapActive(walletConnected: Boolean, hasManualTarget: Boolean) = !walletConnected || hasManualTarget

/**
 * The color of the boost heart in the player and the mini player: gray with no wallet, and the usual color of a control
 * that is not active with a wallet and no manual target (docs/tasks/boost-wallet-task-001.md, Design items 1 and 2).
 */
internal fun boostHeartColor(colors: ColorScheme, walletConnected: Boolean, hasManualTarget: Boolean): Color = when {
    !walletConnected -> colors.onSurfaceVariant
    !hasManualTarget -> colors.onSurface.copy(alpha = 0.38f)
    else -> colors.primary
}

/** The navigation after a boost tap. With no wallet, the wallet screen opens. With a wallet, [openSheet] opens the sheet. */
internal fun NavState.afterBoostTap(walletConnected: Boolean, openSheet: () -> Unit): NavState =
    if (!walletConnected) openWallet() else { openSheet(); this }

@Composable
fun AutoBoostHeart(onBoost: () -> Unit = {}) {
    val context = LocalContext.current
    val model = PlaybackCenter.autoBoost
    val canOpenManual by model.canOpenManual.collectAsState()
    val heartState by model.heart.collectAsState()
    val pulseCount by model.pulseCount.collectAsState()
    val mark by model.mark.collectAsState()
    val status by model.status.collectAsState()
    val tag = stringResource(R.string.language_tag)
    val heart = remember(heartState, tag) { heartState.heart(tag) }
    val statusText = status?.text(tag)
    val reduceMotion = rememberReduceMotion()
    val wallet = walletModel { WalletModel.create(context) }
    val walletState by wallet.state.collectAsState()
    LaunchedEffect(model, reduceMotion) {
        model.setReduceMotion(reduceMotion)
    }
    AutoBoostHeartView(heart, walletState.summary != null, pulseCount, mark, statusText, reduceMotion, canOpenManual, onBoost)
}

@Composable
fun AutoBoostHeartView(
    heart: uniffi.musicindex_ffi.AutoBoostHeart, walletConnected: Boolean,
    pulseCount: Long = 0, marked: Boolean = false, status: String? = null, reduceMotion: Boolean = false,
    hasManualTarget: Boolean = false, onBoost: () -> Unit = {},
) {
    val pulse = remember { Animatable(1f) }
    var previousPulse by remember { mutableLongStateOf(pulseCount) }
    LaunchedEffect(pulseCount, reduceMotion) {
        val sent = pulseCount != previousPulse
        previousPulse = pulseCount
        pulse.snapTo(1f)
        if (sent && !reduceMotion) {
            pulse.animateTo(1.15f, tween(100))
            pulse.animateTo(1f, tween(180))
        }
    }
    val errorColor = MaterialTheme.colorScheme.error
    val label = stringResource(R.string.boost)
    val background = MaterialTheme.colorScheme.surface
    // The opaque color keeps one gray where the fill covers the outline.
    val color = boostHeartColor(MaterialTheme.colorScheme, walletConnected, hasManualTarget).compositeOver(background)
    val fill = heart.fill.toFloat()
    val active = boostTapActive(walletConnected, hasManualTarget)
    val setUp = stringResource(R.string.boost_set_up_wallet).takeIf { !walletConnected }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(enabled = active, role = Role.Button, onClick = onBoost).clearAndSetSemantics {
        contentDescription = label
        role = Role.Button
        if (active) onClick { onBoost(); true } else disabled()
        listOfNotNull(heart.accessibilityValue, status, setUp).joinToString(" ")
            .takeIf { it.isNotEmpty() }?.let { stateDescription = it }
    }) {
        BoostHeartSymbol(color, Modifier.size(48.dp).graphicsLayer { scaleX = pulse.value; scaleY = pulse.value },
            fill, background, errorColor.takeIf { marked })
        // The amount keeps its space when the heart is empty.
        Text(heart.amount?.let { NumberFormat.getIntegerInstance(labelLocale()).format(it) } ?: " ", style = MaterialTheme.typography.labelSmall, color = color)
    }
}

/** The height of the heart of the player, with the line of the amount. */
@Composable
internal fun boostHeartHeight(): Dp = 48.dp + textLineHeight(MaterialTheme.typography.labelSmall)

/**
 * The boost heart of the player and of the mini player (ADR 0012 R-LOOK-6 item 2). Material Symbols has no heart with a
 * bolt, so the app draws it. The filled part of the heart shows the bolt in [background].
 */
@Composable
internal fun BoostHeartSymbol(color: Color, modifier: Modifier = Modifier, fill: Float = 0f,
    background: Color = Color.Unspecified, markColor: Color? = null, strokeWidth: Float = 2f) {
    Canvas(modifier) {
        scale(size.width / 48f, size.height / 48f, pivot = Offset.Zero) {
            val path = Path().apply {
                moveTo(24f, 39f)
                cubicTo(19f, 34f, 7f, 27f, 7f, 18f)
                cubicTo(7f, 7f, 20f, 6f, 24f, 15f)
                cubicTo(28f, 6f, 41f, 7f, 41f, 18f)
                cubicTo(41f, 27f, 29f, 34f, 24f, 39f)
                close()
            }
            val bolt = Path().apply {
                moveTo(26f, 16f)
                lineTo(19f, 25f)
                lineTo(24f, 25f)
                lineTo(22f, 33f)
                lineTo(30f, 22f)
                lineTo(25f, 22f)
                close()
            }
            drawPath(path, color, style = Stroke(strokeWidth))
            drawPath(bolt, color)
            if (fill > 0f) clipRect(top = 40f - 32f * fill, bottom = 40f) {
                drawPath(path, color)
                drawPath(bolt, background)
            }
            markColor?.let { drawCircle(it, radius = 4f, center = Offset(40f, 8f)) }
        }
    }
}
