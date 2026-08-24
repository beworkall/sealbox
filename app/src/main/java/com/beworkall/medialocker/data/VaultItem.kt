package com.beworkall.medialocker.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONObject

/**
 * What the database is allowed to know.
 *
 * `id` is a random 32-hex string and is also the on-disk filename — it carries no
 * relationship to the original file. Everything a human would recognise (name,
 * type, real size, real date, album) lives inside `metaBlob`, encrypted.
 * Dump this table without the master key and you get a list of random ids.
 */
@Entity(tableName = "vault_items")
data class VaultItem(
    @PrimaryKey val id: String,
    val metaBlob: String,
    val keyBlob: String,
    val hasThumb: Boolean,
    val sortKey: Long
)

/** Decrypted view of a vault item. Exists only in memory, only while unlocked. */
data class ItemMeta(
    val name: String,
    val mime: String,
    val size: Long,
    val originalModified: Long,
    val addedAt: Long,
    val album: String
) {
    fun toJson(): String = JSONObject().apply {
        put("n", name)
        put("m", mime)
        put("s", size)
        put("o", originalModified)
        put("a", addedAt)
        put("al", album)
    }.toString()

    val kind: ItemKind
        get() = when {
            mime.startsWith("image/") -> ItemKind.IMAGE
            mime.startsWith("video/") -> ItemKind.VIDEO
            mime.startsWith("audio/") -> ItemKind.AUDIO
            mime == "application/pdf" -> ItemKind.DOCUMENT
            mime.startsWith("text/") -> ItemKind.DOCUMENT
            else -> ItemKind.OTHER
        }

    companion object {
        fun fromJson(raw: String): ItemMeta {
            val o = JSONObject(raw)
            return ItemMeta(
                name = o.optString("n", "untitled"),
                mime = o.optString("m", "application/octet-stream"),
                size = o.optLong("s", 0L),
                originalModified = o.optLong("o", 0L),
                addedAt = o.optLong("a", 0L),
                album = o.optString("al", "")
            )
        }
    }
}

enum class ItemKind { IMAGE, VIDEO, AUDIO, DOCUMENT, OTHER }

/** An item plus its decrypted metadata, for the UI layer. */
data class VaultEntry(
    val id: String,
    val meta: ItemMeta,
    val hasThumb: Boolean
)
