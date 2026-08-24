package com.beworkall.medialocker.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView
import com.beworkall.medialocker.data.ItemKind
import com.beworkall.medialocker.data.ItemMeta
import com.beworkall.medialocker.files.EncryptedDataSource
import com.beworkall.medialocker.files.VaultRepository
import com.beworkall.medialocker.security.LockGuard
import com.beworkall.medialocker.ui.components.Eyebrow
import com.beworkall.medialocker.ui.components.Panel
import com.beworkall.medialocker.ui.theme.CodeStyle
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(itemId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val repo = remember { VaultRepository(context) }
    val scope = rememberCoroutineScope()
    var notice by remember { mutableStateOf<String?>(null) }

    val metaState = androidx.compose.runtime.remember { mutableStateOf<ItemMeta?>(null) }
    LaunchedEffect(itemId) {
        metaState.value = runCatching { repo.meta(itemId) }.getOrNull()
    }
    val meta = metaState.value

    val exporter = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = repo.exportTo(itemId, uri)
                notice = if (result.isSuccess)
                    "Saved outside the vault. That copy is not protected."
                else "Could not write there."
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        meta?.name ?: "",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        scope.launch {
                            shareItem(context, repo, itemId)?.let { notice = it }
                        }
                    }) {
                        Icon(Icons.Filled.IosShare, contentDescription = "Share a copy")
                    }
                    IconButton(onClick = {
                        LockGuard.beginExternalTask()
                        exporter.launch(meta?.name ?: "file")
                    }) {
                        Icon(Icons.Filled.SaveAlt, contentDescription = "Export a copy")
                    }
                }
            )
        }
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (val current = meta) {
                null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }

                else -> when (current.kind) {
                    ItemKind.IMAGE -> ImageView(repo, itemId)
                    ItemKind.VIDEO, ItemKind.AUDIO -> MediaView(repo, itemId)
                    else -> FileView(
                        meta = current,
                        onShare = {
                            scope.launch { shareItem(context, repo, itemId)?.let { notice = it } }
                        },
                        onExport = {
                            LockGuard.beginExternalTask()
                            exporter.launch(current.name)
                        }
                    )
                }
            }

            notice?.let {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(12.dp)
                ) {
                    Text(it, style = CodeStyle)
                }
            }
        }
    }
}

@Composable
private fun ImageView(repo: VaultRepository, id: String) {
    val bitmapState = androidx.compose.runtime.remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(id) {
        bitmapState.value = runCatching {
            val bytes = repo.readAll(id)
            android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        }.getOrNull()
    }
    val bitmap = bitmapState.value

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val image = bitmap
        if (image == null) CircularProgressIndicator()
        else Image(
            bitmap = image.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/**
 * Plays straight out of the encrypted container.
 *
 * There is no temp file here — ExoPlayer reads through [EncryptedDataSource], which
 * decrypts one chunk at a time in memory. Scrubbing works because the container is
 * chunk-addressable. This is why the vault does not need to hand videos to an
 * external player to be usable.
 */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
@Composable
private fun MediaView(repo: VaultRepository, id: String) {
    val context = LocalContext.current
    var player by remember { mutableStateOf<ExoPlayer?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(id) {
        runCatching {
            val key = repo.fileKey(id)
            val factory = EncryptedDataSource.Factory(repo.blobFile(id), key)
            val source = ProgressiveMediaSource.Factory(factory)
                .createMediaSource(MediaItem.fromUri(android.net.Uri.parse("locker://$id")))
            ExoPlayer.Builder(context).build().apply {
                setMediaSource(source)
                prepare()
                playWhenReady = true
            }
        }.onSuccess { player = it }
            .onFailure { failure = "This file could not be played inside the vault." }
    }

    DisposableEffect(Unit) {
        onDispose {
            player?.release()
            player = null
        }
    }

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val current = player
        when {
            failure != null -> Text(failure!!, textAlign = TextAlign.Center)
            current == null -> CircularProgressIndicator()
            else -> AndroidView(
                factory = { ctx -> PlayerView(ctx).apply { this.player = current } },
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun FileView(meta: ItemMeta, onShare: () -> Unit, onExport: () -> Unit) {
    val formatter = remember { SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
    ) {
        Panel {
            Column {
                Eyebrow("Locked file")
                Spacer(Modifier.height(10.dp))
                Text(meta.name, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(14.dp))
                MetaRow("Type", meta.mime)
                MetaRow("Original size", humanSize(meta.size))
                MetaRow("Added", formatter.format(Date(meta.addedAt)))
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "The vault has no viewer for this format. You can hand a temporary copy to " +
                "another app, or save it somewhere you choose. Both create plaintext that " +
                "the vault no longer controls — the temporary copy is shredded the moment " +
                "the vault locks.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))
        OutlinedButton(onClick = onShare, modifier = Modifier.fillMaxWidth()) {
            Text("Open with another app")
        }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(onClick = onExport, modifier = Modifier.fillMaxWidth()) {
            Text("Save a copy")
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = CodeStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = CodeStyle, maxLines = 1)
    }
}

/**
 * Stages a decrypted copy and hands out a one-shot URI grant. LockGuard is told to
 * expect us to leave the foreground, so opening a PDF does not slam the vault shut
 * behind the user.
 */
private suspend fun shareItem(
    context: android.content.Context,
    repo: VaultRepository,
    id: String
): String? {
    val staged = repo.stageForShare(id).getOrNull()
        ?: return "Could not prepare that file."
    val meta = runCatching { repo.meta(id) }.getOrNull()
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.shareprovider",
        staged
    )
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = meta?.mime ?: "application/octet-stream"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    LockGuard.beginExternalTask()
    context.startActivity(Intent.createChooser(intent, "Share a copy"))
    return null
}

private fun humanSize(bytes: Long): String {
    if (bytes <= 0) return "unknown"
    val units = listOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    return "%.1f %s".format(value, units[unit])
}
