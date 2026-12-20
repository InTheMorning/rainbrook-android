package org.rainbrook.rainbrook.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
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

/** The navigation after a boost tap. With no wallet, the wallet screen opens. With a wallet, [openSheet] opens the sheet. */
internal fun NavState.afterBoostTap(walletConnected: Boolean, openSheet: () -> Unit): NavState =
    if (!walletConnected) openWallet() else { openSheet(); this }

@Composable
fun AutoBoostHeart(onBoost: () -> Unit = {}) {
    val context = LocalContext.current
    val model = PlaybackCenter.autoBoost
    val manualTarget by model.manualTarget.collectAsState()
    val heart by model.heart.collectAsState()
    val pulseCount by model.pulseCount.collectAsState()
    val mark by model.mark.collectAsState()
    val status by model.status.collectAsState()
    var reduceMotion by remember { mutableStateOf(false) }
    val wallet = walletModel { WalletModel.create(context) }
    val walletState by wallet.state.collectAsState()
    DisposableEffect(context.contentResolver, model) {
        val resolver = context.contentResolver
        fun update() {
            reduceMotion = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
            model.setReduceMotion(reduceMotion)
        }
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { update() }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        update()
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    AutoBoostHeartView(heart, walletState.summary != null, pulseCount, mark, status, reduceMotion, manualTarget != null, onBoost)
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
    val color = if (!walletConnected) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
    val background = MaterialTheme.colorScheme.surface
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
        Canvas(Modifier.size(48.dp).graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }) {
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
                drawPath(path, color, style = Stroke(2f))
                drawPath(bolt, color)
                clipRect(top = 40f - 32f * fill, bottom = 40f) {
                    drawPath(path, color)
                    drawPath(bolt, background)
                }
                if (marked) {
                    drawCircle(errorColor, radius = 4f, center = Offset(40f, 8f))
                }
            }
        }
        // The amount keeps its space when the heart is empty.
        Text(heart.amount?.let { NumberFormat.getIntegerInstance().format(it) } ?: " ", style = MaterialTheme.typography.labelSmall, color = color)
    }
}
