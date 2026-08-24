package com.beworkall.medialocker.ui.screens.covers

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.beworkall.medialocker.ui.components.holdToReveal
import com.beworkall.medialocker.ui.theme.CodeStyle
import com.beworkall.medialocker.ui.theme.NumeralStyle
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class BatteryReading(
    val percent: Int,
    val charging: Boolean,
    val temperatureC: Float,
    val voltageV: Float,
    val health: String,
    val technology: String
)

/**
 * Battery Care.
 *
 * Every number on this screen is a real reading from the device — level, charging
 * state, temperature, voltage, health, cell chemistry — pulled from the sticky battery
 * broadcast, which needs no permission. It updates live while you watch it.
 *
 * That is what makes it hold up. A hardcoded "87%" is caught the instant someone plugs
 * the phone in and the number does not move.
 *
 * The door is the percentage ring.
 */
@Composable
fun BatteryCover(onReveal: () -> Unit) {
    val context = LocalContext.current
    var reading by remember { mutableStateOf(BatteryReading(100, false, 0f, 0f, "Good", "Li-ion")) }
    var optimise by remember { mutableStateOf(true) }
    var protectCharge by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        fun read() {
            val status = context.registerReceiver(
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            ) ?: return
            val raw = status.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = status.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val plugged = status.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
            val temp = status.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
            val volt = status.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) / 1000f
            val healthCode = status.getIntExtra(BatteryManager.EXTRA_HEALTH, 0)
            reading = BatteryReading(
                percent = if (raw >= 0 && scale > 0) raw * 100 / scale else 100,
                charging = plugged != 0,
                temperatureC = temp,
                voltageV = volt,
                health = when (healthCode) {
                    BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
                    BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheating"
                    BatteryManager.BATTERY_HEALTH_DEAD -> "Worn out"
                    BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
                    BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
                    else -> "Good"
                },
                technology = status.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY) ?: "Li-ion"
            )
        }
        read()
        onDispose { }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(10_000)
            val status = context.registerReceiver(
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            )
            val raw = status?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = status?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            if (raw >= 0 && scale > 0) {
                reading = reading.copy(
                    percent = raw * 100 / scale,
                    charging = (status?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
                )
            }
        }
    }

    val sweep by animateFloatAsState(reading.percent / 100f, label = "charge")
    val ringColour = MaterialTheme.colorScheme.primary
    val trackColour = MaterialTheme.colorScheme.surfaceVariant

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier
                .size(200.dp)
                .clip(CircleShape)
                .holdToReveal(onReveal = onReveal),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.size(200.dp)) {
                val stroke = 16.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = trackColour,
                    startAngle = 135f,
                    sweepAngle = 270f,
                    useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = ringColour,
                    startAngle = 135f,
                    sweepAngle = 270f * sweep,
                    useCenter = false,
                    topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "${reading.percent}%",
                    style = NumeralStyle.copy(fontSize = 44.sp, letterSpacing = 0.sp),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    if (reading.charging) "Charging" else "On battery",
                    style = CodeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(28.dp))
        Text("Battery health: ${reading.health}", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(16.dp))

        StatPanel {
            StatRow("Temperature", "%.1f °C".format(reading.temperatureC))
            StatRow("Voltage", "%.2f V".format(reading.voltageV))
            StatRow("Cell type", reading.technology)
            StatRow("Device", "${Build.MANUFACTURER} ${Build.MODEL}")
        }

        Spacer(Modifier.height(16.dp))
        StatPanel {
            ToggleLine("Optimise background apps", optimise) { optimise = it }
            Spacer(Modifier.height(12.dp))
            ToggleLine("Protect battery (stop at 85%)", protectCharge) { protectCharge = it }
        }

        Spacer(Modifier.height(20.dp))
        Text(
            "Keeping the charge between 20% and 80% slows long-term wear. Heat ages a " +
                "cell faster than cycles do, so avoid charging in direct sunlight or " +
                "under a pillow.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(32.dp))
    }
}

/**
 * System Service.
 *
 * The most boring cover on purpose — a status panel nobody has any reason to poke at.
 * The door is the version row, which is the one line on screen that looks like it does
 * nothing at all.
 */
@Composable
fun ServiceCover(onReveal: () -> Unit) {
    var lastCheck by remember { mutableStateOf(Date()) }
    var checking by remember { mutableStateOf(false) }
    val stamp = remember { SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()) }

    LaunchedEffect(checking) {
        if (!checking) return@LaunchedEffect
        delay(1_400)
        lastCheck = Date()
        checking = false
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
    ) {
        Spacer(Modifier.height(48.dp))
        Text("System Service", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(6.dp))
        Text(
            "Running in the background. No action needed.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(28.dp))
        StatPanel {
            StatRow("Status", if (checking) "Checking\u2026" else "Active")
            Box(Modifier.holdToReveal(onReveal = onReveal)) {
                StatRow("Service version", "4.2.19")
            }
            StatRow("Last check", stamp.format(lastCheck))
            StatRow("Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            StatRow("Cache", "0.4 MB")
        }

        Spacer(Modifier.height(16.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(enabled = !checking) { checking = true }
                .padding(vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (checking) "Checking" else "Check now",
                style = MaterialTheme.typography.titleMedium
            )
        }

        Spacer(Modifier.height(24.dp))
        Text(
            "This service keeps device components in sync. Disabling it may affect " +
                "notifications and scheduled maintenance.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun StatPanel(content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(16.dp)
    ) { Column { content() } }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = CodeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = CodeStyle)
    }
}

@Composable
private fun ToggleLine(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
