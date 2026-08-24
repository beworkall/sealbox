package com.beworkall.medialocker.ui.screens.covers

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beworkall.medialocker.ui.components.holdToReveal
import com.beworkall.medialocker.ui.theme.CodeStyle
import com.beworkall.medialocker.ui.theme.NumeralStyle

/**
 * A calculator that is genuinely a calculator.
 *
 * Chained operations, percent, sign flip, backspace, memory keys, and a scrolling tape
 * of previous results. Someone can pick this up and do their shopping arithmetic on it
 * without ever finding the edge of the illusion — which is the only test that matters,
 * because the first thing a suspicious person does is start pressing things.
 *
 * The door is the result display, held for well over a second. Long enough that the
 * copy-text reflex never reaches it.
 */
@Composable
fun CalculatorCover(onReveal: () -> Unit) {
    var display by remember { mutableStateOf("0") }
    var accumulator by remember { mutableStateOf<Double?>(null) }
    var pendingOp by remember { mutableStateOf<String?>(null) }
    var freshEntry by remember { mutableStateOf(true) }
    var memory by remember { mutableStateOf(0.0) }
    val tape = remember { mutableListOf<String>().toMutableStateList() }

    fun input(token: String) {
        if (display.length >= 15 && !freshEntry) return
        display = when {
            freshEntry && token != "." -> token
            freshEntry && token == "." -> "0."
            display == "0" && token != "." -> token
            token == "." && display.contains(".") -> display
            else -> display + token
        }
        freshEntry = false
    }

    fun current(): Double = display.toDoubleOrNull() ?: 0.0

    fun applyPending(): Double {
        val left = accumulator ?: return current()
        val right = current()
        return when (pendingOp) {
            "+" -> left + right
            "−" -> left - right
            "×" -> left * right
            "÷" -> if (right == 0.0) Double.NaN else left / right
            else -> right
        }
    }

    fun equals() {
        val left = accumulator
        val op = pendingOp
        val right = current()
        val result = applyPending()
        if (left != null && op != null) {
            tape.add(0, "${trim(left)} $op ${trim(right)} = ${trim(result)}")
            if (tape.size > 12) tape.removeAt(tape.lastIndex)
        }
        display = trim(result)
        accumulator = null
        pendingOp = null
        freshEntry = true
    }

    fun setOperator(op: String) {
        if (pendingOp != null && !freshEntry) {
            val result = applyPending()
            display = trim(result)
            accumulator = result
        } else {
            accumulator = current()
        }
        pendingOp = op
        freshEntry = true
    }

    fun clearAll() {
        display = "0"
        accumulator = null
        pendingOp = null
        freshEntry = true
    }

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.Bottom
    ) {
        // The tape. Purely decorative to us, completely ordinary to anyone else.
        if (tape.isNotEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalAlignment = Alignment.End
            ) {
                tape.take(3).forEach {
                    Text(
                        it,
                        style = CodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            if (memory != 0.0) {
                Text(
                    "M",
                    style = CodeStyle,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            pendingOp?.let {
                Text(
                    "  $it",
                    style = CodeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .holdToReveal(onReveal = onReveal)
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 20.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            Text(
                display,
                style = NumeralStyle.copy(fontSize = 54.sp, letterSpacing = 0.sp),
                maxLines = 1,
                textAlign = TextAlign.End,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        Spacer(Modifier.height(4.dp))

        val rows = listOf(
            listOf("MC", "MR", "M+", "M−"),
            listOf("C", "±", "%", "÷"),
            listOf("7", "8", "9", "×"),
            listOf("4", "5", "6", "−"),
            listOf("1", "2", "3", "+"),
            listOf("0", ".", "⌫", "=")
        )

        rows.forEach { row ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                row.forEach { token ->
                    CalcKey(
                        token = token,
                        accent = token in listOf("÷", "×", "−", "+", "="),
                        muted = token in listOf("C", "±", "%", "MC", "MR", "M+", "M−", "⌫"),
                        small = token.length > 1 && token != "⌫"
                    ) {
                        when (token) {
                            "C" -> clearAll()
                            "=" -> equals()
                            "+", "−", "×", "÷" -> setOperator(token)
                            "⌫" -> {
                                display = if (display.length <= 1 || display == "Error") "0"
                                else display.dropLast(1)
                                if (display == "-") display = "0"
                            }

                            "±" -> display = when {
                                display.startsWith("-") -> display.drop(1)
                                display != "0" -> "-$display"
                                else -> display
                            }

                            "%" -> {
                                display = trim(current() / 100)
                                freshEntry = true
                            }

                            "MC" -> memory = 0.0
                            "MR" -> {
                                display = trim(memory)
                                freshEntry = true
                            }

                            "M+" -> {
                                memory += current()
                                freshEntry = true
                            }

                            "M−" -> {
                                memory -= current()
                                freshEntry = true
                            }

                            else -> input(token)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun RowScope.CalcKey(
    token: String,
    accent: Boolean,
    muted: Boolean,
    small: Boolean,
    onClick: () -> Unit
) {
    val background = when {
        accent -> MaterialTheme.colorScheme.primary
        muted -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surface
    }
    Box(
        modifier = Modifier
            .weight(1f)
            .aspectRatio(if (small) 1.9f else 1.15f)
            .clip(RoundedCornerShape(16.dp))
            .background(background)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            token,
            style = NumeralStyle.copy(
                fontSize = if (small) 15.sp else 22.sp,
                letterSpacing = 0.sp
            ),
            color = if (accent) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurface
        )
    }
}

internal fun trim(value: Double): String {
    if (value.isNaN() || value.isInfinite()) return "Error"
    return if (value == value.toLong().toDouble() && kotlin.math.abs(value) < 1e15) {
        value.toLong().toString()
    } else {
        value.toString().take(14)
    }
}
