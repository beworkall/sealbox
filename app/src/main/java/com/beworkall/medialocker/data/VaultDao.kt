package com.beworkall.medialocker.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultDao {

    @Query("SELECT * FROM vault_items ORDER BY sortKey DESC")
    fun observeAll(): Flow<List<VaultItem>>

    @Query("SELECT * FROM vault_items ORDER BY sortKey DESC")
    suspend fun all(): List<VaultItem>

    @Query("SELECT * FROM vault_items WHERE id = :id")
    suspend fun byId(id: String): VaultItem?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: VaultItem)

    @Query("DELETE FROM vault_items WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM vault_items")
    suspend fun deleteAll()

    @Query("SELECT COALESCE(MAX(sortKey), 0) FROM vault_items")
    suspend fun maxSortKey(): Long

    @Query("SELECT COUNT(*) FROM vault_items")
    suspend fun count(): Int
}
