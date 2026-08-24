package com.beworkall.medialocker.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.beworkall.medialocker.ui.components.Eyebrow
import com.beworkall.medialocker.ui.components.Panel
import com.beworkall.medialocker.ui.components.REVEAL_HOLD_MILLIS
import com.beworkall.medialocker.ui.components.holdToReveal
import com.beworkall.medialocker.ui.theme.CodeStyle

/** What to hold on each cover, in words the user will actually remember. */
data class CoverGuide(
    val coverName: String,
    val target: String,
    val where: String,
    val alsoTry: String
)

fun coverGuideFor(disguiseIndex: Int, keyNote: String): CoverGuide = when (disguiseIndex) {
    2 -> CoverGuide(
        coverName = "Notes",
        target = "the note titled \"$keyNote\"",
        where = "in the list, third from the top. Tapping it just opens the note like " +
            "any other — you have to hold it.",
        alsoTry = "Add and edit notes freely. A notes app nobody has ever written in " +
            "looks wrong. Just never put anything real in there."
    )

    3 -> CoverGuide(
        coverName = "Clock",
        target = "the big time",
        where = "on the Clock tab. The alarm, stopwatch and timer tabs all work and " +
            "none of them open anything.",
        alsoTry = "Run the stopwatch, set a timer. It behaves like a clock app because " +
            "it is one."
    )

    4 -> CoverGuide(
        coverName = "System Service",
        target = "the \"Service version\" row",
        where = "in the status panel — the line that looks like it does nothing.",
        alsoTry = "\"Check now\" runs a fake check. Everything else is inert."
    )

    5 -> CoverGuide(
        coverName = "Battery Care",
        target = "the percentage circle",
        where = "the big ring in the middle of the screen.",
        alsoTry = "The readings are real — level, temperature, voltage, health. They " +
            "move when you plug the phone in, which is what sells it."
    )

    else -> CoverGuide(
        coverName = "Calculator",
        target = "the answer display",
        where = "the big number at the top, above the keys.",
        alsoTry = "It calculates properly — chained sums, percent, memory keys, a tape " +
            "of past results. Do your actual arithmetic on it."
    )
}

/**
 * The tutorial.
 *
 * A cover screen is useless if the owner cannot get past it, and the failure mode is
 * brutal: you are locked out of your own files with no error message, because from the
 * outside a cover that will not open looks exactly like a cover that is working. So
 * this screen exists, it names the exact thing to hold, and it makes the user actually
 * do it once before the vault will accept the setting.
 *
 * Practising it here is not ceremony. It is the difference between "I forgot" and "I
 * did it once and it worked".
 */
@Composable
fun CoverTutorial(
    disguiseIndex: Int,
    keyNote: String,
    showSettingsHelp: Boolean,
    onDone: () -> Unit,
    onSkip: (() -> Unit)? = null
) {
    val guide = coverGuideFor(disguiseIndex, keyNote)
    var practised by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Spacer(Modifier.height(32.dp))
        Eyebrow("How to get in")
        Spacer(Modifier.height(8.dp))
        Text(
            "Your app will open as ${guide.coverName}",
            style = MaterialTheme.typography.displaySmall
        )
        Spacer(Modifier.height(12.dp))
        Text(
            "No lock screen, nothing that looks like a vault. To reach your files you " +
                "press and hold one thing.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(24.dp))
        Panel {
            Column {
                Eyebrow("Hold this")
                Spacer(Modifier.height(8.dp))
                Text(guide.target, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                Text(
                    guide.where,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Hold for about ${REVEAL_HOLD_MILLIS / 1000.0} seconds — longer than a " +
                        "normal long press, so you cannot trip it by accident. The phone " +
                        "buzzes once when it opens.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // The practice target. Same gesture, same timing, same buzz as the real one.
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(
                    if (practised) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surfaceVariant
                )
                .holdToReveal(enabled = !practised) { practised = true }
                .padding(vertical = 34.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    if (practised) "That is the gesture" else "Try it here",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (practised) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (practised) "It will feel the same on the cover"
                    else "Press and keep holding",
                    style = CodeStyle,
                    color = if (practised) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        Panel {
            Column {
                Eyebrow("Also worth knowing")
                Spacer(Modifier.height(8.dp))
                Text(
                    guide.alsoTry,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (showSettingsHelp) {
            Spacer(Modifier.height(16.dp))
            Panel {
                Column {
                    Eyebrow("Where everything else lives")
                    Spacer(Modifier.height(8.dp))
                    HelpLine("1", "Get past the cover, then unlock with your real lock.")
                    HelpLine("2", "Tap the gear at the top right of your vault.")
                    HelpLine(
                        "3",
                        "Settings holds the disguise, the decoy lock, auto-lock timing, " +
                            "screenshot blocking, themes, and this tutorial again."
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "Change the disguise and the cover changes with it. Come back to " +
                            "Settings → Cover screen → Show tutorial to see the new one.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Panel {
            Column {
                Eyebrow("If you ever get stuck", color = MaterialTheme.colorScheme.error)
                Spacer(Modifier.height(8.dp))
                Text(
                    "There is no backdoor and no recovery — that is the point of the app. " +
                        "If you forget the gesture, uninstalling and reinstalling clears " +
                        "everything, including your files. Practise it now instead.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        Button(
            onClick = onDone,
            enabled = practised,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (practised) "Got it" else "Try the gesture first") }

        onSkip?.let {
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = it, modifier = Modifier.fillMaxWidth()) {
                Text("Turn the cover off instead")
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "The disguised icon stays either way — the app just opens straight to " +
                    "your lock screen instead of behind a cover.",
                style = CodeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
private fun HelpLine(number: String, text: String) {
    Row(
        Modifier.padding(vertical = 5.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center
        ) {
            Text(
                number,
                style = CodeStyle,
                color = MaterialTheme.colorScheme.onPrimary
            )
        }
        Spacer(Modifier.size(10.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
