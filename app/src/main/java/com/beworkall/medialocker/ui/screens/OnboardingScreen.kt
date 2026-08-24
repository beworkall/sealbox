package com.beworkall.medialocker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.beworkall.medialocker.crypto.BiometricKey
import com.beworkall.medialocker.data.DEFAULT_KEY_NOTE
import com.beworkall.medialocker.data.LockType
import com.beworkall.medialocker.security.BiometricGate
import com.beworkall.medialocker.security.DisguiseManager
import com.beworkall.medialocker.security.Session
import com.beworkall.medialocker.ui.components.Eyebrow
import com.beworkall.medialocker.ui.components.LockCreator
import com.beworkall.medialocker.ui.components.PATTERN_MIN_DOTS
import com.beworkall.medialocker.ui.components.PIN_MIN_LENGTH
import com.beworkall.medialocker.ui.components.Panel
import com.beworkall.medialocker.ui.theme.CodeStyle
import com.beworkall.medialocker.vm.SetupViewModel
import kotlinx.coroutines.launch

/**
 * No "what is your name" step.
 *
 * It asked for something the app never needed, and a vault that opens by asking who
 * you are reads as a vault. Setup now starts at the only question that matters.
 */
private enum class Step { CHOOSE, CREATE, BEHAVIOUR, BIOMETRIC, DECOY_LOCK, COVER, TUTORIAL }

@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    val vm: SetupViewModel = viewModel()
    var step by remember { mutableStateOf(Step.CHOOSE) }
    var lockType by remember { mutableStateOf(LockType.PIN) }
    var coverOn by remember { mutableStateOf(false) }
    var disguiseIndex by remember { mutableStateOf(1) }
    var keyNote by remember { mutableStateOf(DEFAULT_KEY_NOTE) }
    val busy by vm.busy.collectAsState()
    val failure by vm.failure.collectAsState()

    val total = Step.entries.size

    // The "that is your real lock" banner used to follow the user onto the next
    // screen and sit there with a dead Try again button. A failure belongs to the
    // step that produced it and nowhere else.
    LaunchedEffect(step) { vm.clearFailure() }

    // Setup is a stack, not a one-way corridor. Without this, the system back button
    // closed the app outright and threw away everything the user had entered.
    BackHandler(enabled = step != Step.CHOOSE) {
        step = previousStep(step, lockType)
    }

    if (step == Step.TUTORIAL) {
        CoverTutorial(
            disguiseIndex = disguiseIndex,
            keyNote = keyNote,
            showSettingsHelp = true,
            onDone = {
                vm.markTutorialSeen()
                vm.finish(onFinished)
            },
            onSkip = {
                coverOn = false
                vm.saveCover(false, disguiseIndex, keyNote) { vm.finish(onFinished) }
            }
        )
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (step != Step.CHOOSE) {
                TextButton(
                    onClick = { step = previousStep(step, lockType) },
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        modifier = Modifier.size(18.dp)
                    )
                    Text("  Back")
                }
                Spacer(Modifier.width(8.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Eyebrow("Step ${step.ordinal + 1} / $total")
        Spacer(Modifier.height(6.dp))
        StepRail(step.ordinal, total)
        Spacer(Modifier.height(28.dp))

        when (step) {
            Step.CHOOSE -> ChooseLockStep(
                selected = lockType,
                onSelect = { lockType = it },
                onNext = { step = Step.CREATE }
            )

            Step.CREATE -> LockCreator(
                lockType = lockType,
                busy = busy,
                firstPrompt = when (lockType) {
                    LockType.PATTERN -> "Draw your pattern"
                    LockType.PIN -> "Set a PIN"
                    LockType.PASSWORD -> "Set a password"
                },
                confirmPrompt = "Enter it again",
                body = when (lockType) {
                    LockType.PATTERN ->
                        "Connect at least $PATTERN_MIN_DOTS dots without lifting your finger."
                    LockType.PIN ->
                        "At least $PIN_MIN_LENGTH digits. Avoid birthdays — they are the first thing anyone tries."
                    LockType.PASSWORD ->
                        "This is what actually protects the files. Make it something no list contains."
                },
                confirmLabel = "Create vault",
                onCreated = { secret ->
                    vm.createVault(secret, lockType) {
                        step = if (lockType == LockType.PATTERN) Step.BIOMETRIC else Step.BEHAVIOUR
                    }
                }
            )

            Step.BEHAVIOUR -> BehaviourStep(
                lockType = lockType,
                onSet = { auto ->
                    vm.setAutoSubmit(auto)
                    step = Step.BIOMETRIC
                }
            )

            Step.BIOMETRIC -> BiometricStep(
                onDone = { step = Step.DECOY_LOCK },
                onEnabled = { vm.setBiometric(true) }
            )

            Step.DECOY_LOCK -> Column {
                LockCreator(
                    lockType = lockType,
                    busy = busy,
                    firstPrompt = when (lockType) {
                        LockType.PATTERN -> "Draw a decoy pattern"
                        LockType.PIN -> "Set a decoy PIN"
                        LockType.PASSWORD -> "Set a decoy password"
                    },
                    confirmPrompt = "Enter the decoy again",
                    body = "Optional, and the most useful thing here. Enter this instead of " +
                        "your real one and the vault opens completely empty — and stays empty " +
                        "for 24 hours no matter who tries. Your real lock ends that early. " +
                        "Nobody watching can tell the difference.",
                    confirmLabel = "Save decoy",
                    onCreated = { secret -> vm.saveDuress(secret) { step = Step.COVER } }
                )
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = { step = Step.COVER },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Skip for now") }
            }

            Step.COVER -> CoverStep(
                enabled = coverOn,
                onEnabledChange = { coverOn = it },
                disguiseIndex = disguiseIndex,
                onDisguiseChange = { disguiseIndex = it },
                keyNote = keyNote,
                onKeyNoteChange = { keyNote = it },
                onNext = {
                    vm.saveCover(coverOn, disguiseIndex, keyNote) {
                        if (coverOn) step = Step.TUTORIAL else vm.finish(onFinished)
                    }
                }
            )

            Step.TUTORIAL -> Unit   // drawn full-screen below
        }

        failure?.let {
            Spacer(Modifier.height(16.dp))
            Panel {
                Column {
                    Eyebrow("Setup failed", color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(10.dp))
                    TextButton(onClick = { vm.clearFailure() }) { Text("Try again") }
                }
            }
        }

        Spacer(Modifier.height(48.dp))
    }
}

/**
 * Mirrors the forward path exactly, including the branch where a pattern lock skips the
 * "open on last character" step — that question only makes sense for typed secrets.
 */
private fun previousStep(current: Step, lockType: LockType): Step = when (current) {
    Step.CHOOSE -> Step.CHOOSE
    Step.CREATE -> Step.CHOOSE
    Step.BEHAVIOUR -> Step.CREATE
    Step.BIOMETRIC -> if (lockType == LockType.PATTERN) Step.CREATE else Step.BEHAVIOUR
    Step.DECOY_LOCK -> Step.BIOMETRIC
    Step.COVER -> Step.DECOY_LOCK
    Step.TUTORIAL -> Step.COVER
}

@Composable
private fun StepRail(index: Int, total: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(total) { i ->
            Box(
                Modifier
                    .weight(1f)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(
                        if (i <= index) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.outlineVariant
                    )
            )
        }
    }
}

