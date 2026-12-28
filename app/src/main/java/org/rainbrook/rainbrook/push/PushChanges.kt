package org.rainbrook.rainbrook.push

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal class PushChanges(private val scope: CoroutineScope) {
    private var busy = false

    fun change(
        on: Boolean,
        hasPushService: Boolean,
        ask: ((Boolean) -> Unit) -> Unit,
        onNoService: () -> Unit = {},
        onNotReady: (() -> Unit)? = null,
        apply: suspend () -> Unit,
    ) {
        if (busy) return
        if (on && !hasPushService) {
            onNoService()
            return
        }
        if (onNotReady != null) {
            onNotReady()
            return
        }
        busy = true
        val finish: (Boolean) -> Unit = { allowed ->
            if (!allowed) busy = false
            else scope.launch {
                try {
                    apply()
                } finally {
                    busy = false
                }
            }
        }
        if (on) ask(finish) else finish(true)
    }
}
