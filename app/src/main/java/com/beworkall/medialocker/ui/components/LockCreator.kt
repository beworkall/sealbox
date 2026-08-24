package com.beworkall.medialocker.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.beworkall.medialocker.data.LockType
import com.beworkall.medialocker.ui.theme.CodeStyle

/**
 * One widget for every place the app asks someone to invent a secret: the real lock at
 * setup, the decoy lock, and changing either one later.
 *
 * It always asks twice. It always enforces the same minimums regardless of which screen
 * called it, because a decoy lock that could be weaker than the real one would be the
 * obvious thing to attack.
 */
@Composable
fun LockCreator(
    lockType: LockType,
    busy: Boolean,
    firstPrompt: String,
    confirmPrompt: String,
    body: String,
    confirmLabel: String = "Save",
    externalError: String? = null,
    modifier: Modifier = Modifier,
    onCreated: (CharArray) -> Unit
) {
    var stagedPattern by remember { mutableStateOf<List<Int>?>(null) }
    var stagedText by remember { mutableStateOf<String?>(null) }
    var value by remember { mutableStateOf("") }
    var confirmValue by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val awaitingConfirm = stagedPattern != null || stagedText != null

    Column(modifier.fillMaxWidth()) {
        Text(
            if (awaitingConfirm) confirmPrompt else firstPrompt,
            style = MaterialTheme.typography.displaySmall
        )
        Spacer(Modifier.height(10.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))

        when (lockType) {
            LockType.PATTERN -> {
                PatternLock(
                    dotColor = MaterialTheme.colorScheme.outline,
                    activeColor = MaterialTheme.colorScheme.primary,
                    trailColor = MaterialTheme.colorScheme.primary,
                    errorMode = error != null,
                    enabled = !busy
                ) { drawn ->
                    when {
                        drawn.size < PATTERN_MIN_DOTS ->
                            error = "Too short. Use at least $PATTERN_MIN_DOTS dots."

                        stagedPattern == null -> {
                            stagedPattern = drawn
                            error = null
                        }

                        stagedPattern != drawn -> {
                            stagedPattern = null
                            error = "Those did not match. Start again."
                        }

                        else -> onCreated(drawn.asPatternSecret())
                    }
                }
            }

            LockType.PIN -> {
                PinPips(
                    length = value.length,
                    capacity = maxOf(PIN_MIN_LENGTH, value.length),
                    error = error != null,
                    modifier = Modifier.padding(bottom = 20.dp)
                )
                PinPad(
                    value = value,
                    onValueChange = { if (!busy) { value = it; error = null } },
                    autoSubmitAt = null,
                    onSubmit = {
                        if (!busy) when {
                            value.length < PIN_MIN_LENGTH ->
                                error = "At least $PIN_MIN_LENGTH digits."

                            stagedText == null -> {
                                stagedText = value
                                value = ""
                            }

                            stagedText != value -> {
                                stagedText = null
                                value = ""
                                error = "Those did not match. Start again."
                            }

                            else -> onCreated(value.toCharArray())
                        }
                    }
                )
            }

            LockType.PASSWORD -> {
                val rules = evaluatePassword(value)
                val matched = value.isNotEmpty() && value == confirmValue
                PasswordField(
                    value = value,
                    onValueChange = { value = it; error = null },
                    label = "Password"
                )
                Spacer(Modifier.height(12.dp))
                PasswordChecklist(rules)
                Spacer(Modifier.height(16.dp))
                PasswordField(
                    value = confirmValue,
                    onValueChange = { confirmValue = it },
                    label = "Repeat password",
                    isError = confirmValue.isNotEmpty() && !matched
                )
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = { onCreated(value.toCharArray()) },
                    enabled = rules.allMet && matched && !busy,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(confirmLabel) }
            }
        }

        (externalError ?: error)?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error, style = CodeStyle)
        }

        if (busy) {
            Spacer(Modifier.height(16.dp))
            Text(
                "Working\u2026",
                style = CodeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
