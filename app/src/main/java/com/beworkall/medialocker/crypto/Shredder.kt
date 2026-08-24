package com.beworkall.medialocker.crypto

import java.io.File
import java.io.RandomAccessFile
import java.security.SecureRandom

/**
 * Deletion that actually deletes.
 *
 * Flash storage remaps blocks, so overwriting is not a guarantee on its own —
 * which is exactly why the real defence is that the bytes were never plaintext.
 * Overwrite + rename + unlink still removes the easy recovery paths, and the
 * per-file key is discarded, so any remapped remnant is undecryptable ciphertext.
 */
object Shredder {

    private val rng = SecureRandom()

    fun shred(file: File) {
        if (!file.exists()) return
        runCatching {
            val length = file.length()
            RandomAccessFile(file, "rw").use { raf ->
                val buf = ByteArray(64 * 1024)
                var written = 0L
                while (written < length) {
                    rng.nextBytes(buf)
                    val n = minOf(buf.size.toLong(), length - written).toInt()
                    raf.write(buf, 0, n)
                    written += n
                }
                raf.fd.sync()
            }
        }
        // Rename to a random name first so the old filename leaves no directory entry.
        val scrambled = File(file.parentFile, randomName())
        runCatching { file.renameTo(scrambled) }
        runCatching { if (scrambled.exists()) scrambled.delete() else file.delete() }
    }

    fun shredDirectory(dir: File) {
        if (!dir.exists()) return
        dir.listFiles()?.forEach { if (it.isDirectory) shredDirectory(it) else shred(it) }
        runCatching { dir.delete() }
    }

    fun randomName(): String {
        val bytes = ByteArray(16).also { rng.nextBytes(it) }
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
