package com.beworkall.medialocker.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long the finger has to stay down. */
const val REVEAL_HOLD_MILLIS = 1400L

/**
 * The way out of a cover screen.
 *
 * A plain `onLongClick` fires at Android's standard 500 ms, which is the same gesture
 * people use to copy a number off a calculator or drag a note around. That was letting
 * the vault pop open by accident — and a cover that opens by accident is not a cover.
 *
 * This waits [REVEAL_HOLD_MILLIS], nearly three times the system threshold, and cancels
 * the moment the finger lifts or the touch turns into a drag. Nobody reaches it without
 * meaning to, and it stays invisible: there is no ripple, no highlight, no menu, and
 * nothing at all happens on a normal tap. A short buzz right before it opens is the
 * only feedback, and only the person holding the phone can feel it.
 */
fun Modifier.holdToReveal(
    enabled: Boolean = true,
    holdMillis: Long = REVEAL_HOLD_MILLIS,
    onReveal: () -> Unit
): Modifier = composed {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val state = remember { HoldState() }

    pointerInput(enabled, holdMillis) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)

            state.job = scope.launch {
                delay(holdMillis)
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onReveal()
            }

            // Cancels on lift and on cancellation, which includes the touch becoming a
            // scroll or a drag — so swiping across the element never triggers it.
            waitForUpOrCancellation()
            state.job?.cancel()
            state.job = null
        }
    }
}

private class HoldState {
    var job: Job? = null
}
