package com.beworkall.medialocker.files

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import com.beworkall.medialocker.crypto.StreamCipher
import java.io.File

/**
 * Lets ExoPlayer play a locked video directly out of its container.
 *
 * No temp file, no plaintext on disk, and seeking still works because the container
 * uses fixed-size chunk records — a seek turns into "decrypt chunk N", not "decrypt
 * everything up to N". Close the player and the only plaintext that ever existed is
 * a 64 KB buffer that gets zeroed.
 */
@UnstableApi
class EncryptedDataSource(
    private val file: File,
    private val key: ByteArray
) : BaseDataSource(false) {

    private var reader: StreamCipher.Reader? = null
    private var uri: Uri? = null
    private var position: Long = 0
    private var remaining: Long = 0
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)

        val r = StreamCipher.openReader(file, key)
        reader = r
        position = dataSpec.position
        remaining = if (dataSpec.length == C.LENGTH_UNSET.toLong()) {
            r.plainSize - dataSpec.position
        } else {
            dataSpec.length
        }
        if (remaining < 0) throw IllegalArgumentException("seek past end of media")

        opened = true
        transferStarted(dataSpec)
        return remaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (remaining == 0L) return C.RESULT_END_OF_INPUT

        val toRead = minOf(length.toLong(), remaining).toInt()
        val read = reader?.readAt(position, buffer, offset, toRead) ?: return C.RESULT_END_OF_INPUT
        if (read <= 0) return C.RESULT_END_OF_INPUT

        position += read
        remaining -= read
        bytesTransferred(read)
        return read
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        reader?.close()
        reader = null
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    @UnstableApi
    class Factory(
        private val file: File,
        private val key: ByteArray
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = EncryptedDataSource(file, key)
    }
}
