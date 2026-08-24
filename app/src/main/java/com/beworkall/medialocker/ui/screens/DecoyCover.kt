package com.beworkall.medialocker.ui.screens

import androidx.compose.runtime.Composable
import com.beworkall.medialocker.ui.screens.covers.BatteryCover
import com.beworkall.medialocker.ui.screens.covers.CalculatorCover
import com.beworkall.medialocker.ui.screens.covers.ClockCover
import com.beworkall.medialocker.ui.screens.covers.NotesCover
import com.beworkall.medialocker.ui.screens.covers.ServiceCover

/**
 * Picks the cover that matches the disguise on the home screen.
 *
 * Tapping a Battery Care icon and getting a calculator is worse than wearing no
 * disguise at all — the mismatch is exactly what a suspicious person notices. So the
 * two are always the same choice, and changing the disguise in Settings changes this
 * too.
 */
@Composable
fun DecoyCover(disguiseIndex: Int, onReveal: () -> Unit) {
    when (disguiseIndex) {
        2 -> NotesCover(onReveal)
        3 -> ClockCover(onReveal)
        4 -> ServiceCover(onReveal)
        5 -> BatteryCover(onReveal)
        else -> CalculatorCover(onReveal)   // 0 (no disguise) and 1
    }
}
