package com.beworkall.medialocker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.hypot

const val PATTERN_MIN_DOTS = 5
const val PATTERN_GRID = 3

/**
 * Three-by-three pattern pad.
 *
 * A pattern is not stored as an image or a path — it becomes the string "0-4-8-…"
 * and goes through the same KDF as a password would. To the crypto layer there is
 * no such thing as a pattern.
 *
 * [PATTERN_MIN_DOTS] is 5 rather than the usual 4 because 4-dot patterns have a
 * famously small practical keyspace once you account for how people draw. Change
 * the constant if you disagree; nothing else depends on the value.
 */
@Composable
fun PatternLock(
    modifier: Modifier = Modifier,
    dotColor: Color,
    activeColor: Color,
    trailColor: Color,
    errorMode: Boolean = false,
    enabled: Boolean = true,
    onComplete: (List<Int>) -> Unit
) {
    val selected = remember { mutableStateListOf<Int>() }
    var pointer by remember { mutableStateOf<Offset?>(null) }

    BoxWithConstraints(modifier = modifier.fillMaxWidth().aspectRatio(1f).padding(24.dp)) {
        val sizePx = with(androidx.compose.ui.platform.LocalDensity.current) { maxWidth.toPx() }
        val step = sizePx / (PATTERN_GRID - 1)
        val hitRadius = step * 0.30f

        fun centerOf(index: Int) = Offset(
            x = (index % PATTERN_GRID) * step,
            y = (index / PATTERN_GRID) * step
        )

        fun nodeAt(position: Offset): Int? {
            for (i in 0 until PATTERN_GRID * PATTERN_GRID) {
                val c = centerOf(i)
                if (hypot(position.x - c.x, position.y - c.y) <= hitRadius) return i
            }
            return null
        }

        /** Dragging across a middle dot selects it, the way every Android user expects. */
        fun addWithMidpoint(next: Int) {
            val last = selected.lastOrNull()
            if (last != null) {
                val lr = last / PATTERN_GRID; val lc = last % PATTERN_GRID
                val nr = next / PATTERN_GRID; val nc = next % PATTERN_GRID
                if ((lr + nr) % 2 == 0 && (lc + nc) % 2 == 0) {
                    val mid = ((lr + nr) / 2) * PATTERN_GRID + ((lc + nc) / 2)
                    if (mid !in selected) selected.add(mid)
                }
            }
            selected.add(next)
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    detectDragGestures(
                        onDragStart = { start ->
                            selected.clear()
                            nodeAt(start)?.let { selected.add(it) }
                            pointer = start
                        },
                        onDrag = { change, _ ->
                            pointer = change.position
                            nodeAt(change.position)?.let { node ->
                                if (node !in selected) addWithMidpoint(node)
                            }
                            change.consume()
                        },
                        onDragEnd = {
                            pointer = null
                            val result = selected.toList()
                            selected.clear()
                            if (result.isNotEmpty()) onComplete(result)
                        },
                        onDragCancel = {
                            pointer = null
                            selected.clear()
                        }
                    )
                }
        ) {
            val line = if (errorMode) Color(0xFFC4544A) else trailColor

            for (i in 0 until selected.size - 1) {
                drawLine(
                    color = line,
                    start = centerOf(selected[i]),
                    end = centerOf(selected[i + 1]),
                    strokeWidth = 6f,
                    cap = StrokeCap.Round
                )
            }
            val head = selected.lastOrNull()
            val tip = pointer
            if (head != null && tip != null) {
                drawLine(
                    color = line.copy(alpha = 0.5f),
                    start = centerOf(head),
                    end = tip,
                    strokeWidth = 6f,
                    cap = StrokeCap.Round
                )
            }

            for (i in 0 until PATTERN_GRID * PATTERN_GRID) {
                val c = centerOf(i)
                val active = i in selected
                drawCircle(
                    color = if (active) (if (errorMode) Color(0xFFC4544A) else activeColor) else dotColor,
                    radius = if (active) step * 0.10f else step * 0.06f,
                    center = c
                )
                if (active) {
                    drawCircle(
                        color = (if (errorMode) Color(0xFFC4544A) else activeColor).copy(alpha = 0.25f),
                        radius = step * 0.20f,
                        center = c,
                        style = Stroke(width = 3f)
                    )
                }
            }
        }
    }
}

/** Canonical text form of a pattern. This — not the drawing — is what gets hashed. */
fun List<Int>.asPatternSecret(): CharArray =
    joinToString("-").toCharArray()