@Composable
private fun Heading(title: String, body: String) {
    Text(title, style = MaterialTheme.typography.displaySmall)
    Spacer(Modifier.height(10.dp))
    Text(
        body,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(24.dp))
}

// ------------------------------------------------------------ 2. lock choice

@Composable
private fun ChooseLockStep(
    selected: LockType,
    onSelect: (LockType) -> Unit,
    onNext: () -> Unit
) {
    Eyebrow("Sealbox — by Ayyaz, beworkall")
    Spacer(Modifier.height(12.dp))
    Heading(
        "Choose your lock",
        "One of these is required. You can add a fingerprint on top in a moment."
    )
    LockOption(
        title = "Pattern",
        detail = "At least $PATTERN_MIN_DOTS dots. Fast, but shoulder-surfable.",
        selected = selected == LockType.PATTERN
    ) { onSelect(LockType.PATTERN) }
    Spacer(Modifier.height(10.dp))
    LockOption(
        title = "PIN",
        detail = "At least $PIN_MIN_LENGTH digits. Good balance.",
        selected = selected == LockType.PIN
    ) { onSelect(LockType.PIN) }
    Spacer(Modifier.height(10.dp))
    LockOption(
        title = "Password",
        detail = "Letters, a number, a symbol. The strongest of the three.",
        selected = selected == LockType.PASSWORD
    ) { onSelect(LockType.PASSWORD) }
    Spacer(Modifier.height(24.dp))
    Button(onClick = onNext, modifier = Modifier.fillMaxWidth()) { Text("Continue") }
}

