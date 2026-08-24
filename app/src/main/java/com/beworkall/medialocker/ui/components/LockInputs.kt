package com.beworkall.medialocker.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beworkall.medialocker.ui.theme.CodeStyle
import com.beworkall.medialocker.ui.theme.NumeralStyle

const val PIN_MIN_LENGTH = 6
const val DURESS_PIN_LENGTH = 4
const val PASSWORD_MIN_LENGTH = 8

// ---------------------------------------------------------------------- PIN

@Composable
fun PinPips(
    length: Int,
    capacity: Int,
    error: Boolean,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        repeat(capacity) { index ->
            val filled = index < length
            val scale by animateFloatAsState(if (filled) 1f else 0.6f, label = "pip")
            Box(
                Modifier
                    .size(12.dp * scale)
                    .clip(CircleShape)
                    .background(
                        when {
                            error -> MaterialTheme.colorScheme.error
                            filled -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.outline
                        }
                    )
            )
        }
    }
}

/**
 * The keypad.
 *
 * [onSubmit] fires by itself once [autoSubmitAt] digits are in — that is the
 * "unlock without pressing enter" setting. When it is off, the check key appears
 * and the user decides when to commit.
 */
@Composable
fun PinPad(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    autoSubmitAt: Int?,
    maxLength: Int = 12,
    modifier: Modifier = Modifier
) {
    fun push(digit: String) {
        if (value.length >= maxLength) return
        val next = value + digit
        onValueChange(next)
        if (autoSubmitAt != null && next.length == autoSubmitAt) onSubmit()
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9")
        ).forEach { row ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                row.forEach { KeyCap(it) { push(it) } }
            }
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconKey(
                enabled = value.isNotEmpty(),
                content = {
                    Icon(
                        Icons.Filled.Backspace,
                        contentDescription = "Delete last digit",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            ) { if (value.isNotEmpty()) onValueChange(value.dropLast(1)) }

            KeyCap("0") { push("0") }

            if (autoSubmitAt == null) {
                IconKey(
                    enabled = value.length >= PIN_MIN_LENGTH,
                    content = {
                        Icon(
                            Icons.Filled.Check,
                            contentDescription = "Unlock",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    },
                    onClick = onSubmit
                )
            } else {
                Spacer(Modifier.size(72.dp))
            }
        }
    }
}

@Composable
private fun KeyCap(digit: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            digit,
            style = NumeralStyle.copy(letterSpacing = 0.sp),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun IconKey(
    enabled: Boolean,
    content: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(72.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        if (enabled) content()
    }
}

// ----------------------------------------------------------------- password

data class PasswordRules(
    val longEnough: Boolean,
    val hasUpper: Boolean,
    val hasLower: Boolean,
    val hasDigit: Boolean,
    val hasSymbol: Boolean
) {
    val allMet: Boolean get() = longEnough && hasUpper && hasLower && hasDigit && hasSymbol
}

fun evaluatePassword(value: String) = PasswordRules(
    longEnough = value.length >= PASSWORD_MIN_LENGTH,
    hasUpper = value.any { it.isUpperCase() },
    hasLower = value.any { it.isLowerCase() },
    hasDigit = value.any { it.isDigit() },
    hasSymbol = value.any { !it.isLetterOrDigit() }
)

@Composable
fun PasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    onDone: (() -> Unit)? = null
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        isError = isError,
        modifier = modifier.fillMaxWidth(),
        visualTransformation = if (visible) VisualTransformation.None
        else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (visible) "Hide password" else "Show password"
                )
            }
        }
    )
}

@Composable
fun PasswordChecklist(rules: PasswordRules, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        RuleLine("At least $PASSWORD_MIN_LENGTH characters", rules.longEnough)
        RuleLine("An uppercase letter", rules.hasUpper)
        RuleLine("A lowercase letter", rules.hasLower)
        RuleLine("A number", rules.hasDigit)
        RuleLine("A symbol", rules.hasSymbol)
    }
}

@Composable
private fun RuleLine(text: String, met: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(
                    if (met) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline
                )
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text,
            style = CodeStyle,
            color = if (met) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// -------------------------------------------------------------------- shared

@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier, color: Color? = null) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = color ?: MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier
    )
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(14.dp)
            )
            .padding(16.dp)
    ) { content() }
}

@Composable
fun DividerRule(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}
