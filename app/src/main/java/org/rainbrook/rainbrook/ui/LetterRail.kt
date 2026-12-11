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
import org.rainbrook.rainbrook.search.RailLetters

@Composable
fun LetterRail(letter: String, onSelected: (String) -> Unit, onJump: (String) -> Unit) {
    var height by remember { mutableIntStateOf(0) }
    var touched by remember { mutableStateOf<String?>(null) }
    val marked = touched ?: letter
    val selected by rememberUpdatedState(marked)
    val select by rememberUpdatedState(onSelected)
    val jump by rememberUpdatedState(onJump)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val style = MaterialTheme.typography.labelSmall
    val letterHeight = rememberTextMeasurer().measure("#", style).size.height + with(density) { 2.dp.toPx() }
    val letters = RailLetters.shownLetters(height.toFloat(), letterHeight)
    val label = stringResource(R.string.letter_rail)
    val value = if (marked == "#") stringResource(R.string.letter_rail_symbol) else marked
    var dwell by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) { onDispose { dwell?.cancel() } }
    Column(Modifier.widthIn(min = 28.dp).fillMaxHeight().onSizeChanged { height = it.height }
        .clearAndSetSemantics {
            contentDescription = label
            stateDescription = value
            progressBarRangeInfo = ProgressBarRangeInfo(RailLetters.all.indexOf(marked).toFloat(), 0f..26f, 25)
            setProgress { position ->
                val next = RailLetters.letterFor(position)
                if (next == selected) false else {
                    dwell?.cancel()
                    select(next)
                    jump(next)
                    true
                }
            }
        }.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                var current = RailLetters.letterAt(down.position.y, size.height.toFloat())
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
                        val next = RailLetters.letterAt(change.position.y, size.height.toFloat())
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
            val active = item == marked
            Box(Modifier.sizeIn(minWidth = 20.dp).then(
                if (active) Modifier.background(MaterialTheme.colorScheme.primary, CircleShape) else Modifier),
                contentAlignment = Alignment.Center) {
                Text(item, style = style, color = if (active) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
