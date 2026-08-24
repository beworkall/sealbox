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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.beworkall.medialocker.security.Session
import com.beworkall.medialocker.ui.components.holdToReveal
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

data class DecoyNote(val title: String, val body: String)

/**
 * A notes app where the notes are real.
 *
 * You can add, edit and delete them, and they survive restarts. That matters more here
 * than on the other covers: an empty or obviously-fake notes app invites exactly the
 * scrutiny the cover exists to avoid, and a list of five notes nobody has ever touched
 * looks wrong to anyone paying attention. Write your actual shopping list in it.
 *
 * The door is **one note that you choose** — held down, not tapped. Tapping it opens
 * the note like any other. That is the point: the way in is an ordinary-looking item
 * in an ordinary list, and there is nothing on screen to mark which one it is. Even
 * someone who suspects the app is a vault has to guess which note, and holding the
 * wrong one does nothing at all.
 *
 * These notes are stored in plain preferences on purpose. They are meant to be read.
 * Never put anything real in them.
 */
@Composable
fun NotesCover(onReveal: () -> Unit) {
    val store = remember { Session.store() }
    val scope = rememberCoroutineScope()

    val keyNote by store.coverKeyNote.collectAsState(initial = "")
    val storedJson by store.coverNotes.collectAsState(initial = null)

    var notes by remember { mutableStateOf(listOf<DecoyNote>()) }
    var loaded by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Int?>(null) }
    var draftTitle by remember { mutableStateOf("") }
    var draftBody by remember { mutableStateOf("") }

    LaunchedEffect(storedJson, keyNote) {
        if (loaded) return@LaunchedEffect
        notes = decode(storedJson) ?: seedNotes(keyNote)
        loaded = true
    }

    fun persist(next: List<DecoyNote>) {
        notes = next
        scope.launch { store.setCoverNotes(encode(next)) }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = {
                draftTitle = ""
                draftBody = ""
                editing = -1
            }) { Icon(Icons.Filled.Add, contentDescription = "New note") }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp)
        ) {
            Spacer(Modifier.height(24.dp))
            Text("Notes", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(16.dp))

            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(notes) { note ->
                    val isDoor = note.title.equals(keyNote, ignoreCase = true)
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            // Only the chosen note carries the gesture. Every other note
                            // is inert, so an intruder mashing the list finds nothing.
                            .then(
                                if (isDoor) Modifier.holdToReveal(onReveal = onReveal)
                                else Modifier
                            )
                            .clickable {
                                val index = notes.indexOf(note)
                                draftTitle = note.title
                                draftBody = note.body
                                editing = index
                            }
                            .padding(16.dp)
                    ) {
                        Column {
                            Text(note.title, style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                note.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    editing?.let { index ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (index < 0) "New note" else "Edit note") },
            text = {
                Column {
                    OutlinedTextField(
                        value = draftTitle,
                        onValueChange = { draftTitle = it },
                        label = { Text("Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = draftBody,
                        onValueChange = { draftBody = it },
                        label = { Text("Note") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val note = DecoyNote(draftTitle.trim(), draftBody.trim())
                        persist(
                            if (index < 0) notes + note
                            else notes.toMutableList().also { it[index] = note }
                        )
                        editing = null
                    },
                    enabled = draftTitle.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (index >= 0) {
                        TextButton(onClick = {
                            persist(notes.filterIndexed { i, _ -> i != index })
                            editing = null
                        }) { Text("Delete") }
                    }
                    TextButton(onClick = { editing = null }) { Text("Cancel") }
                }
            }
        )
    }
}

/**
 * The starter list. The user's chosen key note is slipped into the middle rather than
 * placed first or last, because the ends of a list are where eyes land.
 */
private fun seedNotes(keyNote: String): List<DecoyNote> {
    val base = mutableListOf(
        DecoyNote("Shopping", "milk, rice, cooking oil, onions, tea"),
        DecoyNote("Bike", "chain needs oil, front brake feels soft"),
        DecoyNote("Numbers", "plumber 0301, landlord 0333"),
        DecoyNote("Later", "renew the sim registration before it expires")
    )
    val key = keyNote.ifBlank { "Router" }
    if (base.none { it.title.equals(key, ignoreCase = true) }) {
        base.add(2, DecoyNote(key, "restart it if the wifi drops again"))
    }
    return base
}

private fun encode(notes: List<DecoyNote>): String {
    val array = JSONArray()
    notes.forEach {
        array.put(JSONObject().put("t", it.title).put("b", it.body))
    }
    return array.toString()
}

private fun decode(json: String?): List<DecoyNote>? {
    if (json.isNullOrBlank()) return null
    return runCatching {
        val array = JSONArray(json)
        (0 until array.length()).map {
            val o = array.getJSONObject(it)
            DecoyNote(o.optString("t"), o.optString("b"))
        }
    }.getOrNull()
}
