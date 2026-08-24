package com.beworkall.medialocker.crypto

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * On-disk container format for a locked file.
 *
 *   "MLK1" | version:1 | chunkPlainSize:4 | padTail:4
 *   then N records of: [ iv:12 ][ ciphertext:chunkPlainSize ][ tag:16 ]
 *   the last record's ciphertext may be shorter
 *   then padTail bytes of random garbage
 *
 * Every chunk is sealed independently with AES-256-GCM under its own random IV,
 * and the chunk index is fed in as associated data. That means a chunk cannot be
 * reordered, duplicated, or lifted into another file without the tag failing.
 *
 * Fixed-size records are what make random access possible, which is what lets a
 * video play and seek without ever writing plaintext to disk.
 */
object StreamCipher {

    const val MAGIC = "MLK1"
    const val VERSION: Byte = 1
    const val CHUNK = 64 * 1024
    private const val IV_LEN = 12
    private const val TAG_LEN = 16
    private const val TAG_BITS = 128
    const val HEADER_LEN = 4 + 1 + 4 + 4

    private val rng = SecureRandom()

    private fun record(chunkPlain: Int) = IV_LEN + chunkPlain + TAG_LEN

    /** Random tail padding so on-disk size never matches the original file size. */
    private fun randomPad(): Int = 4096 + rng.nextInt(60 * 1024)

    fun encrypt(source: InputStream, dest: OutputStream, key: ByteArray) {
        val padTail = randomPad()
        dest.write(MAGIC.toByteArray(Charsets.US_ASCII))
        dest.write(byteArrayOf(VERSION))
        dest.write(intToBytes(CHUNK))
        dest.write(intToBytes(padTail))

        val spec = SecretKeySpec(key, "AES")
        val buf = ByteArray(CHUNK)
        var index = 0L
        while (true) {
            val read = source.readFully(buf)
            if (read <= 0) break
            val iv = ByteArray(IV_LEN).also { rng.nextBytes(it) }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, spec, GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(longToBytes(index))
            val sealed = cipher.doFinal(buf, 0, read)
            dest.write(iv)
            dest.write(sealed)
            index++
            if (read < CHUNK) break
        }

        val pad = ByteArray(padTail).also { rng.nextBytes(it) }
        dest.write(pad)
        dest.flush()
        buf.fill(0)
    }

    fun decrypt(source: File, dest: OutputStream, key: ByteArray) {
        openReader(source, key).use { reader ->
            val buf = ByteArray(CHUNK)
            var pos = 0L
            while (pos < reader.plainSize) {
                val n = reader.readAt(pos, buf, 0, buf.size)
                if (n <= 0) break
                dest.write(buf, 0, n)
                pos += n
            }
            dest.flush()
            buf.fill(0)
        }
    }

    fun openReader(file: File, key: ByteArray): Reader = Reader(file, key)

    /**
     * Random-access decryptor. Holds one decrypted chunk in memory at a time —
     * never more, and never on disk.
     */
    class Reader(file: File, key: ByteArray) : AutoCloseable {

        private val raf = RandomAccessFile(file, "r")
        private val spec = SecretKeySpec(key, "AES")
        private val chunkPlain: Int
        private val padTail: Int
        private val recordLen: Int
        private val chunkCount: Long
        private val lastChunkPlain: Int
        val plainSize: Long

        private var cachedIndex = -1L
        private var cached: ByteArray? = null

        init {
            val head = ByteArray(HEADER_LEN)
            raf.readFully(head)
            require(String(head, 0, 4, Charsets.US_ASCII) == MAGIC) { "not a locker container" }
            require(head[4] == VERSION) { "unsupported container version" }
            chunkPlain = bytesToInt(head, 5)
            padTail = bytesToInt(head, 9)
            recordLen = IV_LEN + chunkPlain + TAG_LEN

            val body = raf.length() - HEADER_LEN - padTail
            require(body >= 0) { "truncated container" }
            val full = body / recordLen
            val remainder = body % recordLen
            if (remainder == 0L) {
                chunkCount = full
                lastChunkPlain = if (full == 0L) 0 else chunkPlain
            } else {
                chunkCount = full + 1
                lastChunkPlain = (remainder - IV_LEN - TAG_LEN).toInt()
            }
            plainSize = if (chunkCount == 0L) 0L
            else (chunkCount - 1) * chunkPlain + lastChunkPlain
        }

        private fun chunk(index: Long): ByteArray {
            cached?.let { if (cachedIndex == index) return it }
            val offset = HEADER_LEN + index * recordLen
            val size = if (index == chunkCount - 1) lastChunkPlain else chunkPlain
            raf.seek(offset)
            val iv = ByteArray(IV_LEN)
            raf.readFully(iv)
            val sealed = ByteArray(size + TAG_LEN)
            raf.readFully(sealed)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, spec, GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(longToBytes(index))
            val plain = cipher.doFinal(sealed)
            cached?.fill(0)
            cached = plain
            cachedIndex = index
            return plain
        }

        fun readAt(position: Long, out: ByteArray, outOffset: Int, length: Int): Int {
            if (position >= plainSize) return -1
            var written = 0
            var pos = position
            while (written < length && pos < plainSize) {
                val index = pos / chunkPlain
                val within = (pos % chunkPlain).toInt()
                val data = chunk(index)
                val available = data.size - within
                val take = minOf(available, length - written)
                System.arraycopy(data, within, out, outOffset + written, take)
                written += take
                pos += take
            }
            return written
        }

        override fun close() {
            cached?.fill(0)
            cached = null
            runCatching { raf.close() }
        }
    }

    private fun InputStream.readFully(buf: ByteArray): Int {
        var total = 0
        while (total < buf.size) {
            val n = read(buf, total, buf.size - total)
            if (n < 0) break
            total += n
        }
        return total
    }

    private fun intToBytes(v: Int) = byteArrayOf(
        (v ushr 24).toByte(), (v ushr 16).toByte(), (v ushr 8).toByte(), v.toByte()
    )

    private fun bytesToInt(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or
            ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or
            (b[off + 3].toInt() and 0xFF)

    private fun longToBytes(v: Long): ByteArray {
        val out = ByteArray(8)
        for (i in 0 until 8) out[i] = (v ushr (56 - i * 8)).toByte()
        return out
    }
}
