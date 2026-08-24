package com.beworkall.medialocker.files

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.beworkall.medialocker.crypto.CryptoBox
import com.beworkall.medialocker.crypto.Kdf
import com.beworkall.medialocker.crypto.Shredder
import com.beworkall.medialocker.crypto.StreamCipher
import com.beworkall.medialocker.data.ItemMeta
import com.beworkall.medialocker.data.VaultDatabase
import com.beworkall.medialocker.data.VaultEntry
import com.beworkall.medialocker.data.VaultItem
import com.beworkall.medialocker.security.Session
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.SecureRandom

class VaultRepository(private val context: Context) {

    private val dao = VaultDatabase.get(context).vaultDao()
    private val rng = SecureRandom()

    private fun blob(id: String) = File(Session.vaultDir(), id)
    private fun thumb(id: String) = File(Session.vaultDir(), "$id.t")

    /**
     * Every row is decrypted on the fly. If the vault is locked the list is empty —
     * and in ghost mode the caller simply never asks.
     */
    fun observeEntries(): Flow<List<VaultEntry>> = dao.observeAll().map { rows ->
        if (!Session.isUnlocked()) return@map emptyList()
        val key = Session.requireKey()
        rows.mapNotNull { row ->
            runCatching {
                VaultEntry(
                    id = row.id,
                    meta = ItemMeta.fromJson(CryptoBox.openText(row.metaBlob, key)),
                    hasThumb = row.hasThumb
                )
            }.getOrNull()
        }
    }

    suspend fun count(): Int = dao.count()

    // --------------------------------------------------------------- import

    /**
     * Reads the original once, writes a container, and keeps nothing recognisable.
     *
     * The on-disk name is random hex with no extension, the size is padded, and the
     * file's own timestamp is backdated to a random point in the past. What the
     * original was called and when it was made survives only inside the encrypted
     * metadata blob.
     */
    suspend fun import(uri: Uri, album: String = ""): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val master = Session.requireKey()
            val resolver = context.contentResolver
            val name = displayName(resolver, uri)
            val mime = resolver.getType(uri) ?: guessMime(name)
            val size = sizeOf(resolver, uri)
            val id = Shredder.randomName() + Shredder.randomName()

            val fileKey = Kdf.newKey()

            resolver.openInputStream(uri).use { input ->
                requireNotNull(input) { "cannot read source" }
                blob(id).outputStream().use { out ->
                    StreamCipher.encrypt(input, out, fileKey)
                }
            }

            val thumbBytes = buildThumbnail(resolver, uri, mime)
            var hasThumb = false
            if (thumbBytes != null) {
                thumb(id).outputStream().use { out ->
                    StreamCipher.encrypt(ByteArrayInputStream(thumbBytes), out, fileKey)
                }
                hasThumb = true
            }

            scrambleTimestamps(blob(id))
            if (hasThumb) scrambleTimestamps(thumb(id))

            val meta = ItemMeta(
                name = name,
                mime = mime,
                size = size,
                originalModified = 0L,
                addedAt = System.currentTimeMillis(),
                album = album
            )

