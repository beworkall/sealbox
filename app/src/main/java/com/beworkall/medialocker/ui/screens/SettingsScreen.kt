package com.beworkall.medialocker.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.beworkall.medialocker.data.DEFAULT_KEY_NOTE
import com.beworkall.medialocker.data.LockType
import com.beworkall.medialocker.data.ThemeMode
import com.beworkall.medialocker.security.Disguise
import com.beworkall.medialocker.security.DisguiseManager
import com.beworkall.medialocker.security.CrashLog
import com.beworkall.medialocker.security.DuressResult
import com.beworkall.medialocker.security.Session
import com.beworkall.medialocker.security.TamperGuard
import com.beworkall.medialocker.ui.components.DividerRule
import com.beworkall.medialocker.ui.components.Eyebrow
import com.beworkall.medialocker.ui.components.LockCreator
import com.beworkall.medialocker.ui.components.Panel
import com.beworkall.medialocker.ui.theme.CodeStyle
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val store = remember { Session.store() }
    val scope = rememberCoroutineScope()

    val theme by store.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
    val autoSubmit by store.autoSubmit.collectAsState(initial = true)
    val idleTimeout by store.idleTimeoutSeconds.collectAsState(initial = 40)
    val lockOnBackground by store.lockOnBackground.collectAsState(initial = true)
    val blockScreenshots by store.blockScreenshots.collectAsState(initial = true)
    val panicWipe by store.panicWipeEnabled.collectAsState(initial = false)
    val panicAttempts by store.panicWipeAttempts.collectAsState(initial = 10)
    val duressConfigured by store.duressConfigured.collectAsState(initial = false)
    val decoyEnabled by store.decoyEnabled.collectAsState(initial = false)
    val allowPickerGrace by store.allowPickerGrace.collectAsState(initial = true)
    val disguise by store.disguiseIndex.collectAsState(initial = 0)
    val keyNote by store.coverKeyNote.collectAsState(initial = DEFAULT_KEY_NOTE)

    var confirmWipe by remember { mutableStateOf(false) }
    var settingDecoyLock by remember { mutableStateOf(false) }
    var showTutorial by remember { mutableStateOf(false) }
    var editingKeyNote by remember { mutableStateOf<String?>(null) }
    var decoyLockError by remember { mutableStateOf<String?>(null) }
    var lockType by remember { mutableStateOf(LockType.PIN) }
    LaunchedEffect(Unit) { lockType = store.lockType() }
    val clipboard = LocalClipboardManager.current
    val crashReport = remember { CrashLog.read(context) }
    val warnings = remember { TamperGuard.scan(context) }

    if (showTutorial) {
        CoverTutorial(
            disguiseIndex = disguise,
            keyNote = keyNote,
            showSettingsHelp = false,
            onDone = {
                scope.launch { store.setTutorialSeen(true) }
                showTutorial = false
            },
            onSkip = {
                scope.launch {
                    store.setDecoy(false)
                    showTutorial = false
                }
            }
        )
        return
    }

    // Setting a decoy lock needs the same real estate as setting the real one — a
    // pattern grid does not fit in a dialog — so it takes over the screen.
    if (settingDecoyLock) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp)
        ) {
            Spacer(Modifier.height(32.dp))
            LockCreator(
                lockType = lockType,
                busy = false,
                firstPrompt = when (lockType) {
                    LockType.PATTERN -> "Draw a decoy pattern"
                    LockType.PIN -> "Set a decoy PIN"
                    LockType.PASSWORD -> "Set a decoy password"
                },
                confirmPrompt = "Enter the decoy again",
                body = "Enter this instead of your real lock and the vault opens empty, " +
                    "and stays empty for 24 hours. It has to be different from your real one.",
                confirmLabel = "Save decoy",
                externalError = decoyLockError,
                onCreated = { secret ->
                    scope.launch {
                        when (Session.setDuressSecret(secret)) {
                            DuressResult.Saved -> settingDecoyLock = false
                            DuressResult.SameAsReal ->
                                decoyLockError =
                                    "That is your real lock. The decoy has to be different."
                        }
                    }
                }
            )
            Spacer(Modifier.height(12.dp))
            TextButton(
                onClick = { settingDecoyLock = false },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Cancel") }
            Spacer(Modifier.height(40.dp))
        }
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.titleMedium) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            SectionHeader("Appearance")
            Panel {
                Column {
                    Text("Theme", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            TextButton(
                                onClick = { scope.launch { store.setThemeMode(mode) } }
                            ) {
                                Text(
                                    mode.name.lowercase().replaceFirstChar { it.uppercase() },
                                    color = if (theme == mode) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            SectionHeader("Locking")
            Panel {
                Column {
                    ToggleRow(
                        title = "Open on last character",
                        detail = "No confirm button. The vault opens as soon as what you typed is right.",
                        checked = autoSubmit
                    ) { scope.launch { store.setAutoSubmit(it) } }

                    DividerRule(Modifier.padding(vertical = 14.dp))

                    ToggleRow(
                        title = "Lock when the app leaves the screen",
                        detail = "Includes the recents switcher and any app that opens over this one.",
                        checked = lockOnBackground
                    ) { scope.launch { store.setLockOnBackground(it) } }

                    DividerRule(Modifier.padding(vertical = 14.dp))

                    ToggleRow(
                        title = "Stay unlocked while picking files",
                        detail = "Opening the file picker or a share sheet is something you " +
                            "asked for, so it does not count as leaving. Turn this off and " +
                            "adding files means unlocking again every time.",
                        checked = allowPickerGrace
                    ) { scope.launch { store.setAllowPickerGrace(it) } }

                    DividerRule(Modifier.padding(vertical = 14.dp))

                    Column {
                        Text("Lock after idle", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (idleTimeout == 0) "Never — not recommended"
                            else "$idleTimeout seconds without a touch",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Slider(
                            value = idleTimeout.toFloat(),
                            onValueChange = { scope.launch { store.setIdleTimeout(it.toInt()) } },
                            valueRange = 0f..300f,
                            steps = 29
                        )
                    }
                }
            }

            SectionHeader("Screen")
            Panel {
                ToggleRow(
                    title = "Block screenshots and recording",
                    detail = "Also hides the vault from the recents switcher preview. " +
                        "Turning this off is visible to every other app on the phone.",
                    checked = blockScreenshots
                ) { scope.launch { store.setBlockScreenshots(it) } }
            }

            SectionHeader("Under pressure")
            Panel {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                when (lockType) {
                                    LockType.PATTERN -> "Decoy pattern"
                                    LockType.PIN -> "Decoy PIN"
                                    LockType.PASSWORD -> "Decoy password"
                                },
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                if (duressConfigured)
                                    "Set. Entering it opens an empty vault for 24 hours."
                                else "Not set.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(onClick = {
                            decoyLockError = null
                            settingDecoyLock = true
                        }) { Text(if (duressConfigured) "Change" else "Set") }
                        if (duressConfigured) {
                            TextButton(onClick = { scope.launch { store.clearDuressConfig() } }) {
                                Text("Remove")
                            }
                        }
                    }

                    DividerRule(Modifier.padding(vertical = 14.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Cover screen", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (decoyEnabled)
                                    "On. The app opens as ${DisguiseManager.ALL[disguise].label}. " +
                                        "Press and hold the big element in the middle to reach your lock."
                                else "Off. The app opens straight to the lock screen.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = decoyEnabled,
                            onCheckedChange = { on ->
                                scope.launch {
                                    store.setDecoy(on)
                                    // Turning it on here goes through the same tutorial
                                    // as first-run. Nobody gets a cover they have not
                                    // been shown how to open.
                                    if (on) {
                                        store.setTutorialSeen(false)
                                        showTutorial = true
                                    }
                                }
                            }
                        )
                    }

                    if (decoyEnabled) {
                        Spacer(Modifier.height(4.dp))
                        Row {
                            TextButton(onClick = { showTutorial = true }) {
                                Text("Show tutorial")
                            }
                            if (disguise == 2) {
                                TextButton(onClick = { editingKeyNote = keyNote }) {
                                    Text("Change key note")
                                }
                            }
                        }
                    }

                    DividerRule(Modifier.padding(vertical = 14.dp))

                    ToggleRow(
                        title = "Erase after repeated failures",
                        detail = "After $panicAttempts wrong attempts the vault destroys its own key. " +
                            "Nothing comes back — not with your password, not with anything.",
                        checked = panicWipe
                    ) { scope.launch { store.setPanicWipe(it, panicAttempts) } }

                    if (panicWipe) {
                        Slider(
                            value = panicAttempts.toFloat(),
                            onValueChange = {
                                scope.launch { store.setPanicWipe(true, it.toInt()) }
                            },
                            valueRange = 5f..30f,
                            steps = 24
                        )
                    }
                }
            }

            SectionHeader("Disguise")
            Panel {
                Column {
                    Text(
                        "Sets the icon and name on your home screen — and, when the cover " +
                            "is on, what the app looks like when it opens. The launcher may " +
                            "take a moment to redraw — the icon changes the next time you " +
                            "leave the app, not instantly. After changing this, open the " +
                            "tutorial above to see which element to hold on the new cover.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    DisguiseManager.ALL.forEach { option ->
                        DisguiseRow(option, selected = option.index == disguise) {
                            // Stored now, swapped when you leave the app. Doing it on
                            // the spot can kill the task on some launchers.
                            scope.launch { store.setDisguiseIndex(option.index) }
                        }
                    }
                }
            }

            SectionHeader("This device")
            Panel {
                Column {
                    if (warnings.isEmpty()) {
                        Text(
                            "Nothing worth flagging.",
                            style = MaterialTheme.typography.bodyLarge
                        )
                    } else {
                        warnings.forEachIndexed { index, warning ->
                            if (index > 0) DividerRule(Modifier.padding(vertical = 12.dp))
                            Text(warning.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                warning.detail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (crashReport != null) {
                SectionHeader("Last crash")
                Panel {
                    Column {
                        Text(
                            "The app closed unexpectedly. This report stays on your phone " +
                                "unless you share it — it contains no filenames and nothing " +
                                "from your vault.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            crashReport.lineSequence().take(14).joinToString("\n"),
                            style = CodeStyle
                        )
                        Spacer(Modifier.height(12.dp))
                        Row {
                            TextButton(onClick = {
                                clipboard.setText(AnnotatedString(crashReport))
                            }) { Text("Copy report") }
                            TextButton(onClick = { CrashLog.clear(context) }) { Text("Dismiss") }
                        }
                    }
                }
            }

            SectionHeader("Danger")
            Panel {
                Column {
                    Text("Erase the vault", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Destroys the hardware key, shreds every container, and clears all " +
                            "settings. There is no export step and no confirmation email. " +
                            "It is gone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = { confirmWipe = true },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Erase everything") }
                }
            }

            SectionHeader("About")
            Panel {
                Column {
                    Text("Sealbox", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Built by Ayyaz — beworkall",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Version 1.1.1 · Open source · MIT",
                        style = CodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "No internet permission. No analytics. No accounts. Nothing in this " +
                            "app has ever left your phone, because the operating system will " +
                            "not let it. Read the code before you trust it with anything " +
                            "that matters.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(40.dp))
        }
    }

    editingKeyNote?.let { entry ->
        AlertDialog(
            onDismissRequest = { editingKeyNote = null },
            title = { Text("Key note") },
            text = {
                Column {
                    Text(
                        "Holding the note with this title opens your vault. Every other " +
                            "note does nothing. Pick something dull that belongs in a " +
                            "notes app."
                    )
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = entry,
                        onValueChange = { if (it.length <= 24) editingKeyNote = it },
                        label = { Text("Note title") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            store.setCoverKeyNote(entry.trim())
                            editingKeyNote = null
                        }
                    },
                    enabled = entry.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingKeyNote = null }) { Text("Cancel") }
            }
        )
    }

    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text("Erase the vault?") },
            text = { Text("Every locked file becomes permanently unreadable. This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            Session.wipeVault()
                            confirmWipe = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    )
                ) { Text("Erase") }
            },
            dismissButton = {
                TextButton(onClick = { confirmWipe = false }) { Text("Keep my files") }
            }
        )
    }
}

@Composable
private fun SectionHeader(text: String) {
    Spacer(Modifier.height(24.dp))
    Eyebrow(text)
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun ToggleRow(
    title: String,
    detail: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(
                detail,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.size(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun DisguiseRow(option: Disguise, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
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
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Text(option.label, style = MaterialTheme.typography.titleMedium)
            Text(
                option.note,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