@Composable
private fun LockOption(
    title: String,
    detail: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(
                    if (selected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outline
                )
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// -------------------------------------------------------------- 4. behaviour

@Composable
private fun BehaviourStep(lockType: LockType, onSet: (Boolean) -> Unit) {
    var auto by remember { mutableStateOf(true) }

    Heading(
        "Unlock without pressing enter",
        if (lockType == LockType.PIN)
            "The vault opens the moment the last digit lands. One less tap, and no confirm button for a bystander to watch you press."
        else
            "The vault opens as soon as what you type is correct."
    )
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Open on last character", style = MaterialTheme.typography.titleMedium)
                Text(
                    "You can change this later in Settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = auto, onCheckedChange = { auto = it })
        }
    }
    Spacer(Modifier.height(20.dp))
    Button(onClick = { onSet(auto) }, modifier = Modifier.fillMaxWidth()) { Text("Continue") }
}

// -------------------------------------------------------------- 5. biometric

@Composable
private fun BiometricStep(onDone: () -> Unit, onEnabled: () -> Unit) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val scope = rememberScope()
    var status by remember { mutableStateOf<String?>(null) }
    val available = remember { BiometricGate.available(context) }

    Heading(
        "Add your fingerprint",
        "Optional. Your password still works, and it is the only way back in if the sensor refuses."
    )

    Panel {
        Column {
            Eyebrow("Sensor")
            Spacer(Modifier.height(6.dp))
            Text(BiometricGate.statusMessage(context), style = MaterialTheme.typography.bodyLarge)
        }
    }
    Spacer(Modifier.height(16.dp))

    status?.let {
        Text(it, style = CodeStyle, color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
    }

    Button(
        onClick = {
            if (activity == null) {
                status = "Could not open the sensor prompt"
                return@Button
            }
            val cipher = runCatching { BiometricKey.encryptCipher() }.getOrNull()
            if (cipher == null) {
                status = "This device would not create a fingerprint-bound key"
                return@Button
            }
            BiometricGate.prompt(
                activity = activity,
                title = "Add fingerprint",
                subtitle = "Confirm to bind it to your vault",
                cipher = cipher,
                onSuccess = { authorised ->
                    scope.launch {
                        val envelope = BiometricKey.seal(
                            authorised,
                            Session.currentKeyForBiometricEnrollment()
                        )
                        Session.store().writeBiometricEnvelope(envelope)
                        onEnabled()
                        onDone()
                    }
                },
                onFailure = { status = it }
            )
        },
        enabled = available,
        modifier = Modifier.fillMaxWidth()
    ) { Text("Use fingerprint") }

    Spacer(Modifier.height(8.dp))
    TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Skip") }
}

// ------------------------------------------------------- 6. cover screen

@Composable
private fun CoverStep(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    disguiseIndex: Int,
    onDisguiseChange: (Int) -> Unit,
    keyNote: String,
    onKeyNoteChange: (String) -> Unit,
    onNext: () -> Unit
) {
    Heading(
        "Disguise and cover",
        "One decision, two effects: it sets the icon and name on your home screen, and " +
            "it sets what the app looks like when it opens. They always match — an icon " +
            "that says Clock opening a calculator is what gets you caught."
    )

    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Open behind a cover", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Off means the app opens straight to your lock screen.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = enabled, onCheckedChange = onEnabledChange)
        }
    }

    if (enabled) {
        Spacer(Modifier.height(16.dp))
        Eyebrow("Appear as")
        Spacer(Modifier.height(8.dp))
        DisguiseManager.ALL.filter { it.index != 0 }.forEach { option ->
            LockOption(
                title = option.label,
                detail = coverGuideFor(option.index, keyNote).let {
                    "Opens as ${it.coverName}. Hold ${it.target}."
                },
                selected = option.index == disguiseIndex
            ) { onDisguiseChange(option.index) }
            Spacer(Modifier.height(8.dp))
        }

        if (disguiseIndex == 2) {
            Spacer(Modifier.height(8.dp))
            Panel {
                Column {
                    Eyebrow("Your key note")
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "The Notes cover holds real, editable notes. Pick which title is " +
                            "the door — holding that one note opens your vault, and every " +
                            "other note does nothing. Nothing on screen marks it.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = keyNote,
                        onValueChange = { if (it.length <= 24) onKeyNoteChange(it) },
                        label = { Text("Note title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    Spacer(Modifier.height(24.dp))
    Button(
        onClick = onNext,
        enabled = !enabled || disguiseIndex != 2 || keyNote.isNotBlank(),
        modifier = Modifier.fillMaxWidth()
    ) { Text(if (enabled) "Continue" else "Finish without a cover") }
}

@Composable
private fun rememberScope() = androidx.compose.runtime.rememberCoroutineScope()
