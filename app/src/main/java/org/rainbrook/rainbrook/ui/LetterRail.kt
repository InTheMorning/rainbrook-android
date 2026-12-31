package org.rainbrook.rainbrook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.rememberTextMeasurer
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.R
import uniffi.musicindex_ffi.*
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
fun LetterRail(marked: String, value: String, onSelected: (String) -> Unit, onJump: (String) -> Unit, reverse: Boolean = false) {
    val railAlphabet = remember(reverse) { railLetters(27u, reverse) }
    var height by remember { mutableIntStateOf(0) }
    var touched by remember { mutableStateOf<String?>(null) }
    val activeValue = touched ?: value
    val selected by rememberUpdatedState(activeValue)
    val select by rememberUpdatedState(onSelected)
    val jump by rememberUpdatedState(onJump)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val style = MaterialTheme.typography.labelSmall
    val letterHeight = rememberTextMeasurer().measure("#", style).size.height + with(density) { 2.dp.toPx() }
    val positions = if (letterHeight <= 0f) 27u else floor(height / letterHeight).toInt().toUInt()
    val letters = railLetters(positions, reverse)
    val markedLetter = railMarkedLetter(touched ?: marked, positions, reverse)
    val label = stringResource(R.string.letter_rail)
    val description = if (activeValue == "#") stringResource(R.string.letter_rail_symbol) else activeValue
    var dwell by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) { onDispose { dwell?.cancel() } }
    Column(Modifier.widthIn(min = 28.dp).fillMaxHeight().onSizeChanged { height = it.height }
        .clearAndSetSemantics {
            contentDescription = label
            stateDescription = description
            progressBarRangeInfo = ProgressBarRangeInfo(railAlphabet.indexOf(activeValue).toFloat(), 0f..26f, 25)
            setProgress { position ->
                val next = railLetterStep(railAlphabet.first(), position.roundToInt(), reverse)
                if (next == selected) false else {
                    dwell?.cancel()
                    select(next)
                    jump(next)
                    true
                }
            }
        }.pointerInput(reverse) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                var current = railLetterAt(down.position.y.toDouble() / size.height, reverse)
                var sent: String? = null
                fun send() { if (current != sent) { jump(current); sent = current } }
                touched = current
                select(current)
                dwell?.cancel()
                dwell = scope.launch { delay(150); send() }
                var released = false
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        val next = railLetterAt(change.position.y.toDouble() / size.height, reverse)
                        if (next != current) {
                            current = next
                            touched = current
                            select(current)
                            dwell?.cancel()
                            dwell = scope.launch { delay(150); send() }
                        }
                        change.consume()
                        if (!change.pressed) { released = true; break }
                    }
                } finally {
                    dwell?.cancel()
                    touched = null
                }
                if (released) send()
            }
        }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
        letters.forEach { item ->
            val active = item == markedLetter
            Box(Modifier.sizeIn(minWidth = 20.dp).then(
                if (active) Modifier.background(MaterialTheme.colorScheme.primary, CircleShape) else Modifier),
                contentAlignment = Alignment.Center) {
                Text(item, style = style, color = if (active) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
