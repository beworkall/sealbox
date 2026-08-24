package com.beworkall.medialocker.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.beworkall.medialocker.data.ItemKind
import com.beworkall.medialocker.files.OriginalRemover
import com.beworkall.medialocker.security.LockGuard
import com.beworkall.medialocker.ui.components.Eyebrow
import com.beworkall.medialocker.ui.theme.CodeStyle
import com.beworkall.medialocker.vm.VaultViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    viewModel: VaultViewModel,
    onOpenItem: (String) -> Unit,
    onOpenSettings: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var selection by remember { mutableStateOf(setOf<String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pendingUris by remember { mutableStateOf<List<android.net.Uri>>(emptyList()) }

    val context = LocalContext.current

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) pendingUris = uris
    }

    // The system's own "allow this app to delete these photos?" sheet. It is the only
    // way to remove someone's gallery media on Android 11+, and the user sees exactly
    // what is about to go before it goes.
    val systemDelete = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.systemDeleteFinished(result.resultCode == android.app.Activity.RESULT_OK)
    }

    LaunchedEffect(state.awaitingSystemDelete) {
        val pending = state.awaitingSystemDelete
        if (pending.isEmpty()) return@LaunchedEffect
        val sender = OriginalRemover.deleteRequest(context, pending)
        if (sender == null) {
            viewModel.systemDeleteFinished(false)
        } else {
            LockGuard.beginExternalTask()
            systemDelete.launch(IntentSenderRequest.Builder(sender).build())
        }
    }

    LaunchedEffect(state.notice) {
        state.notice?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissNotice()
        }
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Snackbar(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ) { Text(data.visuals.message) }
            }
        },
        topBar = {
            TopAppBar(
                title = {
                    if (selection.isEmpty()) {
                        Column {
                            Text("Vault", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${state.entries.size} locked",
                                style = CodeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        Text("${selection.size} selected")
                    }
                },
                actions = {
                    if (selection.isEmpty()) {
                        IconButton(onClick = { viewModel.lockNow() }) {
                            Icon(Icons.Filled.Lock, contentDescription = "Lock now")
                        }
                        IconButton(onClick = onOpenSettings) {
                            Icon(Icons.Filled.Settings, contentDescription = "Settings")
                        }
                    } else {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(
                                Icons.Filled.DeleteForever,
                                contentDescription = "Shred selected",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                        IconButton(onClick = { selection = emptySet() }) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear selection")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            // Shown in ghost mode too. Hiding it would be a tell; an import there
            // simply fails with the same message a corrupt file would produce.
            if (selection.isEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = {
                        // The picker is another app. Without this the vault locks the
                        // instant it opens, and the selection is thrown away on return.
                        LockGuard.beginExternalTask()
                        picker.launch(arrayOf("*/*"))
                    },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Add files") }
                )
            }
        }
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            state.importing?.let { progress ->
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Eyebrow("Locking ${progress.done + progress.failed} of ${progress.total}")
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = {
                            (progress.done + progress.failed).toFloat() / progress.total
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (!state.ghost && state.entries.isNotEmpty()) {
                FilterRow(state.filter) { viewModel.setFilter(it) }
            }

            when {
                state.visible.isEmpty() -> EmptyState(
                    ghost = state.ghost,
                    filtered = state.filter != null || state.query.isNotBlank(),
                    onAdd = {
                        LockGuard.beginExternalTask()
                        picker.launch(arrayOf("*/*"))
                    }
                )

                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(minSize = 108.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.visible, key = { it.id }) { entry ->
                        VaultTile(
                            viewModel = viewModel,
                            id = entry.id,
                            name = entry.meta.name,
                            kind = entry.meta.kind,
                            hasThumb = entry.hasThumb,
                            selected = entry.id in selection,
                            selectionMode = selection.isNotEmpty(),
                            onClick = {
                                if (selection.isNotEmpty()) {
                                    selection = if (entry.id in selection)
                                        selection - entry.id else selection + entry.id
                                } else onOpenItem(entry.id)
                            },
                            onLongClick = { selection = selection + entry.id }
                        )
                    }
                }
            }
        }
    }

    if (pendingUris.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { pendingUris = emptyList() },
            title = { Text("Delete the originals?") },
            text = {
                Text(
                    if (OriginalRemover.systemDeleteSupported())
                        "The vault keeps its own encrypted copy either way. Leaving the originals " +
                            "in your gallery defeats the point. For gallery photos Android will " +
                            "ask you to confirm the deletion itself — that prompt is the system's, " +
                            "not ours."
                    else
                        "The vault keeps its own encrypted copy either way. Leaving the originals " +
                            "in your gallery defeats the point — but on this version of Android " +
                            "the app cannot remove gallery photos, so check afterwards."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.importAll(pendingUris, removeOriginals = true)
                    pendingUris = emptyList()
                }) { Text("Lock and delete originals") }
            },
            dismissButton = {
                TextButton(onClick = {
                    viewModel.importAll(pendingUris, removeOriginals = false)
                    pendingUris = emptyList()
                }) { Text("Keep originals") }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Shred ${selection.size}?") },
            text = { Text("Overwritten, then unlinked. There is no undo and no recycle bin.") },
            confirmButton = {
                Button(onClick = {
                    viewModel.delete(selection)
                    selection = emptySet()
                    confirmDelete = false
                }) { Text("Shred") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterRow(active: ItemKind?, onSelect: (ItemKind?) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AssistChip(onClick = { onSelect(null) }, label = { Text("All") })
        AssistChip(onClick = { onSelect(ItemKind.IMAGE) }, label = { Text("Photos") })
        AssistChip(onClick = { onSelect(ItemKind.VIDEO) }, label = { Text("Video") })
        AssistChip(onClick = { onSelect(ItemKind.OTHER) }, label = { Text("Files") })
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun VaultTile(
    viewModel: VaultViewModel,
    id: String,
    name: String,
    kind: ItemKind,
    hasThumb: Boolean,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    // Thumbnails are themselves encrypted containers, decrypted per tile and never
    // cached to disk. Coil is not used here on purpose — its disk cache would write
    // plaintext previews to storage.
    val bitmapState = androidx.compose.runtime.remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(id, hasThumb) {
        bitmapState.value = if (!hasThumb) null else runCatching {
            viewModel.repository.thumbnailBytes(id)?.let {
                android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size)
            }
        }.getOrNull()
    }
    val bitmap = bitmapState.value

    Box(
        Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .then(
                if (selected) Modifier.border(
                    3.dp,
                    MaterialTheme.colorScheme.primary,
                    RoundedCornerShape(10.dp)
                ) else Modifier
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        val image = bitmap
        if (image != null) {
            androidx.compose.foundation.Image(
                bitmap = image.asImageBitmap(),
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    when (kind) {
                        ItemKind.AUDIO -> Icons.Filled.AudioFile
                        ItemKind.DOCUMENT -> Icons.Filled.Article
                        else -> Icons.Filled.InsertDriveFile
                    },
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    name,
                    style = CodeStyle,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (kind == ItemKind.VIDEO) {
            Icon(
                Icons.Filled.PlayCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(34.dp)
            )
        }
    }
}

@Composable
private fun EmptyState(ghost: Boolean, filtered: Boolean, onAdd: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Ghost mode must look exactly like a genuinely empty vault. No hint, no
        // different wording, no icon that a second look would catch.
        Text(
            if (filtered && !ghost) "Nothing matches that filter." else "This vault is empty.",
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "Add photos, videos, or any other file and they stop existing anywhere else on this phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(20.dp))
        Button(onClick = onAdd) { Text("Add files") }
    }
}
