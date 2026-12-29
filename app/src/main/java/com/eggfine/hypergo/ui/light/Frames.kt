package com.eggfine.hypergo.ui.light

import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.delay

/** Calls [step] with the seconds since the last time, once every [pauseMs], until the coroutine ends. */
internal suspend fun everyFrame(pauseMs: Long, step: (Float) -> Unit): Nothing {
    var last = withFrameNanos { it }
    while (true) {
        delay(pauseMs)
        withFrameNanos { now ->
            step((now - last) / 1e9f)
            last = now
        }
    }
}