            dao.insert(
                VaultItem(
                    id = id,
                    metaBlob = CryptoBox.sealText(meta.toJson(), master),
                    keyBlob = CryptoBox.encode(CryptoBox.seal(fileKey, master)),
                    hasThumb = hasThumb,
                    sortKey = dao.maxSortKey() + 1
                )
            )
            fileKey.fill(0)
            id
        }
    }

    /**
     * Removes the source after a successful import, where Android permits it directly.
     * Gallery photos almost always need the system dialog instead — see [OriginalRemover].
     */
    suspend fun deleteSource(uri: Uri): Boolean = withContext(Dispatchers.IO) {
        OriginalRemover.deleteDirect(context, uri)
    }

    /** Picker URIs that direct deletion refused, mapped to their MediaStore equivalents. */
    suspend fun mediaUrisFor(uris: List<Uri>): List<Uri> = withContext(Dispatchers.IO) {
        uris.mapNotNull { OriginalRemover.mediaUriFor(context, it) }
    }

    // ----------------------------------------------------------------- read

    suspend fun fileKey(id: String): ByteArray = withContext(Dispatchers.IO) {
        val row = requireNotNull(dao.byId(id)) { "no such item" }
        CryptoBox.open(CryptoBox.decode(row.keyBlob), Session.requireKey())
    }

    suspend fun meta(id: String): ItemMeta = withContext(Dispatchers.IO) {
        val row = requireNotNull(dao.byId(id)) { "no such item" }
        ItemMeta.fromJson(CryptoBox.openText(row.metaBlob, Session.requireKey()))
    }

    fun blobFile(id: String): File = blob(id)

    suspend fun thumbnailBytes(id: String): ByteArray? = withContext(Dispatchers.IO) {
        val file = thumb(id)
        if (!file.exists()) return@withContext null
        runCatching {
            val key = fileKey(id)
            val out = ByteArrayOutputStream()
            StreamCipher.decrypt(file, out, key)
            key.fill(0)
            out.toByteArray()
        }.getOrNull()
    }

    /** Full plaintext in memory. Only for things small enough to justify it. */
    suspend fun readAll(id: String): ByteArray = withContext(Dispatchers.IO) {
        val key = fileKey(id)
        val out = ByteArrayOutputStream()
        StreamCipher.decrypt(blob(id), out, key)
        key.fill(0)
        out.toByteArray()
    }

    // --------------------------------------------------------------- export

    /** Writes plaintext to a location the user picked. This leaves the vault — say so in the UI. */
    suspend fun exportTo(id: String, destination: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val key = fileKey(id)
                context.contentResolver.openOutputStream(destination).use { out ->
                    requireNotNull(out) { "cannot write to destination" }
                    StreamCipher.decrypt(blob(id), out, key)
                }
                key.fill(0)
            }
        }

    /**
     * Decrypts into a private cache folder so another app can open it by URI grant.
     * This staged copy is shredded the moment the vault locks — see Session.lock().
     */
    suspend fun stageForShare(id: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val meta = meta(id)
            val dir = File(context.cacheDir, "staged").apply { mkdirs() }
            val safe = meta.name.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
            val out = File(dir, safe.ifBlank { "file" })
            val key = fileKey(id)
            out.outputStream().use { StreamCipher.decrypt(blob(id), it, key) }
            key.fill(0)
            out
        }
    }

    // --------------------------------------------------------------- delete

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        Shredder.shred(blob(id))
        Shredder.shred(thumb(id))
        dao.delete(id)
    }

    // -------------------------------------------------------------- helpers

    private fun displayName(resolver: ContentResolver, uri: Uri): String {
        resolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) {
                val value = cursor.getString(index)
                if (!value.isNullOrBlank()) return value
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "untitled"
    }

    private fun sizeOf(resolver: ContentResolver, uri: Uri): Long {
        resolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (index >= 0 && cursor.moveToFirst() && !cursor.isNull(index)) {
                return cursor.getLong(index)
            }
        }
        return 0L
    }

    private fun guessMime(name: String): String {
        val ext = name.substringAfterLast('.', "").lowercase()
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            ?: "application/octet-stream"
    }

    private fun buildThumbnail(
        resolver: ContentResolver,
        uri: Uri,
        mime: String
    ): ByteArray? = runCatching {
        val bitmap: Bitmap? = when {
            mime.startsWith("image/") -> {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                val sample = sampleSize(bounds.outWidth, bounds.outHeight, 512)
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            }

            mime.startsWith("video/") -> {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    retriever.getFrameAtTime(0)
                } finally {
                    runCatching { retriever.release() }
                }
            }

            else -> null
        }
        bitmap ?: return null
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 78, out)
        bitmap.recycle()
        out.toByteArray()
    }.getOrNull()

    private fun sampleSize(width: Int, height: Int, target: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (w / 2 >= target && h / 2 >= target) {
            w /= 2
            h /= 2
            sample *= 2
        }
        return sample
    }

    /** A believable-but-false mtime, so a file listing tells no story about when you added things. */
    private fun scrambleTimestamps(file: File) {
        val twoYears = 730L * 24 * 60 * 60 * 1000
        val fake = System.currentTimeMillis() - (rng.nextDouble() * twoYears).toLong()
        runCatching { file.setLastModified(fake) }
    }
}
