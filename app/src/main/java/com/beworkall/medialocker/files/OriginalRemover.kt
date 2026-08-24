package com.beworkall.medialocker.files

import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore

/**
 * Deleting the original after locking it.
 *
 * This turned out to be the one part of the app Android actively fights, and 1.0.1 got
 * it wrong: it called `ContentResolver.delete()` on a URI from the document picker,
 * which silently returns 0 for most providers. The photo stayed in the gallery and the
 * app cheerfully said nothing.
 *
 * There are two real routes, and the app tries both:
 *
 * 1. **DocumentsContract.deleteDocument** — works for anything the picker gave us write
 *    access to: Downloads, an SD card, a file manager's own tree. Fails for gallery
 *    photos, which is exactly where most people's private pictures live.
 *
 * 2. **MediaStore.createDeleteRequest** — the system dialog that asks "allow this app to
 *    delete these photos?". This is the *only* sanctioned way to remove someone's media
 *    on Android 11 and up, it needs no storage permission at all, and the user gets a
 *    thumbnail preview of exactly what is about to go. Nothing this app can do bypasses
 *    that prompt, and nothing should.
 *
 * When both fail the caller says so plainly rather than pretending the file is gone.
 */
object OriginalRemover {

    /** Route 1. Returns false when the provider will not allow it. */
    fun deleteDirect(context: Context, uri: Uri): Boolean = runCatching {
        if (DocumentsContract.isDocumentUri(context, uri)) {
            val flags = queryFlags(context, uri)
            if (flags and DocumentsContract.Document.FLAG_SUPPORTS_DELETE == 0) return false
            DocumentsContract.deleteDocument(context.contentResolver, uri)
        } else {
            context.contentResolver.delete(uri, null, null) > 0
        }
    }.getOrDefault(false)

    private fun queryFlags(context: Context, uri: Uri): Int = runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(DocumentsContract.Document.COLUMN_FLAGS),
            null, null, null
        )?.use { c -> if (c.moveToFirst()) c.getInt(0) else 0 } ?: 0
    }.getOrDefault(0)

    /**
     * Translates a picker URI into the MediaStore URI for the same file, which is what
     * route 2 needs. Returns null for anything that is not gallery media.
     */
    fun mediaUriFor(context: Context, uri: Uri): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching { MediaStore.getMediaUri(context, uri) }.getOrNull()
    }

    /**
     * Route 2. Builds the system confirmation dialog. Null when the device is too old
     * or none of the files are gallery media — the caller then reports the failure.
     */
    fun deleteRequest(context: Context, uris: List<Uri>): IntentSender? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        if (uris.isEmpty()) return null
        return runCatching {
            MediaStore.createDeleteRequest(context.contentResolver, uris).intentSender
        }.getOrNull()
    }

    /** True when this device can show the system delete dialog at all. */
    fun systemDeleteSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
}
