package com.beworkall.medialocker.ui.screens.covers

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class DecoyAlarm(val time: String, val label: String, val on: Boolean)

/**
 * A clock app with four working tabs.
 *
 * The stopwatch really runs and laps. The timer really counts down. The alarms toggle
 * and persist for the session. Someone who taps through every tab finds a clock app,
 * which is the entire job.
 *
 * The door is the big time on the Clock tab. Note that it is on the *first* tab and
 * nowhere else — an intruder poking at the stopwatch cannot stumble into it.
 */
@Composable
fun ClockCover(onReveal: () -> Unit) {
    var tab by remember { mutableStateOf(0) }
    val tabs = listOf("Clock", "Alarm", "Stopwatch", "Timer")

    Column(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            tabs.forEachIndexed { index, label ->
                Text(
                    label,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (tab == index) MaterialTheme.colorScheme.onBackground
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { tab = index }
                        .padding(vertical = 6.dp, horizontal = 2.dp)
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        when (tab) {
            0 -> ClockTab(onReveal)
            1 -> AlarmTab()
            2 -> StopwatchTab()
            else -> TimerTab()
        }
    }
}

@Composable
private fun ClockTab(onReveal: () -> Unit) {
    var now by remember { mutableStateOf(Date()) }
    val hhmm = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val ss = remember { SimpleDateFormat("ss", Locale.getDefault()) }
    val full = remember { SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()) }

    LaunchedEffect(Unit) {
        while (true) {
            now = Date()
            delay(1_000)
        }
    }

    Column(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(20.dp))
                .holdToReveal(onReveal = onReveal)
                .padding(horizontal = 24.dp, vertical = 18.dp)
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    hhmm.format(now),
                    style = NumeralStyle.copy(fontSize = 76.sp, letterSpacing = 0.sp),
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    ss.format(now),
                    style = NumeralStyle.copy(fontSize = 28.sp, letterSpacing = 0.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp, bottom = 14.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            full.format(now),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(40.dp))
        listOf("Dubai" to -1, "London" to -4, "New York" to -9).forEach { (city, offset) ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(city, style = MaterialTheme.typography.bodyLarge)
                Text(
                    shiftedTime(now, offset),
                    style = CodeStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun shiftedTime(now: Date, hours: Int): String {
    val shifted = Date(now.time + hours * 3_600_000L)
    return SimpleDateFormat("HH:mm", Locale.getDefault()).format(shifted)
}

@Composable
private fun AlarmTab() {
    val alarms = remember {
        listOf(
            DecoyAlarm("06:30", "Weekdays", true),
            DecoyAlarm("07:15", "Weekdays", false),
            DecoyAlarm("13:00", "Medicine", true),
            DecoyAlarm("22:45", "Wind down", false)
        ).toMutableStateList()
    }

    LazyColumn(Modifier.fillMaxSize()) {
        items(alarms.size) { index ->
            val alarm = alarms[index]
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        alarm.time,
                        style = NumeralStyle.copy(fontSize = 34.sp, letterSpacing = 0.sp),
                        color = if (alarm.on) MaterialTheme.colorScheme.onBackground
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        alarm.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = alarm.on,
                    onCheckedChange = { alarms[index] = alarm.copy(on = it) }
                )
            }
        }
    }
}

@Composable
private fun StopwatchTab() {
    var running by remember { mutableStateOf(false) }
    var elapsed by remember { mutableStateOf(0L) }
    val laps = remember { mutableListOf<Long>().toMutableStateList() }

    LaunchedEffect(running) {
        while (running) {
            delay(37)
            elapsed += 37
        }
    }

    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(40.dp))
        Text(
            stopwatchText(elapsed),
            style = NumeralStyle.copy(fontSize = 52.sp, letterSpacing = 0.sp),
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(28.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = {
                if (running) laps.add(0, elapsed) else {
                    elapsed = 0
                    laps.clear()
                }
            }) { Text(if (running) "Lap" else "Reset") }
            Button(onClick = { running = !running }) {
                Text(if (running) "Stop" else "Start")
            }
        }
        Spacer(Modifier.height(20.dp))
        LazyColumn(Modifier.fillMaxWidth()) {
            items(laps) { lap ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Lap ${laps.size - laps.indexOf(lap)}",
                        style = CodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(stopwatchText(lap), style = CodeStyle)
                }
            }
        }
    }
}

private fun stopwatchText(millis: Long): String {
    val minutes = millis / 60_000
    val seconds = (millis / 1_000) % 60
    val hundredths = (millis % 1_000) / 10
    return "%02d:%02d.%02d".format(minutes, seconds, hundredths)
}

@Composable
private fun TimerTab() {
    var totalSeconds by remember { mutableStateOf(300) }
    var remaining by remember { mutableStateOf(300) }
    var running by remember { mutableStateOf(false) }

    LaunchedEffect(running) {
        while (running && remaining > 0) {
            delay(1_000)
            remaining -= 1
        }
        if (remaining <= 0) running = false
    }

    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(32.dp))
        Box(
            Modifier
                .size(200.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Text(
                "%d:%02d".format(remaining / 60, remaining % 60),
                style = NumeralStyle.copy(fontSize = 46.sp, letterSpacing = 0.sp),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(1, 5, 10, 30).forEach { minutes ->
                OutlinedButton(onClick = {
                    running = false
                    totalSeconds = minutes * 60
                    remaining = totalSeconds
                }) { Text("${minutes}m") }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(onClick = {
                running = false
                remaining = totalSeconds
            }) { Text("Reset") }
            Button(
                onClick = { running = !running },
                enabled = remaining > 0
            ) { Text(if (running) "Pause" else "Start") }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            if (remaining == 0) "Time is up" else "",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center
        )
    }
}
