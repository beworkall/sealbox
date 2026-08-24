package com.beworkall.medialocker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.beworkall.medialocker.crypto.BiometricKey
import com.beworkall.medialocker.data.LockType
import com.beworkall.medialocker.security.BiometricGate
import com.beworkall.medialocker.security.Session
import com.beworkall.medialocker.ui.components.Eyebrow
import com.beworkall.medialocker.ui.components.PIN_MIN_LENGTH
import com.beworkall.medialocker.ui.components.Panel
import com.beworkall.medialocker.ui.components.PasswordField
import com.beworkall.medialocker.ui.components.PatternLock
import com.beworkall.medialocker.ui.components.PinPad
import com.beworkall.medialocker.ui.components.PinPips
import com.beworkall.medialocker.ui.components.asPatternSecret
import com.beworkall.medialocker.ui.theme.CodeStyle
import com.beworkall.medialocker.vm.UnlockViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun UnlockScreen(onUnlocked: () -> Unit) {
    val vm: UnlockViewModel = viewModel()
    val state by vm.state.collectAsState()
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val scope = rememberCoroutineScope()

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var biometricNote by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(500)
        }
    }

    val lockedFor = ((state.lockedOutUntil - now) / 1000).coerceAtLeast(0)
    val locked = lockedFor > 0

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Eyebrow("Locked")
        Spacer(Modifier.height(8.dp))
        Text(
            when (state.lockType) {
                LockType.PATTERN -> "Draw your pattern"
                LockType.PIN -> "Enter your PIN"
                LockType.PASSWORD -> "Enter your password"
            },
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(28.dp))

        if (state.blockedBy != null) {
            Panel {
                Column {
                    Eyebrow("Refusing to open", color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(6.dp))
                    Text(state.blockedBy!!.detail, style = MaterialTheme.typography.bodyLarge)
                }
            }
            return@Column
        }

        if (locked) {
            Panel {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Eyebrow("Cooling down")
                    Spacer(Modifier.height(8.dp))
                    Text(formatDuration(lockedFor), style = MaterialTheme.typography.displaySmall)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Each wrong attempt makes the next wait longer.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            when (state.lockType) {
                LockType.PATTERN -> PatternUnlock(vm, onUnlocked)
                LockType.PIN -> PinUnlock(vm, state.autoSubmit, onUnlocked)
                LockType.PASSWORD -> PasswordUnlock(vm, onUnlocked)
            }
        }

        state.message?.let {
            Spacer(Modifier.height(16.dp))
            Text(
                it,
                style = CodeStyle,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center
            )
        }

        if (state.biometricEnabled && !locked) {
            Spacer(Modifier.height(20.dp))
            TextButton(onClick = {
                scope.launch {
                    val envelope = Session.store().biometricEnvelope()
                    if (envelope == null || activity == null) {
                        biometricNote = "Fingerprint unlock is not set up on this vault"
                        return@launch
                    }
                    val cipher = runCatching { BiometricKey.decryptCipher(envelope) }.getOrNull()
                    if (cipher == null) {
                        // Happens when a new fingerprint was enrolled — by design.
                        biometricNote = "Fingerprints changed on this phone. Use your password."
                        return@launch
                    }
                    BiometricGate.prompt(
                        activity = activity,
                        title = "Unlock vault",
                        subtitle = "Touch the sensor",
                        cipher = cipher,
                        onSuccess = { authorised ->
                            scope.launch {
                                val master = runCatching {
                                    BiometricKey.open(authorised, envelope)
                                }.getOrNull()
                                if (master == null) {
                                    biometricNote = "That did not unwrap. Use your password."
                                } else {
                                    Session.adoptKeyFromBiometric(master)
                                    onUnlocked()
                                }
                            }
                        },
                        onFailure = { biometricNote = it }
                    )
                }
            }) {
                Icon(Icons.Filled.Fingerprint, contentDescription = null)
                Text("  Use fingerprint")
            }
            biometricNote?.let {
                Text(
                    it,
                    style = CodeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }

        if (state.warnings.isNotEmpty() && !locked) {
            Spacer(Modifier.height(28.dp))
            Panel {
                Column {
                    Eyebrow("This device")
                    Spacer(Modifier.height(8.dp))
                    state.warnings.forEach {
                        Text("• ${it.label}", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun PatternUnlock(vm: UnlockViewModel, onUnlocked: () -> Unit) {
    val state by vm.state.collectAsState()
    PatternLock(
        dotColor = MaterialTheme.colorScheme.outline,
        activeColor = MaterialTheme.colorScheme.primary,
        trailColor = MaterialTheme.colorScheme.primary,
        errorMode = state.error,
        enabled = !state.busy
    ) { drawn ->
        vm.submit(drawn.asPatternSecret(), onSuccess = onUnlocked, onGhost = onUnlocked)
    }
}

@Composable
private fun PinUnlock(vm: UnlockViewModel, autoSubmit: Boolean, onUnlocked: () -> Unit) {
    val state by vm.state.collectAsState()
    var value by remember { mutableStateOf("") }

    PinPips(
        length = value.length,
        capacity = maxOf(PIN_MIN_LENGTH, value.length),
        error = state.error,
        modifier = Modifier.padding(bottom = 24.dp)
    )

    // "Unlock without pressing enter", debounced.
    //
    // We deliberately do not store how long the real PIN is — that would be a free
    // hint to anyone reading the config. So instead of firing on an exact length, we
    // wait for a short pause in typing. In practice that means one key derivation,
    // not one per digit, and a 6-digit and a 9-digit PIN both just work.
    LaunchedEffect(value, autoSubmit) {
        if (!autoSubmit || value.length < PIN_MIN_LENGTH) return@LaunchedEffect
        delay(650)
        vm.submit(value.toCharArray(), onSuccess = onUnlocked, onGhost = onUnlocked)
    }

    PinPad(
        value = value,
        onValueChange = {
            value = it
            vm.clearMessage()
        },
        autoSubmitAt = null,
        onSubmit = {
            vm.submit(value.toCharArray(), onSuccess = onUnlocked, onGhost = onUnlocked)
            value = ""
        }
    )
}

@Composable
private fun PasswordUnlock(vm: UnlockViewModel, onUnlocked: () -> Unit) {
    val state by vm.state.collectAsState()
    var value by remember { mutableStateOf("") }

    LaunchedEffect(value, state.autoSubmit) {
        if (!state.autoSubmit || value.length < 8) return@LaunchedEffect
        delay(900)
        vm.submit(value.toCharArray(), onSuccess = onUnlocked, onGhost = onUnlocked)
    }

    PasswordField(
        value = value,
        onValueChange = {
            value = it
            vm.clearMessage()
        },
        label = "Password",
        isError = state.error
    )
    Spacer(Modifier.height(16.dp))
    Button(
        onClick = { vm.submit(value.toCharArray(), onSuccess = onUnlocked, onGhost = onUnlocked) },
        enabled = value.isNotEmpty() && !state.busy,
        modifier = Modifier.fillMaxWidth()
    ) { Text("Unlock") }
}

private fun formatDuration(seconds: Long): String {
    val m = seconds / 60
    val s = seconds % 60
    return if (m > 0) "%d:%02d".format(m, s) else "${s}s"
}
